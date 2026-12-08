const mongoose = require("mongoose");

const GeofenceSchema = new mongoose.Schema({
  userId: {
    type: String,
    required: true
  },
  deviceId: {
    type: String,
    required: true
  },
  name: {
    type: String,
    default: "Vùng an toàn"
  },
  lat: {
    type: Number,
    required: true
  },
  lng: {
    type: Number,
    required: true
  },
  radius: {
    type: Number,
    default: 200 // mét
  },
  enabled: {
    type: Boolean,
    default: true
  },
  createdAt: {
    type: Date,
    default: Date.now
  }
});

module.exports = mongoose.model("Geofence", GeofenceSchema);
