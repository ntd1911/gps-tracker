import math
import statistics
from datetime import datetime, timezone
from enum import Enum
from typing import List, Dict, Any, Optional

class GpsPointStatus(str, Enum):
    MOVING = "MOVING"          # Đang di chuyển hợp lệ
    STOPPED = "STOPPED"        # Đứng yên / Dừng đỗ (Đã triệt tiêu GPS drift)
    GPS_NOISE = "GPS_NOISE"    # Nhiễu GPS / Điểm nhảy tốc độ suy diễn phi lý
    INVALID = "INVALID"        # Tọa độ không hợp lệ / Thiếu dữ liệu / Trùng lặp
    GPS_GAP = "GPS_GAP"        # Gián đoạn tín hiệu GPS trong thời gian dài

class GpsCleaningConfig:
    def __init__(
        self,
        min_lat: float = -90.0,
        max_lat: float = 90.0,
        min_lon: float = -180.0,
        max_lon: float = 180.0,
        stop_window_seconds: float = 180.0,    # Cửa sổ thời gian 3 phút (180 giây)
        stop_radius_meters: float = 25.0,       # Bán kính trôi dạt GPS drift 25m
        min_moving_speed_kmh: float = 2.5,      # Ngưỡng chip GPS nhận diện bắt đầu lăn bánh
        max_reasonable_speed_kmh: float = 130.0,# Vận tốc suy diễn tối đa hợp lý
        max_reasonable_accel_ms2: float = 5.5,  # Gia tốc suy diễn tối đa hợp lý (m/s^2)
        max_gap_seconds: float = 600.0,         # 10 phút mất tín hiệu -> đánh dấu GPS_GAP
        duplicate_tolerance_seconds: float = 1.0,
        min_moving_step_meters: float = 4.0     # Bước di chuyển tối thiểu để cộng dồn quãng đường
    ):
        self.min_lat = min_lat
        self.max_lat = max_lat
        self.min_lon = min_lon
        self.max_lon = max_lon
        self.stop_window_seconds = stop_window_seconds
        self.stop_radius_meters = stop_radius_meters
        self.min_moving_speed_kmh = min_moving_speed_kmh
        self.max_reasonable_speed_kmh = max_reasonable_speed_kmh
        self.max_reasonable_accel_ms2 = max_reasonable_accel_ms2
        self.max_gap_seconds = max_gap_seconds
        self.duplicate_tolerance_seconds = duplicate_tolerance_seconds
        self.min_moving_step_meters = min_moving_step_meters

