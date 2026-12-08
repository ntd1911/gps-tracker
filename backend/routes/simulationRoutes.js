const express = require("express");
const router = express.Router();
const fs = require("fs");
const path = require("path");
const mongoose = require("mongoose");
const SimulatedTrip = require("../models/SimulatedTrip");

const SIM_TRIPS_FILE = path.join(__dirname, "../data/simulated_trips.json");
const SIM_FEEDS_FILE = path.join(__dirname, "../data/simulated_feeds.json");

function getLocalSimulatedTrips() {
  if (fs.existsSync(SIM_TRIPS_FILE)) {
    const raw = fs.readFileSync(SIM_TRIPS_FILE, "utf-8");
    return JSON.parse(raw);
  }
  return [];
}

/**
 * GET /api/simulation/trips
 * Lấy danh sách 20 chuyến đi mô phỏng (hỗ trợ lọc theo date hoặc tripType)
 */
router.get("/trips", async (req, res) => {
  try {
    const { date, tripType } = req.query;

    // Kiểm tra MongoDB
    if (mongoose.connection.readyState === 1) {
      const query = {};
      if (date) query.dateFormatted = date;
      if (tripType) query.tripType = tripType;

      const trips = await SimulatedTrip.find(query).sort({ startTimeMillis: 1 });
      if (trips && trips.length > 0) {
        return res.json({
          success: true,
          source: "mongodb",
          count: trips.length,
          trips
        });
      }
    }

    // Fallback: đọc trực tiếp file JSON
    let trips = getLocalSimulatedTrips();
    if (date) {
      trips = trips.filter(t => t.dateFormatted === date);
    }
    if (tripType) {
      trips = trips.filter(t => t.trip_type === tripType);
    }

    res.json({
      success: true,
      source: "local_json",
      count: trips.length,
      trips
    });
  } catch (error) {
    console.error("Lỗi khi lấy dữ liệu chuyến đi mô phỏng:", error);
    res.status(500).json({ success: false, message: error.message });
  }
});

/**
 * GET /api/simulation/feeds
 * Lấy danh sách các điểm feeds GPS mô phỏng dạng ThingSpeak
 */
router.get("/feeds", async (req, res) => {
  try {
    if (fs.existsSync(SIM_FEEDS_FILE)) {
      const raw = fs.readFileSync(SIM_FEEDS_FILE, "utf-8");
      const feeds = JSON.parse(raw);
      return res.json({
        success: true,
        channel: {
          id: "SIMULATION_GPX",
          name: "Mô phỏng 10 ngày Nhà - Trường",
          field1: "latitude",
          field2: "longitude",
          field3: "speed",
          field4: "satellites"
        },
        feeds_count: feeds.length,
        feeds
      });
    }

    res.json({ success: true, feeds_count: 0, feeds: [] });
  } catch (error) {
    console.error("Lỗi khi lấy feeds mô phỏng:", error);
    res.status(500).json({ success: false, message: error.message });
  }
});

/**
 * POST /api/simulation/seed
 * Nạp dữ liệu mô phỏng từ file JSON vào MongoDB
 */
router.post("/seed", async (req, res) => {
  try {
    if (mongoose.connection.readyState !== 1) {
      return res.status(503).json({
        success: false,
        message: "MongoDB chưa kết nối. Dữ liệu mô phỏng vẫn sẵn sàng qua local JSON."
      });
    }

    const trips = getLocalSimulatedTrips();
    let inserted = 0;

    for (const t of trips) {
      await SimulatedTrip.findOneAndUpdate(
        { tripId: t.id },
        {
          tripId: t.id,
          tripType: t.trip_type,
          tripName: t.trip_name,
          activityType: t.activity_type || "WALKING",
          activityLabel: t.activity_label || "Đi bộ",
          isSimulated: true,
          startTimeMillis: t.startTimeMillis,
          endTimeMillis: t.endTimeMillis,
          startTimeFormatted: t.startTimeFormatted,
          endTimeFormatted: t.endTimeFormatted,
          dateFormatted: t.dateFormatted,
          durationMinutes: t.durationMinutes,
          distanceKm: t.distanceKm,
          avgSpeedKmH: t.avgSpeedKmH,
          maxSpeedKmH: t.maxSpeedKmH,
          stopCount: t.stopCount,
          pointCount: t.pointCount,
          points: t.points
        },
        { upsert: true, new: true }
      );
      inserted++;
    }

    res.json({
      success: true,
      message: `Đã nạp thành công ${inserted} chuyến đi mô phỏng vào MongoDB!`,
      count: inserted
    });
  } catch (error) {
    console.error("Lỗi khi nạp dữ liệu mô phỏng vào MongoDB:", error);
    res.status(500).json({ success: false, message: error.message });
  }
});

/**
 * DELETE /api/simulation
 * Xóa sạch toàn bộ dữ liệu mô phỏng trong MongoDB (không ảnh hưởng dữ liệu thật)
 */
router.delete("/", async (req, res) => {
  try {
    if (mongoose.connection.readyState === 1) {
      const result = await SimulatedTrip.deleteMany({ isSimulated: true });
      return res.json({
        success: true,
        message: `Đã xóa ${result.deletedCount} chuyến đi mô phỏng khỏi MongoDB. Dữ liệu thật được bảo toàn.`,
        deletedCount: result.deletedCount
      });
    }

    res.json({
      success: true,
      message: "Đã xóa chế độ mô phỏng."
    });
  } catch (error) {
    console.error("Lỗi khi xóa dữ liệu mô phỏng:", error);
    res.status(500).json({ success: false, message: error.message });
  }
});

module.exports = router;
