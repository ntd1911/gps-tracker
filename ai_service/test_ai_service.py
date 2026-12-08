import unittest
from unittest.mock import patch
from datetime import datetime
from pipeline import (
    haversine_distance_meters,
    clean_and_parse_points,
    segment_trips,
    extract_trip_features,
    find_anomaly_points,
    process_gps_cleaning_pipeline,
    calculate_cleaned_trip_metrics,
    GpsCleaningConfig,
    GpsPointStatus
)
from model import TripAnomalyDetector

class TestGpsCleaningPipeline(unittest.TestCase):
    """
    Bộ kiểm thử 6 kịch bản theo yêu cầu của Pipeline làm sạch dữ liệu GPS:
    1. Xe đứng yên nhưng tọa độ dao động (GPS drift)
    2. Xe di chuyển bình thường
    3. GPS nhảy bất thường (Spike/Jump)
    4. Bản ghi trùng lặp
    5. Thiếu GPS trong thời gian dài (GPS Gap)
    6. Tọa độ không hợp lệ
    """

    def setUp(self):
        self.config = GpsCleaningConfig(
            stop_window_seconds=180.0,   # 3 phút
            stop_radius_meters=25.0,      # 25 mét
            max_reasonable_speed_kmh=130.0,
            max_gap_seconds=600.0,        # 10 phút
            duplicate_tolerance_seconds=1.0
        )

    def test_gps_drift_when_stopped(self):
        """Kịch bản 1: Xe đứng yên 5 phút nhưng tọa độ trôi dạt 5-15m do nhiễu đa đường."""
        base_lat, base_lon = 20.2445, 105.9853
        base_time = 1700000000.0
        
        # 10 điểm dao động nhỏ quanh điểm gốc trong 300 giây (5 phút)
        drift_points = []
        for i in range(10):
            drift_points.append({
                "latitude": base_lat + (0.00008 if i % 2 == 0 else -0.00008),
                "longitude": base_lon + (0.00005 if i % 3 == 0 else -0.00005),
                "speed": 0.5 if i % 2 == 0 else 0.0,
                "satellites": 8,
                "timestamp": base_time + (i * 30.0)
            })
            
        cleaned = process_gps_cleaning_pipeline(drift_points, self.config)
        metrics = calculate_cleaned_trip_metrics(cleaned, self.config)
        
        # Tất cả các điểm phải được nhận diện là STOPPED
        self.assertTrue(all(p["status"] == GpsPointStatus.STOPPED.value for p in cleaned))
        # Quãng đường di chuyển thật phải được triệt tiêu (0.0 km)
        self.assertEqual(metrics["distance_km"], 0.0)
        # Giữ lại thời gian dừng cho AI (>= 4 phút)
        self.assertTrue(metrics["stop_duration_min"] >= 4.0)

    def test_vehicle_moving_normally(self):
        """Kịch bản 2: Xe di chuyển bình thường trên đường (vận tốc 35-40 km/h)."""
        base_lat, base_lon = 20.2445, 105.9853
        base_time = 1700000000.0
        
        moving_points = []
        for i in range(5):
            moving_points.append({
                "latitude": base_lat + (i * 0.0018),   # Mỗi bước ~200m
                "longitude": base_lon + (i * 0.0010),
                "speed": 36.0,
                "satellites": 10,
                "timestamp": base_time + (i * 20.0)
            })
            
        cleaned = process_gps_cleaning_pipeline(moving_points, self.config)
        metrics = calculate_cleaned_trip_metrics(cleaned, self.config)
        
        # Các điểm di chuyển liên tiếp phải được gán trạng thái MOVING
        moving_count = sum(1 for p in cleaned if p["status"] == GpsPointStatus.MOVING.value)
        self.assertTrue(moving_count >= 4)
        # Quãng đường tích lũy thực tế > 0.5 km
        self.assertTrue(metrics["distance_km"] > 0.5)
        self.assertTrue(metrics["max_speed_kmh"] >= 35.0)

    def test_abnormal_gps_jump(self):
        """Kịch bản 3: GPS nhảy bất thường (tọa độ vọt đi 3 km chỉ sau 5 giây -> v > 2000 km/h)."""
        base_time = 1700000000.0
        jump_points = [
            {"latitude": 20.2445, "longitude": 105.9853, "speed": 30.0, "timestamp": base_time},
            {"latitude": 20.2460, "longitude": 105.9860, "speed": 35.0, "timestamp": base_time + 15.0},
            # Điểm nhảy bất thường cực đoan
            {"latitude": 20.2800, "longitude": 106.0100, "speed": 35.0, "timestamp": base_time + 20.0},
            # Quay lại điểm bình thường
            {"latitude": 20.2475, "longitude": 105.9868, "speed": 32.0, "timestamp": base_time + 35.0}
        ]
        
        cleaned = process_gps_cleaning_pipeline(jump_points, self.config)
        metrics = calculate_cleaned_trip_metrics(cleaned, self.config)
        
        # Điểm nhảy phải được gắn nhãn GPS_NOISE
        jump_pt = cleaned[2]
        self.assertEqual(jump_pt["status"], GpsPointStatus.GPS_NOISE.value)
        self.assertTrue(jump_pt["implied_speed_kmh"] > self.config.max_reasonable_speed_kmh)
        
        # Polyline hiển thị KHÔNG được chứa tọa độ điểm nhảy
        display_lats = [p["latitude"] for p in metrics["display_points"]]
        self.assertNotIn(20.2800, display_lats)
        # Dữ liệu gốc vẫn được bảo toàn
        self.assertEqual(len(cleaned), 4)

    def test_duplicate_records(self):
        """Kịch bản 4: Bản ghi trùng lặp thời gian hoặc vị trí."""
        base_time = 1700000000.0
        dup_points = [
            {"latitude": 20.2445, "longitude": 105.9853, "speed": 20.0, "timestamp": base_time},
            # Bản ghi trùng mốc thời gian và vị trí
            {"latitude": 20.2445, "longitude": 105.9853, "speed": 20.0, "timestamp": base_time},
            {"latitude": 20.2450, "longitude": 105.9855, "speed": 22.0, "timestamp": base_time + 10.0}
        ]
        
        cleaned = process_gps_cleaning_pipeline(dup_points, self.config)
        self.assertEqual(cleaned[1]["status"], GpsPointStatus.INVALID.value)
        self.assertIn("trùng lặp", cleaned[1]["reason"])

    def test_long_gps_gap(self):
        """Kịch bản 5: Mất tín hiệu GPS trong thời gian dài (15 phút > 10 phút ngưỡng maxGap)."""
        base_time = 1700000000.0
        gap_points = [
            {"latitude": 20.2445, "longitude": 105.9853, "speed": 25.0, "timestamp": base_time},
            {"latitude": 20.2455, "longitude": 105.9858, "speed": 30.0, "timestamp": base_time + 20.0},
            # Mất tín hiệu 15 phút = 900 giây
            {"latitude": 20.2500, "longitude": 105.9900, "speed": 20.0, "timestamp": base_time + 920.0},
            {"latitude": 20.2510, "longitude": 105.9910, "speed": 25.0, "timestamp": base_time + 940.0}
        ]
        
        cleaned = process_gps_cleaning_pipeline(gap_points, self.config)
        gap_pt = cleaned[2]
        self.assertEqual(gap_pt["status"], GpsPointStatus.GPS_GAP.value)
        self.assertIn("Gián đoạn GPS", gap_pt["reason"])

    def test_invalid_coordinates(self):
        """Kịch bản 6: Tọa độ không hợp lệ ((0,0), ngoài phạm vi trái đất, NaN)."""
        invalid_points = [
            {"latitude": 0.0, "longitude": 0.0, "speed": 0.0, "timestamp": 1700000000.0},
            {"latitude": 95.0, "longitude": 105.0, "speed": 10.0, "timestamp": 1700000010.0},
            {"latitude": 20.2445, "longitude": 195.0, "speed": 15.0, "timestamp": 1700000020.0},
            {"latitude": 20.2445, "longitude": 105.9853, "speed": 25.0, "timestamp": 1700000030.0}
        ]
        
        cleaned = process_gps_cleaning_pipeline(invalid_points, self.config)
        self.assertEqual(cleaned[0]["status"], GpsPointStatus.INVALID.value)
        self.assertEqual(cleaned[1]["status"], GpsPointStatus.INVALID.value)
        self.assertEqual(cleaned[2]["status"], GpsPointStatus.INVALID.value)
        self.assertNotEqual(cleaned[3]["status"], GpsPointStatus.INVALID.value)

