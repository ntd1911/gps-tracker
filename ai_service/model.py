import os
import tempfile
import joblib
import numpy as np
import pandas as pd
from typing import Dict, Any, List, Tuple, Optional
from sklearn.ensemble import IsolationForest
from sklearn.preprocessing import RobustScaler
from config import settings

FEATURE_NAMES = [
    "distance_km",
    "duration_min",
    "avg_speed_kmh",
    "max_speed_kmh",
    "speed_std",
    "stop_ratio",
    "max_implied_accel"
]

class TripAnomalyDetector:
    def __init__(self, model_path: Optional[str] = None):
        self.model_path = model_path or os.path.join(os.path.dirname(__file__), "isolation_forest.joblib")
        self.scaler = RobustScaler()
        self.model = IsolationForest(
            n_estimators=settings.N_ESTIMATORS,
            contamination=settings.CONTAMINATION,
            random_state=settings.RANDOM_STATE
        )
        self.is_trained = False
        self.feature_stats: Dict[str, Dict[str, float]] = {}
        
        # Thử nạp model đã lưu nếu có
        self.training_signature = None
        self.training_counts = {}
        self.load_model()
        
    def _extract_feature_vector(self, feat_dict: Dict[str, Any]) -> List[float]:
        return [float(feat_dict.get(k, 0.0)) for k in FEATURE_NAMES]
        
    def train(self, trips_features: List[Dict[str, Any]]) -> Dict[str, Any]:
        """
        Huấn luyện mô hình Isolation Forest trên danh sách các đặc trưng chuyến đi thực tế.
        """
        if not trips_features or len(trips_features) < 1:
            return {"status": "error", "message": "Không có đủ dữ liệu chuyến đi để huấn luyện"}
            
        data = [self._extract_feature_vector(f) for f in trips_features]
        X = np.array(data)
        
        # Tính toán phân phối thống kê để phục vụ việc giải thích (Explainability)
        df = pd.DataFrame(X, columns=FEATURE_NAMES)
        self.feature_stats = {}
        for col in FEATURE_NAMES:
            q25 = float(df[col].quantile(0.25))
            median = float(df[col].median())
            q75 = float(df[col].quantile(0.75))
            iqr = q75 - q25
            self.feature_stats[col] = {
                "median": median,
                "q25": q25,
                "q75": q75,
                "iqr": iqr if iqr > 1e-4 else 1.0,
                "max": float(df[col].max())
            }
            
        # Fit Scaler và Isolation Forest
        X_scaled = self.scaler.fit_transform(X)
        self.model.fit(X_scaled)
        self.is_trained = True
        
        # Lưu model
        self.save_model()
        
        return {
            "status": "success",
            "samples_count": len(trips_features),
            "features_used": FEATURE_NAMES,
            "feature_stats": self.feature_stats
        }
        
    def predict_trip(self, trip_features: Dict[str, Any]) -> Dict[str, Any]:
        """
        Dự đoán mức độ bất thường cho một chuyến đi:
        Trả về 3 trạng thái phân loại rõ ràng:
        - status: 'NORMAL' | 'ANOMALOUS' | 'INSUFFICIENT_DATA'
        - anomaly_score: [0.0, 1.0] (Càng cao càng bất thường)
        - is_anomaly: bool
        - risk_level: 'NORMAL' | 'SUSPICIOUS' | 'HIGH_RISK'
        - reasons: Danh sách các lý do giải thích dựa trên đặc trưng vật lý và quy tắc
        """
        # BƯỚC 1: Kiểm tra dữ liệu không đủ hoặc không đáng tin cậy -> INSUFFICIENT_DATA
        point_count = trip_features.get("point_count")
        valid_points = trip_features.get("valid_point_count", point_count)
        duration_min = trip_features.get("duration_min", 0.0)
        distance_km = trip_features.get("distance_km", 0.0)
        
        is_insufficient = False
        if point_count is not None and (point_count < 3 or (valid_points is not None and valid_points < 3)):
            is_insufficient = True
        elif duration_min < 1.0 and distance_km < 0.03:
            is_insufficient = True
        
        if is_insufficient:
            return {
                "status": "INSUFFICIENT_DATA",
                "anomaly_score": 0.0,
                "is_anomaly": False,
                "risk_level": "NORMAL",
                "reasons": ["Dữ liệu GPS quá ít (< 3 điểm) hoặc hành trình quá ngắn để đánh giá tin cậy."],
                "features": trip_features
            }

        vec = self._extract_feature_vector(trip_features)
        X = np.array([vec])
        
        # Nếu chưa huấn luyện với đủ dữ liệu, dùng rule-based anomaly scoring dựa trên thống kê vật lý
        if not self.is_trained:
            return self._heuristic_score(trip_features)
            
        try:
            X_scaled = self.scaler.transform(X)
            # decision_function: âm cho anomaly, dương cho inlier
            raw_score = float(self.model.decision_function(X_scaled)[0])
            raw_pred = int(self.model.predict(X_scaled)[0])
            
            # Chuẩn hóa về [0.0, 1.0] qua hàm Sigmoid với hệ số dốc 10.0
            anomaly_score = 1.0 / (1.0 + np.exp(10.0 * raw_score))
            anomaly_score = round(float(anomaly_score), 3)
            
            # Trích xuất lý do giải thích (Explainability)
            reasons = self._explain_anomalies(trip_features)
            
            # Kết luận bất thường nếu mô hình predict = -1 HOẶC score >= 0.50 HOẶC vi phạm quy tắc an toàn
            has_rule_violation = any("vượt ngưỡng" in r or "đột ngột" in r or "bất thường" in r or "xe cơ giới" in r for r in reasons)
            is_anomaly = (raw_pred == -1) or (anomaly_score >= 0.50) or has_rule_violation
            
            if is_anomaly:
                status = "ANOMALOUS"
                if anomaly_score >= 0.65 or trip_features.get("max_speed_kmh", 0) > 60 or trip_features.get("max_implied_accel", 0) > 5.0:
                    risk_level = "HIGH_RISK"
                else:
                    risk_level = "SUSPICIOUS"
            else:
                status = "NORMAL"
                risk_level = "NORMAL"
                reasons = ["Các chỉ số vận hành nằm trong giới hạn hành vi bình thường"]
            
            return {
                "status": status,
                "anomaly_score": anomaly_score,
                "is_anomaly": is_anomaly,
                "risk_level": risk_level,
                "reasons": reasons,
                "features": trip_features
            }
        except Exception as e:
            # Fallback an toàn nếu có lỗi
            return self._heuristic_score(trip_features)
            
    def _explain_anomalies(self, features: Dict[str, Any]) -> List[str]:
        """Giải thích các đặc trưng dị biệt dựa trên phân vị IQR, quy tắc nghiệp vụ và ngưỡng an toàn vật lý."""
        reasons = []
        
        max_speed = features.get("max_speed_kmh", 0.0)
        avg_speed = features.get("avg_speed_kmh", 0.0)
        max_accel = features.get("max_implied_accel", 0.0)
        stop_ratio = features.get("stop_ratio", 0.0)
        stop_duration_min = features.get("stop_duration_min", 0.0)
        duration_min = features.get("duration_min", 0.0)
        distance_km = features.get("distance_km", 0.0)
        route_summary = features.get("route_summary", "")
        departure_hour = features.get("departure_hour")
        activity_type = features.get("activity_type", "")
        is_walking = (activity_type == "WALKING") or ("Nhà" in route_summary and "Trường" in route_summary)
        
        # 1. Tốc độ & Quy tắc đi bộ / cơ giới
        if is_walking and max_speed > 25.0:
            reasons.append(f"Vận tốc cực đại ({max_speed:.1f} km/h) vượt ngưỡng đi bộ đô thị (nghi vấn đi xe cơ giới)")
        elif not is_walking and max_speed > 70.0:
            reasons.append(f"Vận tốc cực đại vượt ngưỡng an toàn đô thị ({max_speed:.1f} km/h)")
        elif avg_speed > 0 and max_speed > avg_speed * 3.0 and max_speed > 45.0:
            reasons.append(f"Tốc độ cực đại cao bất thường so với vận tốc trung bình ({max_speed:.1f} km/h vs {avg_speed:.1f} km/h)")
            
        # 2. Gia tốc
        if max_accel > 4.5:
            reasons.append(f"Gia tốc thay đổi đột ngột hoặc phanh gấp ({max_accel:.1f} m/s²)")
            
        # 3. Dừng đỗ bất thường
        if stop_duration_min > 20.0:
            reasons.append(f"Thời gian dừng đỗ kéo dài bất thường ({stop_duration_min:.1f} phút)")
        elif duration_min > 30.0 and distance_km < 0.2 and stop_ratio > 0.85:
            reasons.append(f"Phương tiện bật máy nhưng đứng yên kéo dài ({duration_min:.0f} phút, dừng {stop_ratio*100:.0f}%)")
            
        # 4. Tương quan quãng đường / lộ trình mẫu
        if "Nhà" in route_summary and "Trường" in route_summary and distance_km > 2.0:
            reasons.append(f"Quãng đường ({distance_km:.2f} km) dài bất thường so với lộ trình mẫu Nhà ↔ Trường (~0.5 km)")
        elif duration_min > 10.0 and distance_km > 0.1 and avg_speed < 1.0:
            reasons.append(f"Tốc độ trung bình quá thấp so với thời lượng chuyến ({avg_speed:.1f} km/h)")
            
        # 5. Khung giờ di chuyển
        if departure_hour is not None and (departure_hour >= 23 or departure_hour <= 4):
            reasons.append(f"Hành trình xuất phát vào khung giờ đêm bất thường ({departure_hour:02d}:00)")
            
        return reasons
        
    def _heuristic_score(self, features: Dict[str, Any]) -> Dict[str, Any]:
        """Tính điểm dự phòng dựa trên nguyên lý vật lý khi model chưa được huấn luyện."""
        point_count = features.get("point_count")
        valid_points = features.get("valid_point_count", point_count)
        duration_min = features.get("duration_min", 0.0)
        distance_km = features.get("distance_km", 0.0)
        
        is_insufficient = False
        if point_count is not None and (point_count < 3 or (valid_points is not None and valid_points < 3)):
            is_insufficient = True
        elif duration_min < 1.0 and distance_km < 0.03:
            is_insufficient = True
            
        if is_insufficient:
            return {
                "status": "INSUFFICIENT_DATA",
                "anomaly_score": 0.0,
                "is_anomaly": False,
                "risk_level": "NORMAL",
                "reasons": ["Dữ liệu GPS quá ít (< 3 điểm) hoặc hành trình quá ngắn để đánh giá tin cậy."],
                "features": features
            }
            
        score = 0.1
        reasons = []
        
        max_speed = features.get("max_speed_kmh", 0.0)
        max_accel = features.get("max_implied_accel", 0.0)
        stop_ratio = features.get("stop_ratio", 0.0)
        stop_duration_min = features.get("stop_duration_min", 0.0)
        
        if max_speed > 25.0:
            score += 0.40
            reasons.append(f"Vận tốc ({max_speed:.1f} km/h) vượt ngưỡng đi bộ đô thị (nghi vấn đi xe cơ giới)")
        if max_accel > 4.5:
            score += 0.30
            reasons.append(f"Gia tốc thay đổi đột ngột ({max_accel:.1f} m/s²)")
        if stop_duration_min > 20.0 or (duration_min > 20.0 and distance_km < 0.1 and stop_ratio > 0.8):
            score += 0.25
            reasons.append(f"Thời gian dừng đỗ kéo dài bất thường ({stop_duration_min:.0f} phút)")
            
        score = min(0.95, round(score, 3))
        is_anomaly = score >= 0.50
        status = "ANOMALOUS" if is_anomaly else "NORMAL"
        risk = "HIGH_RISK" if score >= 0.65 else ("SUSPICIOUS" if score >= 0.50 else "NORMAL")
        
        if not reasons:
            reasons.append("Vận hành bình thường theo quy luật di chuyển")
            
        return {
            "status": status,
            "anomaly_score": score,
            "is_anomaly": is_anomaly,
            "risk_level": risk,
            "reasons": reasons,
            "features": features
        }
        
    def save_model(self):
        data = {
            "scaler": self.scaler, "model": self.model, "is_trained": self.is_trained,
            "feature_stats": self.feature_stats, "training_signature": self.training_signature,
            "training_counts": self.training_counts
        }
        with tempfile.NamedTemporaryFile(dir=os.path.dirname(os.path.abspath(self.model_path)), delete=False) as tmp:
            path = tmp.name
        try:
            joblib.dump(data, path)
            os.replace(path, self.model_path)
        finally:
            if os.path.exists(path):
                os.unlink(path)

    def load_model(self):
        if os.path.exists(self.model_path):
            try:
                data = joblib.load(self.model_path)
                self.training_signature = data.get("training_signature")
                self.training_counts = data.get("training_counts", {})
                self.scaler = data.get("scaler", self.scaler)
                self.model = data.get("model", self.model)
                self.feature_stats = data.get("feature_stats", {})
                self.is_trained = data.get("is_trained", False)
            except Exception:
                self.is_trained = False
