const express = require("express");
const router = express.Router();
const mongoose = require("mongoose");
const jwt = require("jsonwebtoken");
const TripAnomaly = require("../models/TripAnomaly");

const AI_SERVICE_URL = process.env.AI_SERVICE_URL || "http://127.0.0.1:8000";
const AI_API_KEY = process.env.AI_API_KEY || "gps_tracker_ai_secret_key_2026";
const AI_TIMEOUT_MS = 6000;
const GUEST_OBJECT_ID = new mongoose.Types.ObjectId("672c8b000000000000000001");

/**
 * Optional Authentication Middleware:
 * Nếu client có token hợp lệ -> giải mã req.user
 * Nếu client chưa đăng nhập -> tự động dùng guest fallback, KHÔNG chặn lỗi 401
 */
function optionalAuth(req, res, next) {
  const auth = req.headers.authorization;
  if (!auth) {
    req.user = { _id: GUEST_OBJECT_ID, username: "guest", isGuest: true };
    return next();
  }

  const parts = auth.split(" ");
  if (parts.length === 2 && parts[0] === "Bearer") {
    try {
      const decoded = jwt.verify(parts[1], process.env.JWT_SECRET || "secret");
      req.user = decoded;
      return next();
    } catch (err) {
      // Token hết hạn hoặc không hợp lệ -> fallback guest an toàn
      req.user = { _id: GUEST_OBJECT_ID, username: "guest", isGuest: true };
      return next();
    }
  }

  req.user = { _id: GUEST_OBJECT_ID, username: "guest", isGuest: true };
  next();
}

/**
 * GET /api/ai/baseline
 * Lấy hồ sơ hành vi chuẩn Nhà <-> Trường (Baseline Profile)
 */
router.get("/baseline", async (req, res) => {
  try {
    const response = await fetch(`${AI_SERVICE_URL}/baseline`, {
      method: "GET",
      signal: AbortSignal.timeout(3000)
    });
    if (response.ok) {
      const data = await response.json();
      return res.json({ success: true, baseline: data });
    }
  } catch (err) {
    console.warn("[AI Backend] Dùng fallback cho /baseline:", err.message);
  }

  // Fallback Baseline nếu Python service offline
  res.json({
    success: true,
    baseline: {
      route_name: "Nhà ↔ Trường",
      home_location: { latitude: 21.004869, longitude: 105.840545, name: "Nhà" },
      school_location: { latitude: 21.007500, longitude: 105.842647, name: "Trường" },
      normal_distance_km_range: [0.45, 0.55],
      normal_duration_min_range: [7.0, 14.0],
      normal_avg_speed_kmh_range: [3.5, 5.5],
      normal_max_speed_kmh: 6.5,
      max_safe_speed_kmh: 25.0,
      safe_departure_windows: [
        { label: "Chuyến sáng", start: "06:30", end: "08:00" },
        { label: "Chuyến chiều", start: "16:30", end: "18:30" }
      ],
      learned_from_trips: 20,
      activity_type: "WALKING"
    }
  });
});

/**
 * GET /api/ai/anomalies/:deviceId
 * Lấy lịch sử phân tích và đánh giá hành trình của thiết bị
 * Query params: ?status=ALL|NORMAL|ANOMALOUS|INSUFFICIENT_DATA
 */
router.get("/anomalies/:deviceId", optionalAuth, async (req, res) => {
  try {
    const { deviceId } = req.params;
    const { status } = req.query;

    const query = { deviceId };
    if (status && status !== "ALL") {
      query.status = status;
    }

    const anomalies = await TripAnomaly.find(query)
      .sort({ startTime: -1 })
      .limit(60);

    res.json({
      success: true,
      count: anomalies.length,
      anomalies
    });
  } catch (error) {
    console.error("Lỗi khi lấy danh sách phân tích AI:", error);
    res.status(500).json({ success: false, message: "Lỗi máy chủ khi lấy dữ liệu phân tích AI" });
  }
});

/**
 * POST /api/ai/analyze-latest/:deviceId
 * Kích hoạt phân tích dữ liệu ThingSpeak mới nhất qua AI Service
 */