class TestAiPipelineAndModel(unittest.TestCase):
    def test_haversine_distance(self):
        lat1, lon1 = 20.2445, 105.9853
        lat2, lon2 = 20.2545, 105.9853
        dist = haversine_distance_meters(lat1, lon1, lat2, lon2)
        self.assertTrue(1100 < dist < 1120, f"Distance expected ~1112m, got {dist}")

    def test_clean_and_parse_points(self):
        raw = [
            {"field1": "0.0", "field2": "0.0", "field3": "0", "created_at": "2026-05-17T09:26:00Z"},
            {"field1": "100.0", "field2": "105.0", "field3": "0", "created_at": "2026-05-17T09:26:10Z"},
            {"field1": "20.2445", "field2": "105.9853", "field3": "35.5", "field4": "9", "created_at": "2026-05-17T09:26:20Z"},
            {"field1": "20.2450", "field2": "105.9860", "field3": "40.0", "field4": "10", "created_at": "2026-05-17T09:26:40Z"}
        ]
        cleaned = clean_and_parse_points(raw)
        self.assertEqual(len(cleaned), 2)
        self.assertAlmostEqual(cleaned[0]["latitude"], 20.2445)
        self.assertEqual(cleaned[0]["speed"], 35.5)
        self.assertEqual(cleaned[0]["satellites"], 9)

    def test_trip_segmentation(self):
        pts = [
            {"latitude": 20.24, "longitude": 105.98, "speed": 20.0, "timestamp": 1000.0, "time_iso": "t1"},
            {"latitude": 20.25, "longitude": 105.98, "speed": 25.0, "timestamp": 1020.0, "time_iso": "t2"},
            {"latitude": 20.26, "longitude": 105.98, "speed": 30.0, "timestamp": 1040.0, "time_iso": "t3"},
            {"latitude": 20.27, "longitude": 105.98, "speed": 15.0, "timestamp": 2000.0, "time_iso": "t4"},
            {"latitude": 20.28, "longitude": 105.98, "speed": 18.0, "timestamp": 2020.0, "time_iso": "t5"},
            {"latitude": 20.29, "longitude": 105.98, "speed": 22.0, "timestamp": 2040.0, "time_iso": "t6"},
        ]
        trips = segment_trips(pts, max_gap_seconds=600.0, min_points=3)
        self.assertEqual(len(trips), 2)
        self.assertEqual(len(trips[0]), 3)
        self.assertEqual(len(trips[1]), 3)

    def test_extract_trip_features(self):
        pts = [
            {"latitude": 20.2400, "longitude": 105.9800, "speed": 0.0, "timestamp": 1000.0, "time_iso": "2026-05-17T09:00:00Z"},
            {"latitude": 20.2450, "longitude": 105.9800, "speed": 36.0, "timestamp": 1030.0, "time_iso": "2026-05-17T09:00:30Z"},
            {"latitude": 20.2500, "longitude": 105.9800, "speed": 45.0, "timestamp": 1060.0, "time_iso": "2026-05-17T09:01:00Z"},
        ]
        features = extract_trip_features(pts)
        self.assertEqual(features["point_count"], 3)
        self.assertEqual(features["duration_min"], 1.0)
        self.assertTrue(features["distance_km"] > 0.5)
        self.assertEqual(features["max_speed_kmh"], 45.0)

    def test_isolation_forest_detector(self):
        detector = TripAnomalyDetector(model_path="test_model.joblib")
        
        normal_trips = []
        for i in range(15):
            normal_trips.append({
                "distance_km": 5.0 + (i % 3),
                "duration_min": 15.0 + (i % 5),
                "avg_speed_kmh": 22.0 + (i % 4),
                "max_speed_kmh": 42.0 + (i % 6),
                "speed_std": 8.0,
                "stop_ratio": 0.20,
                "max_implied_accel": 1.8
            })
            
        train_res = detector.train(normal_trips)
        self.assertEqual(train_res["status"], "success")
        self.assertTrue(detector.is_trained)
        
        # Chuyến đi bình thường
        normal_test = {
            "distance_km": 6.0,
            "duration_min": 18.0,
            "avg_speed_kmh": 24.0,
            "max_speed_kmh": 45.0,
            "speed_std": 8.5,
            "stop_ratio": 0.22,
            "max_implied_accel": 1.9
        }
        pred_normal = detector.predict_trip(normal_test)
        self.assertFalse(pred_normal["is_anomaly"])
        self.assertEqual(pred_normal["risk_level"], "NORMAL")
        
        # Chuyến đi bất thường
        anomaly_test = {
            "distance_km": 1.2,
            "duration_min": 2.0,
            "avg_speed_kmh": 75.0,
            "max_speed_kmh": 120.0,
            "speed_std": 35.0,
            "stop_ratio": 0.05,
            "max_implied_accel": 8.5
        }
        pred_anomaly = detector.predict_trip(anomaly_test)
        self.assertTrue(pred_anomaly["is_anomaly"])
        self.assertIn(pred_anomaly["risk_level"], ["SUSPICIOUS", "HIGH_RISK"])
        
        import os
        if os.path.exists("test_model.joblib"):
            os.remove("test_model.joblib")