def haversine_distance_meters(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    """Tính khoảng cách đường chim bay giữa 2 tọa độ GPS (mét)."""
    R = 6371000.0  # Earth radius in meters
    phi1 = math.radians(lat1)
    phi2 = math.radians(lat2)
    dphi = math.radians(lat2 - lat1)
    dlam = math.radians(lon2 - lon1)
    
    a = (math.sin(dphi / 2.0) ** 2 +
         math.cos(phi1) * math.cos(phi2) * (math.sin(dlam / 2.0) ** 2))
    c = 2.0 * math.atan2(math.sqrt(a), math.sqrt(max(0.0, 1.0 - a)))
    return R * c

def parse_single_point(item: Dict[str, Any]) -> Optional[Dict[str, Any]]:
    """Chuẩn hóa dữ liệu 1 điểm từ ThingSpeak hoặc JSON chuẩn."""
    try:
        lat_raw = item.get("field1") if "field1" in item else item.get("latitude")
        lng_raw = item.get("field2") if "field2" in item else item.get("longitude")
        speed_raw = item.get("field3") if "field3" in item else item.get("speed", 0.0)
        sats_raw = item.get("field4") if "field4" in item else item.get("satellites", 0)
        
        if lat_raw is None or lng_raw is None:
            return None
            
        lat = float(lat_raw)
        lng = float(lng_raw)
        speed = max(0.0, float(speed_raw)) if speed_raw is not None else 0.0
        sats = int(sats_raw) if sats_raw is not None else 0
        
        t_raw = item.get("created_at") or item.get("timestamp") or item.get("timestampMillis")
        epoch_sec: float = 0.0
        iso_str = ""
        
        if isinstance(t_raw, (int, float)):
            if t_raw > 1e11:  # ms
                epoch_sec = float(t_raw) / 1000.0
            else:
                epoch_sec = float(t_raw)
            iso_str = datetime.fromtimestamp(epoch_sec, timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
        elif isinstance(t_raw, str):
            clean_str = t_raw.replace("Z", "+00:00")
            try:
                dt = datetime.fromisoformat(clean_str)
                epoch_sec = dt.timestamp()
                iso_str = dt.strftime("%Y-%m-%dT%H:%M:%SZ")
            except Exception:
                dt = datetime.strptime(t_raw[:19], "%Y-%m-%dT%H:%M:%S")
                epoch_sec = dt.timestamp()
                iso_str = t_raw
        else:
            return None
            
        return {
            "latitude": lat,
            "longitude": lng,
            "speed": speed,
            "satellites": sats,
            "timestamp": epoch_sec,
            "time_iso": iso_str,
            "_raw": item
        }
    except Exception:
        return None

def validate_and_deduplicate(
    raw_items: List[Dict[str, Any]],
    config: Optional[GpsCleaningConfig] = None
) -> List[Dict[str, Any]]:
    """
    Bước 1 & 2: Kiểm tra dữ liệu, lọc phạm vi, loại bản ghi trùng và thiếu.
    Giữ nguyên toàn bộ dữ liệu thô, gán trạng thái INVALID nếu lỗi.
    """
    cfg = config or GpsCleaningConfig()
    parsed_list = []
    
    for item in raw_items:
        parsed = parse_single_point(item)
        if parsed is None:
            parsed_list.append({
                "latitude": 0.0,
                "longitude": 0.0,
                "speed": 0.0,
                "satellites": 0,
                "timestamp": 0.0,
                "time_iso": "",
                "status": GpsPointStatus.INVALID.value,
                "reason": "Thiếu tọa độ hoặc timestamp không hợp lệ",
                "_raw": item
            })
        else:
            # Kiểm tra phạm vi
            lat, lng = parsed["latitude"], parsed["longitude"]
            if (lat == 0.0 and lng == 0.0) or not (cfg.min_lat <= lat <= cfg.max_lat and cfg.min_lon <= lng <= cfg.max_lon):
                parsed["status"] = GpsPointStatus.INVALID.value
                parsed["reason"] = f"Tọa độ ({lat}, {lng}) ngoài phạm vi hợp lệ hoặc bằng (0,0)"
            else:
                parsed["status"] = GpsPointStatus.MOVING.value
                parsed["reason"] = None
            parsed_list.append(parsed)
            
    # Sắp xếp theo mốc thời gian
    parsed_list.sort(key=lambda p: p["timestamp"])
    
    # Lọc trùng lặp
    last_valid = None
    for p in parsed_list:
        if p["status"] == GpsPointStatus.INVALID.value:
            continue
            
        if last_valid is not None:
            dt = p["timestamp"] - last_valid["timestamp"]
            dist = haversine_distance_meters(
                last_valid["latitude"], last_valid["longitude"],
                p["latitude"], p["longitude"]
            )
            if dt <= cfg.duplicate_tolerance_seconds and dist < 1.0:
                p["status"] = GpsPointStatus.INVALID.value
                p["reason"] = f"Bản ghi trùng lặp thời gian/tọa độ (dt={dt:.1f}s, d={dist:.1f}m)"
                continue
                
        last_valid = p
        
    return parsed_list

def process_gps_cleaning_pipeline(
    raw_items: List[Dict[str, Any]],
    config: Optional[GpsCleaningConfig] = None
) -> List[Dict[str, Any]]:
    """
    Quy trình làm sạch toàn diện:
    1. Kiểm tra cú pháp, loại trùng, lọc phạm vi.
    2. Phát hiện gián đoạn tín hiệu (GPS_GAP) và điểm nhảy bất thường (GPS_NOISE).
    3. Phát hiện GPS drift khi phương tiện dừng đỗ (STOPPED) bằng cửa sổ trượt spatiotemporal.
    4. Giữ lại dữ liệu gốc, tách rõ raw và cleaned.
    """
    cfg = config or GpsCleaningConfig()
    validated = validate_and_deduplicate(raw_items, cfg)
    if len(validated) < 2:
        return validated
        
    candidates = [p for p in validated if p["status"] != GpsPointStatus.INVALID.value]
    if not candidates:
        return validated
        
    # Bước A: Phát hiện GPS Gap và GPS Noise (Jump)
    jump_checked: List[Dict[str, Any]] = [candidates[0]]
    last_anchor = candidates[0]
    
    for i in range(1, len(candidates)):
        curr = candidates[i]
        dt = max(0.1, curr["timestamp"] - last_anchor["timestamp"])
        
        # Kiểm tra mất tín hiệu GPS kéo dài
        if dt > cfg.max_gap_seconds:
            curr_copy = dict(curr)
            curr_copy["status"] = GpsPointStatus.GPS_GAP.value
            curr_copy["reason"] = f"Gián đoạn GPS ({dt / 60.0:.1f} phút > {cfg.max_gap_seconds / 60.0:.1f} phút)"
            curr_copy["time_delta_sec"] = dt
            jump_checked.append(curr_copy)
            last_anchor = curr
            continue
            
        dist = haversine_distance_meters(
            last_anchor["latitude"], last_anchor["longitude"],
            curr["latitude"], curr["longitude"]
        )
        implied_speed_kmh = (dist / dt) * 3.6
        
        # Nếu vận tốc suy diễn phi lý (> max_reasonable_speed_kmh) -> GPS_NOISE
        if implied_speed_kmh > cfg.max_reasonable_speed_kmh and dt < 120.0:
            curr_copy = dict(curr)
            curr_copy["status"] = GpsPointStatus.GPS_NOISE.value
            curr_copy["reason"] = f"Vận tốc suy diễn bất thường ({implied_speed_kmh:.1f} km/h > {cfg.max_reasonable_speed_kmh} km/h)"
            curr_copy["implied_speed_kmh"] = round(implied_speed_kmh, 1)
            curr_copy["distance_to_prev_m"] = round(dist, 1)
            curr_copy["time_delta_sec"] = round(dt, 1)
            jump_checked.append(curr_copy)
            # KHÔNG cập nhật last_anchor thành điểm nhiễu
            continue
            
        curr_copy = dict(curr)
        curr_copy["status"] = GpsPointStatus.MOVING.value
        curr_copy["implied_speed_kmh"] = round(implied_speed_kmh, 1)
        curr_copy["distance_to_prev_m"] = round(dist, 1)
        curr_copy["time_delta_sec"] = round(dt, 1)
        jump_checked.append(curr_copy)
        last_anchor = curr

    # Bước B: Phát hiện GPS drift khi dừng đỗ (STOPPED Detection)
    final_classified: List[Dict[str, Any]] = []
    window_start = 0
    
    while window_start < len(jump_checked):
        start_pt = jump_checked[window_start]
        if start_pt["status"] in (GpsPointStatus.GPS_NOISE.value, GpsPointStatus.GPS_GAP.value):
            final_classified.append(start_pt)
            window_start += 1
            continue
            
        window_end = window_start
        max_dist_from_anchor = 0.0
        
        # Quét mở rộng các điểm nằm trong bán kính stop_radius_meters
        while window_end + 1 < len(jump_checked):
            nxt = jump_checked[window_end + 1]
            if nxt["status"] in (GpsPointStatus.GPS_NOISE.value, GpsPointStatus.GPS_GAP.value):
                break
            d = haversine_distance_meters(
                start_pt["latitude"], start_pt["longitude"],
                nxt["latitude"], nxt["longitude"]
            )
            if d <= cfg.stop_radius_meters:
                window_end += 1
                max_dist_from_anchor = max(max_dist_from_anchor, d)
            else:
                break
                
        window_duration = jump_checked[window_end]["timestamp"] - jump_checked[window_start]["timestamp"]
        pts_in_window = jump_checked[window_start : window_end + 1]
        
        is_stationary = (window_duration >= cfg.stop_window_seconds) or (
            window_end > window_start and all(p["speed"] < cfg.min_moving_speed_kmh for p in pts_in_window)
        )
        
        if is_stationary and window_end > window_start:
            for k in range(window_start, window_end + 1):
                p_copy = dict(jump_checked[k])
                p_copy["status"] = GpsPointStatus.STOPPED.value
                p_copy["reason"] = f"Đứng yên (dao động {max_dist_from_anchor:.1f}m <= {cfg.stop_radius_meters}m trong {window_duration:.0f}s)"
                final_classified.append(p_copy)
            window_start = window_end + 1
        else:
            pt = dict(jump_checked[window_start])
            if pt["speed"] >= cfg.min_moving_speed_kmh or pt.get("distance_to_prev_m", 0.0) >= cfg.min_moving_step_meters:
                pt["status"] = GpsPointStatus.MOVING.value
            else:
                pt["status"] = GpsPointStatus.STOPPED.value
            final_classified.append(pt)
            window_start += 1

    # Hợp nhất lại các bản ghi INVALID để giữ toàn vẹn danh sách
    result: List[Dict[str, Any]] = []
    class_ptr = 0
    for v in validated:
        if v["status"] == GpsPointStatus.INVALID.value:
            result.append(v)
        elif class_ptr < len(final_classified):
            result.append(final_classified[class_ptr])
            class_ptr += 1
            
    return result

def calculate_cleaned_trip_metrics(
    cleaned_points: List[Dict[str, Any]],
    config: Optional[GpsCleaningConfig] = None
) -> Dict[str, Any]:
    """
    Tính toán các chỉ số hành trình chuẩn xác từ dữ liệu sạch:
    - Quãng đường: chỉ cộng dồn các điểm MOVING, triệt tiêu quãng đường ảo khi đứng yên.
    - Thời lượng, vận tốc TB/MAX, thời gian dừng.
    - Danh sách tọa độ hiển thị polyline (loại bỏ hoàn toàn GPS_NOISE và INVALID).
    """
    cfg = config or GpsCleaningConfig()
    valid_points = [p for p in cleaned_points if p.get("status") != GpsPointStatus.INVALID.value]
    if len(valid_points) < 2:
        return {
            "raw_point_count": len(cleaned_points),
            "cleaned_point_count": len(valid_points),
            "moving_point_count": 0,
            "stopped_point_count": 0,
            "noise_point_count": 0,
            "gap_count": 0,
            "distance_km": 0.0,
            "duration_min": 0.0,
            "stop_duration_min": 0.0,
            "avg_speed_kmh": 0.0,
            "max_speed_kmh": 0.0,
            "stop_ratio": 0.0,
            "max_implied_accel": 0.0,
            "display_points": [{"latitude": p["latitude"], "longitude": p["longitude"]} for p in valid_points]
        }
        
    start_sec = valid_points[0]["timestamp"]
    end_sec = valid_points[-1]["timestamp"]
    duration_sec = max(1.0, end_sec - start_sec)
    duration_min = round(duration_sec / 60.0, 1)
    
    total_meters = 0.0
    moving_count = 0
    stopped_count = 0
    noise_count = 0
    gap_count = 0
    stop_duration_sec = 0.0
    
    last_moving_pt: Optional[Dict[str, Any]] = None
    last_pt_time = valid_points[0]["timestamp"]
    max_accel = 0.0
    display_points = []
    moving_speeds = []
    
    for p in valid_points:
        dt = max(0.0, p["timestamp"] - last_pt_time)
        last_pt_time = p["timestamp"]
        status = p.get("status")
        
        if status == GpsPointStatus.MOVING.value:
            moving_count += 1
            moving_speeds.append(p.get("speed", 0.0))
            if last_moving_pt is not None:
                d = haversine_distance_meters(
                    last_moving_pt["latitude"], last_moving_pt["longitude"],
                    p["latitude"], p["longitude"]
                )
                if d >= cfg.min_moving_step_meters:
                    total_meters += d
                    
                # Gia tốc giữa 2 điểm moving liên tiếp
                dt_move = max(0.5, p["timestamp"] - last_moving_pt["timestamp"])
                dv_ms = abs(p.get("speed", 0.0) - last_moving_pt.get("speed", 0.0)) / 3.6
                accel = dv_ms / dt_move
                if accel > max_accel:
                    max_accel = accel
                    
            last_moving_pt = p
            display_points.append({"latitude": p["latitude"], "longitude": p["longitude"]})
            
        elif status == GpsPointStatus.STOPPED.value:
            stopped_count += 1
            stop_duration_sec += dt
            display_points.append({"latitude": p["latitude"], "longitude": p["longitude"]})
            
        elif status == GpsPointStatus.GPS_NOISE.value:
            noise_count += 1
            # KHÔNG nối điểm GPS_NOISE vào polyline
            
        elif status == GpsPointStatus.GPS_GAP.value:
            gap_count += 1
            last_moving_pt = None  # Cắt quãng đường qua gián đoạn
            
    distance_km = round(total_meters / 1000.0, 2)
    stop_duration_min = round(stop_duration_sec / 60.0, 1)
    moving_duration_hours = max(0.01, (duration_sec - stop_duration_sec) / 3600.0)
    
    max_speed = round(max(moving_speeds), 1) if moving_speeds else 0.0
    avg_speed = round(distance_km / moving_duration_hours, 1) if distance_km > 0 else 0.0
    stop_ratio = round(stopped_count / max(1, len(valid_points)), 2)
    
    return {
        "raw_point_count": len(cleaned_points),
        "cleaned_point_count": len(valid_points),
        "moving_point_count": moving_count,
        "stopped_point_count": stopped_count,
        "noise_point_count": noise_count,
        "gap_count": gap_count,
        "distance_km": distance_km,
        "duration_min": duration_min,
        "stop_duration_min": stop_duration_min,
        "avg_speed_kmh": min(avg_speed, max_speed),
        "max_speed_kmh": max_speed,
        "stop_ratio": stop_ratio,
        "max_implied_accel": round(max_accel, 2),
        "display_points": display_points
    }

# --- Backward compatibility wrappers for existing AI service ---

def clean_and_parse_points(raw_points: List[Dict[str, Any]]) -> List[Dict[str, Any]]:
    """Hàm bọc tương thích ngược: trả về danh sách điểm hợp lệ đã được làm sạch."""
    cleaned = process_gps_cleaning_pipeline(raw_points)
    # Trả về các điểm hợp lệ (không phải INVALID hay GPS_NOISE)
    valid_points = [p for p in cleaned if p.get("status") not in (GpsPointStatus.INVALID.value, GpsPointStatus.GPS_NOISE.value)]
    return valid_points

def segment_trips(points: List[Dict[str, Any]], max_gap_seconds: float = 600.0, min_points: int = 3) -> List[List[Dict[str, Any]]]:
    """Phân đoạn các chuyến đi dựa trên thời gian gián đoạn GPS."""
    if len(points) < min_points:
        return [points] if len(points) >= 2 else []
        
    trips: List[List[Dict[str, Any]]] = []
    current_trip: List[Dict[str, Any]] = []
    
    for pt in points:
        if not current_trip:
            current_trip.append(pt)
        else:
            gap = pt["timestamp"] - current_trip[-1]["timestamp"]
            if gap > max_gap_seconds or gap < 0:
                if len(current_trip) >= min_points:
                    trips.append(current_trip)
                current_trip = [pt]
            else:
                current_trip.append(pt)
                
    if len(current_trip) >= min_points:
        trips.append(current_trip)
        
    return trips

def extract_trip_features(trip_points: List[Dict[str, Any]]) -> Dict[str, Any]:
    """
    Trích xuất đặc trưng cho AI từ chuyến đi:
    Tận dụng metrics từ pipeline làm sạch chuẩn.
    Bổ sung đếm số lần dừng (stop_count), nhận diện tuyến đường (route_summary)
    và danh sách điểm GPS sạch để vẽ bản đồ chi tiết.
    """
    n_points = len(trip_points)
    if n_points < 2:
        return {}
        
    # Chạy qua pipeline làm sạch
    cleaned = process_gps_cleaning_pipeline(trip_points)
    metrics = calculate_cleaned_trip_metrics(cleaned)
    
    start_sec = trip_points[0]["timestamp"]
    end_sec = trip_points[-1]["timestamp"]
    speeds = [p.get("speed", 0.0) for p in trip_points]
    speed_std = round(statistics.pstdev(speeds), 2) if len(speeds) >= 2 else 0.0
    
    time_gaps = []
    for i in range(len(trip_points) - 1):
        time_gaps.append(max(0.1, trip_points[i + 1]["timestamp"] - trip_points[i]["timestamp"]))
    avg_gap = round(statistics.mean(time_gaps), 1) if time_gaps else 20.0
    
    # Đếm số cụm dừng đỗ riêng biệt (stop_count)
    stop_count = 0
    in_stop_cluster = False
    for p in cleaned:
        if p.get("status") == GpsPointStatus.STOPPED.value:
            if not in_stop_cluster:
                stop_count += 1
                in_stop_cluster = True
        else:
            in_stop_cluster = False
            
    # Xác định tuyến đường dựa trên tọa độ đầu - cuối so với mốc Nhà và Trường
    start_lat = trip_points[0].get("latitude", 0.0)
    start_lng = trip_points[0].get("longitude", 0.0)
    end_lat = trip_points[-1].get("latitude", 0.0)
    end_lng = trip_points[-1].get("longitude", 0.0)
    
    HOME_LAT, HOME_LNG = 21.0048, 105.8405
    SCHOOL_LAT, SCHOOL_LNG = 21.0075, 105.8426
    
    dist_start_home = haversine_distance_meters(start_lat, start_lng, HOME_LAT, HOME_LNG)
    dist_end_school = haversine_distance_meters(end_lat, end_lng, SCHOOL_LAT, SCHOOL_LNG)
    dist_start_school = haversine_distance_meters(start_lat, start_lng, SCHOOL_LAT, SCHOOL_LNG)
    dist_end_home = haversine_distance_meters(end_lat, end_lng, HOME_LAT, HOME_LNG)
    
    # Kiểm tra xem có cờ is_simulated không
    is_simulated = any(p.get("is_simulated", False) or p.get("_raw", {}).get("is_simulated", False) for p in trip_points)
    
    if dist_start_home <= 300.0 and dist_end_school <= 300.0:
        route_summary = "Nhà → Trường"
    elif dist_start_school <= 300.0 and dist_end_home <= 300.0:
        route_summary = "Trường → Nhà"
    else:
        route_summary = "Lộ trình tự do"
        
    # Lấy giờ xuất phát (múi giờ UTC+7)
    departure_hour = None
    try:
        dt_start = datetime.fromtimestamp(start_sec, timezone.utc)
        departure_hour = (dt_start.hour + 7) % 24
    except Exception:
        pass
    
    return {
        "point_count": n_points,
        "valid_point_count": metrics.get("cleaned_point_count", 0),
        "start_time": trip_points[0].get("time_iso", ""),
        "end_time": trip_points[-1].get("time_iso", ""),
        "start_timestamp": start_sec,
        "end_timestamp": end_sec,
        "start_lat": start_lat,
        "start_lng": start_lng,
        "end_lat": end_lat,
        "end_lng": end_lng,
        "route_summary": route_summary,
        "departure_hour": departure_hour,
        "duration_min": metrics["duration_min"],
        "stop_duration_min": metrics["stop_duration_min"],
        "stop_count": stop_count,
        "distance_km": metrics["distance_km"],
        "avg_speed_kmh": metrics["avg_speed_kmh"],
        "max_speed_kmh": metrics["max_speed_kmh"],
        "speed_std": speed_std,
        "stop_ratio": metrics["stop_ratio"],
        "max_implied_accel": metrics["max_implied_accel"],
        "avg_point_gap_sec": avg_gap,
        "display_points": metrics.get("display_points", []),
        "is_simulated": is_simulated
    }

def find_anomaly_points(trip_points: List[Dict[str, Any]], trip_features: Dict[str, Any]) -> List[Dict[str, Any]]:
    """Xác định các điểm GPS dị biệt cục bộ để vẽ marker cảnh báo trên bản đồ."""
    anomalies = []
    avg_speed = trip_features.get("avg_speed_kmh", 0.0)
    
    for i in range(len(trip_points) - 1):
        p1 = trip_points[i]
        p2 = trip_points[i + 1]
        
        dt = max(1.0, p2["timestamp"] - p1["timestamp"])
        dv_ms = abs(p2["speed"] - p1["speed"]) / 3.6
        accel = dv_ms / dt
        
        reasons = []
        if accel > 4.5:
            reasons.append(f"Gia tốc thay đổi đột ngột ({accel:.1f} m/s²)")
        if p2["speed"] > 60.0:
            reasons.append(f"Vận tốc cao ({p2['speed']:.1f} km/h)")
        elif p2["speed"] > 40.0 and p2["speed"] > avg_speed * 2.5:
            reasons.append(f"Vận tốc tăng vọt ({p2['speed']:.1f} km/h so với TB {avg_speed:.1f} km/h)")
            
        if reasons:
            anomalies.append({
                "latitude": p2["latitude"],
                "longitude": p2["longitude"],
                "speed": p2["speed"],
                "timestamp": p2.get("time_iso", ""),
                "reason": "; ".join(reasons)
            })
            
    return anomalies
