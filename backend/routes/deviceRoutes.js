const express = require("express");
const router = express.Router();
const Device = require("../models/Device");
const authMiddleware = require("../middleware/authMiddleware");

// ADD DEVICE
router.post("/add", authMiddleware, async (req, res) => {
  try {
    const payload = req.body;
    payload.userId = payload.userId || req.user.userId;

    const device = new Device(payload);
    await device.save();
    res.json({ message: "Device added", data: device });
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// GET USER DEVICES (Auto-creates default device 3348114 if none exists)
router.get("/me", authMiddleware, async (req, res) => {
  try {
    let devices = await Device.find({ userId: req.user.userId });
    if (devices.length === 0) {
      const defaultDevice = new Device({
        userId: req.user.userId,
        deviceId: "3348114",
        deviceName: "ESP32-GPS-Node #01"
      });
      await defaultDevice.save();
      devices = [defaultDevice];
    }
    res.json(devices);
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

module.exports = router;
