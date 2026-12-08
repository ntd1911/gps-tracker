const mongoose = require("mongoose");

const GpsPointSchema = new mongoose.Schema({
  field1: { type: String, default: "" },
  field2: { type: String, default: "" },
  field3: { type: String, default: "0" },
  field4: { type: String, default: "0" },
  created_at: { type: String, default: "" },
  latitude: { type: Number, required: true },
  longitude: { type: Number, required: true },
  speed: { type: Number, default: 0 },
  satellites: { type: Number, default: 0 },
  timestamp: { type: Number, required: true },
  timestampMillis: { type: Number, required: true },
  formattedTime: { type: String, default: "" },
  is_simulated: { type: Boolean, default: true },
  trip_id: { type: String, default: "" },
  trip_type: { type: String, default: "" },
  activity_type: { type: String, default: "WALKING" }
}, { _id: false });

const SimulatedTripSchema = new mongoose.Schema({
  tripId: {
    type: String,
    required: true,
    unique: true,
    index: true
  },
  tripType: {
    type: String,
    enum: ["HOME_TO_SCHOOL", "SCHOOL_TO_HOME"],
    required: true
  },
  tripName: {
    type: String,
    required: true
  },
  activityType: {
    type: String,
    default: "WALKING"
  },
  activityLabel: {
    type: String,
    default: "Đi bộ"
  },
  isSimulated: {
    type: Boolean,
    default: true
  },
  startTimeMillis: {
    type: Number,
    required: true
  },
  endTimeMillis: {
    type: Number,
    required: true
  },
  startTimeFormatted: {
    type: String,
    required: true
  },
  endTimeFormatted: {
    type: String,
    required: true
  },
  dateFormatted: {
    type: String,
    required: true,
    index: true
  },
  durationMinutes: {
    type: Number,
    default: 0
  },
  distanceKm: {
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
  stopCount: {
    type: Number,
    default: 0
  },
  pointCount: {
    type: Number,
    default: 0
  },
  points: [GpsPointSchema]
}, { timestamps: true });

module.exports = mongoose.model("SimulatedTrip", SimulatedTripSchema);