class TestFastApiEndpoints(unittest.TestCase):
    def setUp(self):
        from fastapi.testclient import TestClient
        # Patch auto_train_on_thingspeak để tránh call network 8000 records
        with patch("main.auto_train_on_thingspeak"):
            from main import app
            self.client = TestClient(app)
        self.headers = {"X-API-Key": "gps_tracker_ai_secret_key_2026"}

    def test_health_check(self):
        resp = self.client.get("/health")
        self.assertEqual(resp.status_code, 200)
        data = resp.json()
        self.assertEqual(data["status"], "online")

    def test_unauthorized_access(self):
        resp = self.client.post("/analyze/trip", json={"points": []})
        self.assertEqual(resp.status_code, 401)

    def test_analyze_trip_endpoint(self):
        pts = [
            {"latitude": 20.2445, "longitude": 105.9853, "speed": 10.0, "timestamp": 1000.0},
            {"latitude": 20.2450, "longitude": 105.9855, "speed": 25.0, "timestamp": 1020.0},
            {"latitude": 20.2460, "longitude": 105.9860, "speed": 35.0, "timestamp": 1040.0}
        ]
        resp = self.client.post("/analyze/trip", json={"trip_id": "test_trip_1", "points": pts}, headers=self.headers)
        self.assertEqual(resp.status_code, 200)
        data = resp.json()
        self.assertEqual(data["trip_id"], "test_trip_1")
        self.assertIn("anomaly_score", data)
        self.assertIn("risk_level", data)

    def test_trip_evaluation_three_states(self):
        """Kiểm tra đầy đủ 3 trạng thái phân loại: NORMAL, ANOMALOUS, INSUFFICIENT_DATA"""
        detector = TripAnomalyDetector(model_path="test_eval.joblib")
        
        # 1. INSUFFICIENT_DATA: Quá ít điểm GPS (< 3 điểm)
        insufficient_few_points = {
            "point_count": 2,
            "valid_point_count": 2,
            "duration_min": 0.5,
            "distance_km": 0.01
        }
        res_few = detector.predict_trip(insufficient_few_points)
        self.assertEqual(res_few["status"], "INSUFFICIENT_DATA")
        self.assertEqual(res_few["anomaly_score"], 0.0)
        self.assertFalse(res_few["is_anomaly"])
        
        # 2. NORMAL: Hành trình đi bộ Nhà -> Trường mẫu chuẩn
        normal_walking = {
            "point_count": 25,
            "valid_point_count": 25,
            "distance_km": 0.48,
            "duration_min": 9.5,
            "avg_speed_kmh": 4.2,
            "max_speed_kmh": 5.2,
            "speed_std": 0.6,
            "stop_ratio": 0.08,
            "max_implied_accel": 1.2,
            "route_summary": "Nhà → Trường",
            "activity_type": "WALKING"
        }
        res_normal = detector.predict_trip(normal_walking)
        self.assertEqual(res_normal["status"], "NORMAL")
        self.assertEqual(res_normal["risk_level"], "NORMAL")
        self.assertFalse(res_normal["is_anomaly"])
        
        # 3. ANOMALOUS: Vận tốc vọt lên 42 km/h (nghi vấn đi xe cơ giới)
        anomalous_walking = {
            "point_count": 25,
            "valid_point_count": 25,
            "distance_km": 2.8,
            "duration_min": 15.0,
            "avg_speed_kmh": 12.0,
            "max_speed_kmh": 42.0,
            "speed_std": 14.0,
            "stop_ratio": 0.1,
            "max_implied_accel": 5.8,
            "route_summary": "Nhà → Trường",
            "activity_type": "WALKING"
        }
        res_anom = detector.predict_trip(anomalous_walking)
        self.assertEqual(res_anom["status"], "ANOMALOUS")
        self.assertTrue(res_anom["is_anomaly"])
        self.assertIn(res_anom["risk_level"], ["SUSPICIOUS", "HIGH_RISK"])
        self.assertTrue(any("xe cơ giới" in r or "vượt ngưỡng" in r for r in res_anom["reasons"]))
        
        import os
        if os.path.exists("test_eval.joblib"):
            os.remove("test_eval.joblib")

    def test_baseline_endpoint(self):
        """Kiểm tra API /baseline trả về hồ sơ chuẩn."""
        resp = self.client.get("/baseline")
        self.assertEqual(resp.status_code, 200)
        data = resp.json()
        self.assertEqual(data["route_name"], "Nhà ↔ Trường")
        self.assertIn("normal_distance_km_range", data)
        self.assertIn("normal_avg_speed_kmh_range", data)

if __name__ == "__main__":
    unittest.main()
