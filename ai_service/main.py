import asyncio
import hashlib
import threading
from contextlib import suppress
from references import references
from training import training_samples
import urllib.request
import json
import logging
from contextlib import asynccontextmanager
from typing import List, Dict, Any, Optional

from fastapi import FastAPI, Header, HTTPException, Depends, status
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

from config import settings
from pipeline import (
    clean_and_parse_points,
    segment_trips,
    extract_trip_features,
    find_anomaly_points
)
from model import TripAnomalyDetector

logging.basicConfig(level=logging.INFO, format="%(asctime)s [%(levelname)s] %(message)s")
logger = logging.getLogger("ai_service")

# Khởi tạo detector
detector = TripAnomalyDetector()

live_routes = None
reference_signature = None
training_lock = threading.Lock()


def auto_train_on_thingspeak():
    global detector, live_routes, reference_signature
    with training_lock:
        journeys = {}
        samples = training_samples(journeys=journeys)
        signature = hashlib.sha256(json.dumps(samples, sort_keys=True).encode()).hexdigest()
        if not samples:
            return
        geometry = hashlib.sha256(json.dumps([[k, [(p["latitude"], p["longitude"], p["timestamp"], p["speed"]) for p in trip]] for k, trip in journeys.items()]).encode()).hexdigest()
        if detector.is_trained and signature == detector.training_signature:
            if geometry != reference_signature:
                live_routes = references(detector, journeys)
                reference_signature = geometry
            return
        candidate = TripAnomalyDetector(model_path=detector.model_path)
        candidate.training_signature = signature
        candidate.training_counts = {
            source: sum(key.startswith(source + "/") for key in samples)
            for source in ("gpx", "thingspeak")
        }
        candidate.train(list(samples.values()))
        live_routes = references(candidate, journeys)
        reference_signature = geometry
        detector = candidate
        logger.info("Updated model with %s", candidate.training_counts)


async def training_loop():
    while True:
        try:
            await asyncio.to_thread(auto_train_on_thingspeak)
        except Exception:
            logger.exception("Automatic training failed")
        await asyncio.sleep(60)


@asynccontextmanager
async def lifespan(app: FastAPI):
    task = asyncio.create_task(training_loop())
    try:
        yield
    finally:
        task.cancel()
        with suppress(asyncio.CancelledError):
            await task

app = FastAPI(
    title="GPS Tracker AI Anomaly Detection Service",
    description="Dịch vụ phân tích và phát hiện hành trình bất thường sử dụng Isolation Forest cho hệ thống GPS Tracker.",
    version="1.0.0",
    lifespan=lifespan
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# Authentication dependency
def verify_api_key(x_api_key: Optional[str] = Header(None)):
    if x_api_key != settings.AI_API_KEY:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid or missing X-API-Key header"
        )
    return True

# Pydantic Schemas
class AnalyzeTripRequest(BaseModel):
    trip_id: Optional[str] = "trip_custom"
    points: List[Dict[str, Any]]

class AnalyzeFeedsRequest(BaseModel):
    channel_id: Optional[str] = settings.DEFAULT_CHANNEL_ID
    feeds: Optional[List[Dict[str, Any]]] = None

@app.get("/live/routes", dependencies=[Depends(verify_api_key)])
def live_references():
    if live_routes is None:
        raise HTTPException(status_code=503, detail="Preparing reference trips")
    return {"channel": settings.DEFAULT_CHANNEL_ID, "routes": live_routes}


@app.get("/health")
def health_check():
    return {
        "status": "online",
        "service": "gps-tracker-ai-service",
        "is_model_trained": detector.is_trained,
        "training_trips": detector.training_counts,
        "n_estimators": settings.N_ESTIMATORS,
        "contamination": settings.CONTAMINATION
    }

@app.post("/analyze/trip", dependencies=[Depends(verify_api_key)])
def analyze_trip(payload: AnalyzeTripRequest):
    """
    Phân tích một chuyến đi cụ thể dựa trên danh sách các điểm GPS.
    """
    pts = clean_and_parse_points(payload.points)
    if len(pts) < 2:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Cần tối thiểu 2 điểm GPS hợp lệ để phân tích hành trình"
        )
        
    features = extract_trip_features(pts)
    prediction = detector.predict_trip(features)
    anomaly_pts = find_anomaly_points(pts, features)
    
    return {
        "trip_id": payload.trip_id,
        "features": features,
        "status": prediction.get("status", "NORMAL"),
        "anomaly_score": prediction["anomaly_score"],
        "is_anomaly": prediction["is_anomaly"],
        "risk_level": prediction["risk_level"],
        "reasons": prediction["reasons"],
        "route_summary": features.get("route_summary", "Lộ trình tự do"),
        "stop_count": features.get("stop_count", 0),
        "stop_duration_min": features.get("stop_duration_min", 0.0),
        "display_points": features.get("display_points", []),
        "is_simulated": features.get("is_simulated", False),
        "anomaly_points": anomaly_pts
    }