router.post("/analyze-latest/:deviceId", optionalAuth, async (req, res) => {
  const { deviceId } = req.params;
  const channelId = req.body.channelId || deviceId || "3348114";
  const targetUserId = req.user && req.user._id ? req.user._id : GUEST_OBJECT_ID;

  try {
    console.log(`[AI Backend] Đang yêu cầu AI Service phân tích feeds cho channel ${channelId}...`);

    let aiResponse;
    try {
      const response = await fetch(`${AI_SERVICE_URL}/analyze/feeds`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "X-API-Key": AI_API_KEY
        },
        body: JSON.stringify({
          channel_id: channelId
        }),
        signal: AbortSignal.timeout(AI_TIMEOUT_MS)
      });

      if (!response.ok) {
        throw new Error(`AI Service HTTP error ${response.status}: ${await response.text()}`);
      }

      aiResponse = await response.json();
    } catch (aiError) {
      console.warn("[AI Backend] AI Service không phản hồi hoặc timeout:", aiError.message);
      
      const cached = await TripAnomaly.find({ deviceId }).sort({ startTime: -1 });

      return res.json({
        success: true,
        aiStatus: "unavailable",
        message: "Dịch vụ AI đang bận hoặc offline. Hiển thị kết quả đã phân tích gần nhất.",
        count: cached.length,
        anomalies: cached
      });
    }

    const trips = aiResponse.results || [];
    const savedRecords = [];

    for (const trip of trips) {
      const startTime = trip.start_time ? new Date(trip.start_time) : new Date();
      const endTime = trip.end_time ? new Date(trip.end_time) : new Date();

      // Upsert chống trùng lặp theo cặp deviceId + tripId
      const record = await TripAnomaly.findOneAndUpdate(
        { deviceId, tripId: trip.trip_id },
        {
          userId: targetUserId,
          deviceId,
          tripId: trip.trip_id,
          startTime,
          endTime,
          distanceKm: trip.distance_km || 0,
          durationMinutes: trip.duration_min || 0,
          avgSpeedKmH: trip.avg_speed_kmh || 0,
          maxSpeedKmH: trip.max_speed_kmh || 0,
          status: trip.status || (trip.is_anomaly ? "ANOMALOUS" : "NORMAL"),
          riskLevel: trip.risk_level || "NORMAL",
          routeSummary: trip.route_summary || "Lộ trình tự do",
          stopDurationMinutes: trip.stop_duration_min || 0,
          stopCount: trip.stop_count || 0,
          isSimulated: trip.is_simulated || false,
          displayPoints: trip.display_points || [],
          anomalyScore: trip.anomaly_score || 0,
          isAnomaly: trip.is_anomaly || false,
          reasons: trip.reasons || [],
          anomalyPoints: trip.anomaly_points || [],
          analyzedAt: new Date()
        },
        { upsert: true, new: true }
      );
      savedRecords.push(record);
    }

    // Sắp xếp chuyến mới nhất lên đầu
    savedRecords.sort((a, b) => b.startTime - a.startTime);

    res.json({
      success: true,
      aiStatus: "online",
      message: `Đã phân tích ${savedRecords.length} hành trình bằng mô hình AI & quy tắc đánh giá`,
      count: savedRecords.length,
      anomalies: savedRecords
    });
  } catch (error) {
    console.error("[AI Backend] Lỗi xử lý:", error);
    res.status(500).json({
      success: false,
      message: "Lỗi hệ thống khi phân tích hành trình bằng AI: " + error.message
    });
  }
});

/**
 * POST /api/ai/analyze-trip/:deviceId
 * Phân tích một chuyến đi cụ thể được gửi từ Client (Android)
 */
router.post("/analyze-trip/:deviceId", optionalAuth, async (req, res) => {
  const { deviceId } = req.params;
  const { tripId, points } = req.body;
  const targetUserId = req.user && req.user._id ? req.user._id : GUEST_OBJECT_ID;

  if (!points || !Array.isArray(points) || points.length < 2) {
    return res.status(400).json({
      success: false,
      message: "Cần tối thiểu 2 điểm GPS hợp lệ để phân tích"
    });
  }

  try {
    const response = await fetch(`${AI_SERVICE_URL}/analyze/trip`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-API-Key": AI_API_KEY
      },
      body: JSON.stringify({
        trip_id: tripId || `custom_${Date.now()}`,
        points
      }),
      signal: AbortSignal.timeout(AI_TIMEOUT_MS)
    });

    if (!response.ok) {
      throw new Error(`AI Service status ${response.status}`);
    }

    const result = await response.json();
    const feat = result.features || {};

    const record = await TripAnomaly.findOneAndUpdate(
      { deviceId, tripId: result.trip_id },
      {
        userId: targetUserId,
        deviceId,
        tripId: result.trip_id,
        startTime: feat.start_time ? new Date(feat.start_time) : new Date(),
        endTime: feat.end_time ? new Date(feat.end_time) : new Date(),
        distanceKm: feat.distance_km || 0,
        durationMinutes: feat.duration_min || 0,
        avgSpeedKmH: feat.avg_speed_kmh || 0,
        maxSpeedKmH: feat.max_speed_kmh || 0,
        status: result.status || "NORMAL",
        riskLevel: result.risk_level || "NORMAL",
        routeSummary: result.route_summary || feat.route_summary || "Lộ trình tự do",
        stopDurationMinutes: result.stop_duration_min || feat.stop_duration_min || 0,
        stopCount: result.stop_count || feat.stop_count || 0,
        isSimulated: result.is_simulated || feat.is_simulated || false,
        displayPoints: result.display_points || feat.display_points || [],
        anomalyScore: result.anomaly_score || 0,
        isAnomaly: result.is_anomaly || false,
        reasons: result.reasons || [],
        anomalyPoints: result.anomaly_points || [],
        analyzedAt: new Date()
      },
      { upsert: true, new: true }
    );

    res.json({
      success: true,
      aiStatus: "online",
      anomaly: record
    });
  } catch (error) {
    console.warn("[AI Backend] Không thể gọi AI Service:", error.message);
    res.status(503).json({
      success: false,
      aiStatus: "unavailable",
      message: "Dịch vụ AI không khả dụng: " + error.message
    });
  }
});

module.exports = router;
