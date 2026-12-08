package com.example.gpstracker.ai

import com.example.gpstracker.data.model.AiAnomaliesResponse
import com.example.gpstracker.data.model.TripAnomalyItem
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiAnomalyModelsTest {

    private val gson = Gson()

    @Test
    fun testDeserializeAiAnomaliesResponse_WithDoubleDuration() {
        val json = """
            {
                "success": true,
                "aiStatus": "online",
                "message": "Phân tích AI thành công",
                "count": 2,
                "anomalies": [
                    {
                        "_id": "67f123456789abcdef",
                        "deviceId": "3348114",
                        "tripId": "trip_20261026_113524",
                        "startTime": "2026-10-26T04:35:24.000Z",
                        "endTime": "2026-10-26T04:50:12.000Z",
                        "distanceKm": 0.012,
                        "durationMinutes": 14.8,
                        "avgSpeedKmH": 0.05,
                        "maxSpeedKmH": 1.1,
                        "anomalyScore": 0.436,
                        "isAnomaly": false,
                        "riskLevel": "NORMAL",
                        "reasons": [
                            "Các chỉ số vận hành nằm trong giới hạn bình thường"
                        ],
                        "anomalyPoints": [],
                        "analyzedAt": "2026-10-26T05:00:00.000Z"
                    },
                    {
                        "_id": "67f123456789abcdeg",
                        "deviceId": "3348114",
                        "tripId": "trip_20260517_163148",
                        "startTime": "2026-05-17T09:31:48.000Z",
                        "endTime": "2026-05-17T10:18:28.000Z",
                        "distanceKm": 6.68,
                        "durationMinutes": 46.7,
                        "avgSpeedKmH": 8.58,
                        "maxSpeedKmH": 42.23,
                        "anomalyScore": 0.841,
                        "isAnomaly": true,
                        "riskLevel": "HIGH_RISK",
                        "reasons": [
                            "Mô hình phát hiện 1 điểm dị thường cục bộ"
                        ],
                        "anomalyPoints": [
                            {
                                "latitude": 20.248402,
                                "longitude": 105.981163,
                                "speed": 42.23,
                                "timestamp": "2026-05-17 16:42:01",
                                "reason": "Vận tốc tăng vọt (42.2 km/h so với TB 8.6 km/h)"
                            }
                        ],
                        "analyzedAt": "2026-10-26T05:00:00.000Z"
                    }
                ]
            }
        """.trimIndent()

        val response = gson.fromJson(json, AiAnomaliesResponse::class.java)

        assertTrue(response.success)
        assertEquals("online", response.aiStatus)
        assertEquals(2, response.count)
        assertEquals(2, response.anomalies.size)

        val trip1 = response.anomalies[0]
        assertEquals("3348114", trip1.deviceId)
        assertEquals(14.8, trip1.durationMinutes, 0.001)
        assertEquals(0.012, trip1.distanceKm, 0.001)
        assertFalse(trip1.isAnomaly)
        assertEquals("NORMAL", trip1.riskLevel)
        assertTrue(trip1.anomalyPoints.isEmpty())

        val trip2 = response.anomalies[1]
        assertEquals(46.7, trip2.durationMinutes, 0.001)
        assertEquals(6.68, trip2.distanceKm, 0.001)
        assertTrue(trip2.isAnomaly)
        assertEquals("HIGH_RISK", trip2.riskLevel)
        assertEquals(1, trip2.anomalyPoints.size)

        val pt = trip2.anomalyPoints[0]
        assertEquals(20.248402, pt.latitude, 0.000001)
        assertEquals(105.981163, pt.longitude, 0.000001)
        assertEquals(42.23, pt.speed, 0.01)
    }

    @Test
    fun testThreeEvaluationStatuses_Normal_Anomalous_InsufficientData() {
        val json = """
            {
                "success": true,
                "count": 3,
                "anomalies": [
                    {
                        "tripId": "trip_normal_01",
                        "status": "NORMAL",
                        "routeSummary": "Nhà → Trường",
                        "distanceKm": 0.50,
                        "durationMinutes": 10.2,
                        "avgSpeedKmH": 4.1,
                        "maxSpeedKmH": 5.2,
                        "stopDurationMinutes": 1.5,
                        "stopCount": 1,
                        "isSimulated": true,
                        "anomalyScore": 0.12,
                        "isAnomaly": false,
                        "reasons": ["Chỉ số vận hành phù hợp với hồ sơ di chuyển chuẩn"]
                    },
                    {
                        "tripId": "trip_anom_02",
                        "status": "ANOMALOUS",
                        "routeSummary": "Nhà → Trường",
                        "distanceKm": 2.8,
                        "durationMinutes": 15.0,
                        "avgSpeedKmH": 11.2,
                        "maxSpeedKmH": 42.0,
                        "stopDurationMinutes": 0.5,
                        "stopCount": 0,
                        "isSimulated": false,
                        "anomalyScore": 0.82,
                        "isAnomaly": true,
                        "riskLevel": "HIGH_RISK",
                        "reasons": ["Vận tốc cực đại (42.0 km/h) vượt ngưỡng đi bộ đô thị (nghi vấn đi xe cơ giới)"]
                    },
                    {
                        "tripId": "trip_insufficient_03",
                        "status": "INSUFFICIENT_DATA",
                        "routeSummary": "Lộ trình tự do",
                        "distanceKm": 0.01,
                        "durationMinutes": 0.4,
                        "avgSpeedKmH": 0.0,
                        "maxSpeedKmH": 0.0,
                        "stopDurationMinutes": 0.0,
                        "stopCount": 0,
                        "isSimulated": false,
                        "anomalyScore": 0.0,
                        "isAnomaly": false,
                        "reasons": ["Dữ liệu GPS quá ít (< 3 điểm) hoặc hành trình quá ngắn để đánh giá tin cậy."]
                    }
                ]
            }
        """.trimIndent()

        val response = gson.fromJson(json, AiAnomaliesResponse::class.java)
        assertEquals(3, response.anomalies.size)

        // 1. Chuyến NORMAL
        val normal = response.anomalies[0]
        assertEquals("NORMAL", normal.status)
        assertEquals("Nhà → Trường", normal.routeSummary)
        assertTrue(normal.isSimulated)
        assertFalse(normal.isAnomaly)
        assertEquals(1, normal.stopCount)

        // 2. Chuyến ANOMALOUS
        val anomalous = response.anomalies[1]
        assertEquals("ANOMALOUS", anomalous.status)
        assertTrue(anomalous.isAnomaly)
        assertEquals(0.82, anomalous.anomalyScore, 0.001)
        assertEquals("HIGH_RISK", anomalous.riskLevel)

        // 3. Chuyến INSUFFICIENT_DATA
        val insufficient = response.anomalies[2]
        assertEquals("INSUFFICIENT_DATA", insufficient.status)
        assertEquals(0.0, insufficient.anomalyScore, 0.001)
        assertFalse(insufficient.isAnomaly)

        // Kiểm tra bộ lọc
        val filterAnom = response.anomalies.filter { it.status == "ANOMALOUS" }
        assertEquals(1, filterAnom.size)

        val filterNormal = response.anomalies.filter { it.status == "NORMAL" }
        assertEquals(1, filterNormal.size)

        val filterInsufficient = response.anomalies.filter { it.status == "INSUFFICIENT_DATA" }
        assertEquals(1, filterInsufficient.size)
    }

    @Test
    fun testAiBaselineProfileDeserialization() {
        val json = """
            {
                "route_name": "Nhà ↔ Trường",
                "normal_distance_km_range": [0.45, 0.55],
                "normal_duration_min_range": [7.0, 14.0],
                "normal_avg_speed_kmh_range": [3.5, 5.5],
                "normal_max_speed_kmh": 6.5,
                "max_safe_speed_kmh": 25.0,
                "learned_from_trips": 20,
                "activity_type": "WALKING"
            }
        """.trimIndent()

        val baseline = gson.fromJson(json, com.example.gpstracker.data.model.AiBaselineProfile::class.java)
        assertNotNull(baseline)
        assertEquals("Nhà ↔ Trường", baseline.routeName)
        assertEquals(20, baseline.learnedFromTrips)
        assertEquals(25.0, baseline.maxSafeSpeedKmH, 0.001)
        assertEquals("WALKING", baseline.activityType)
    }
}