@app.post("/analyze/feeds", dependencies=[Depends(verify_api_key)])
def analyze_feeds(payload: AnalyzeFeedsRequest):
    """
    Phân tích toàn bộ feeds (tự động phân đoạn thành các chuyến đi và chấm điểm từng chuyến).
    Nếu feeds không được truyền lên, service sẽ tự động lấy từ ThingSpeak.
    """
    feeds = payload.feeds
    if not feeds:
        channel_id = payload.channel_id or settings.DEFAULT_CHANNEL_ID
        url = f"https://api.thingspeak.com/channels/{channel_id}/feeds.json?results=8000"
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
            with urllib.request.urlopen(req, timeout=10) as resp:
                data = json.loads(resp.read().decode())
                feeds = data.get("feeds", [])
        except Exception as e:
            raise HTTPException(
                status_code=status.HTTP_502_BAD_GATEWAY,
                detail=f"Lỗi khi lấy dữ liệu từ ThingSpeak: {str(e)}"
            )
            
    pts = clean_and_parse_points(feeds)
    if not pts:
        return {"trips_analyzed": 0, "results": []}
        
    segmented = segment_trips(pts, max_gap_seconds=settings.MAX_GAP_SECONDS, min_points=settings.MIN_POINTS_PER_TRIP)
    results = []
    
    for idx, t in enumerate(segmented):
        feat = extract_trip_features(t)
        pred = detector.predict_trip(feat)
        anomaly_pts = find_anomaly_points(t, feat)
        trip_id = f"trip_{int(t[0]['timestamp'])}_{idx}"
        
        results.append({
            "trip_id": trip_id,
            "start_time": feat.get("start_time"),
            "end_time": feat.get("end_time"),
            "distance_km": feat.get("distance_km"),
            "duration_min": feat.get("duration_min"),
            "avg_speed_kmh": feat.get("avg_speed_kmh"),
            "max_speed_kmh": feat.get("max_speed_kmh"),
            "status": pred.get("status", "NORMAL"),
            "anomaly_score": pred["anomaly_score"],
            "is_anomaly": pred["is_anomaly"],
            "risk_level": pred["risk_level"],
            "reasons": pred["reasons"],
            "route_summary": feat.get("route_summary", "Lộ trình tự do"),
            "stop_count": feat.get("stop_count", 0),
            "stop_duration_min": feat.get("stop_duration_min", 0.0),
            "display_points": feat.get("display_points", []),
            "is_simulated": feat.get("is_simulated", False),
            "anomaly_points": anomaly_pts
        })
        
    return {
        "trips_analyzed": len(results),
        "results": results
    }

@app.get("/baseline")
def get_baseline_profile():
    """Hồ sơ hành vi chuẩn được học từ dữ liệu tuyến mẫu Nhà <-> Trường."""
    return {
        "route_name": "Nhà ↔ Trường",
        "home_location": {"latitude": 21.004869, "longitude": 105.840545, "name": "Nhà"},
        "school_location": {"latitude": 21.007500, "longitude": 105.842647, "name": "Trường"},
        "normal_distance_km_range": [0.45, 0.55],
        "normal_duration_min_range": [7.0, 14.0],
        "normal_avg_speed_kmh_range": [3.5, 5.5],
        "normal_max_speed_kmh": 6.5,
        "max_safe_speed_kmh": 25.0,
        "safe_departure_windows": [
            {"label": "Chuyến sáng", "start": "06:30", "end": "08:00"},
            {"label": "Chuyến chiều", "start": "16:30", "end": "18:30"}
        ],
        "learned_from_trips": sum(detector.training_counts.values()),
        "activity_type": "WALKING"
    }

@app.post("/train", dependencies=[Depends(verify_api_key)])
def trigger_training():
    """Kích hoạt huấn luyện lại mô hình với dữ liệu mới nhất."""
    auto_train_on_thingspeak()
    return {
        "status": "success",
        "is_model_trained": detector.is_trained
    }

if __name__ == "__main__":
    import uvicorn
    uvicorn.run("main:app", host=settings.HOST, port=settings.PORT, reload=False)
