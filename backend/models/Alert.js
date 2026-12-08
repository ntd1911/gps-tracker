const mongoose = require("mongoose");

const AlertSchema = new mongoose.Schema({
  userId: {
    type: String,
    required: true
  },
  deviceId: {
    type: String,
    required: true
  },
  type: {
    type: String,
    enum: ["GEOFENCE_EXIT", "GEOFENCE_ENTER", "OVERSPEED", "SIGNAL_LOST", "GPS_JUMP", "LIVE_TRIP"],
    required: true
  },
  severity: {
    type: String,
    enum: ["HIGH", "MEDIUM", "LOW"],
    default: "MEDIUM"
  },
  title: {
    type: String,
    required: true
  },
  description: {
    type: String,
    required: true
  },
  lat: {
    type: Number
  },
  lng: {
    type: Number
  },
  speed: {
    type: Number,
    default: 0
  },
  createdAt: {
    type: Date,
    default: Date.now
  },
  liveActive: Boolean,
  hidden: Boolean,
  liveLast: Date,
  liveReason: String,
  smsStage: Number,
  firstSmsAt: Date,
  secondSmsAt: Date,
  isRead: {
    type: Boolean,
    default: false
  }
});

module.exports = mongoose.model("Alert", AlertSchema);
