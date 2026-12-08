const mongoose = require("mongoose");

const AnomalyPointSchema = new mongoose.Schema({
  latitude: { type: Number, required: true },
  longitude: { type: Number, required: true },
  speed: { type: Number, default: 0 },
  timestamp: { type: String, default: "" },
  reason: { type: String, default: "" }
}, { _id: false });

const TripAnomalySchema = new mongoose.Schema({
  userId: {
    type: mongoose.Schema.Types.ObjectId,
    ref: "User",
    required: true
  },
  deviceId: {
    type: String,
    required: true,
    index: true
  },
  tripId: {
    type: String,
    required: true
  },
  startTime: {
    type: Date,
    required: true
  },
  endTime: {
    type: Date,
    required: true
  },
  distanceKm: {
    type: Number,
    default: 0
  },
  durationMinutes: {
    type: Number,
    default: 0
  },
  avgSpeedKmH: {
    type: Number,
    default: 0
  },
  maxSpeedKmH: {
    type: Number,
    default: 0
  },
  anomalyScore: {
    type: Number,
    required: true,
    min: 0.0,
    max: 1.0
  },
  isAnomaly: {
    type: Boolean,
    default: false
  },
  status: {
    type: String,
    enum: ["NORMAL", "ANOMALOUS", "INSUFFICIENT_DATA"],
    default: "NORMAL"
  },
  riskLevel: {
    type: String,
    enum: ["NORMAL", "SUSPICIOUS", "HIGH_RISK"],
    default: "NORMAL"
  },
  routeSummary: {
    type: String,
    default: "Lộ trình tự do"
  },
  stopDurationMinutes: {
    type: Number,
    default: 0
  },
  stopCount: {
    type: Number,
    default: 0
  },
  isSimulated: {
    type: Boolean,
    default: false
  },
  displayPoints: [{
    latitude: { type: Number },
    longitude: { type: Number }
  }],
  reasons: [{
    type: String
  }],
  anomalyPoints: [AnomalyPointSchema],
  analyzedAt: {
    type: Date,
    default: Date.now
  }
});

// Chống phân tích trùng lặp theo cặp deviceId + tripId
TripAnomalySchema.index({ deviceId: 1, tripId: 1 }, { unique: true });

module.exports = mongoose.model("TripAnomaly", TripAnomalySchema);
