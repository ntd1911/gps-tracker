require("dotenv").config();
const express = require("express");
const cors = require("cors");
require("./config/db");

const authRoutes = require("./routes/authRoutes");
const geofenceRoutes = require("./routes/geofenceRoutes");
const alertRoutes = require("./routes/alertRoutes");
const parkingRoutes = require("./routes/parkingRoutes");
const deviceRoutes = require("./routes/deviceRoutes");
const phoneRoutes = require("./routes/phoneRoutes");
const aiRoutes = require("./routes/aiRoutes");
const simulationRoutes = require("./routes/simulationRoutes");

const liveMonitor = require("./live/monitor");
const app = express();

app.use(cors({
  origin: "*",
  methods: ["GET", "POST", "PUT", "DELETE", "OPTIONS"]
}));

app.use(express.json());

// ROUTES
app.use("/api/live", liveMonitor.router);
app.use("/api/auth", authRoutes);
app.use("/api/geofence", geofenceRoutes);
app.use("/api/alert", alertRoutes);
app.use("/api/parking", parkingRoutes);
app.use("/api/device", deviceRoutes);
app.use("/api/phone", phoneRoutes);
app.use("/api/ai", aiRoutes);
app.use("/api/simulation", simulationRoutes);

app.get("/", (req, res) => {
  res.send("GPS Backend Running");
});

const PORT = process.env.PORT || 3000;
app.listen(PORT, () => {
  liveMonitor.loop();
  console.log(`Server running on port ${PORT}`);
});
