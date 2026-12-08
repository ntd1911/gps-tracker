const express = require("express");
const router = express.Router();
const Geofence = require("../models/Geofence");
const authMiddleware = require("../middleware/authMiddleware");

// GET ALL GEOFENCES FOR A DEVICE
router.get("/:deviceId", authMiddleware, async (req, res) => {
  try {
    const list = await Geofence.find({
      deviceId: req.params.deviceId,
      userId: req.user.userId
    }).sort({ createdAt: -1 });

    res.json(list);
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// CREATE OR SAVE GEOFENCE
router.post("/save", authMiddleware, async (req, res) => {
  try {
    const { id, deviceId, name, lat, lng, radius, enabled } = req.body;

    if (!deviceId || lat === undefined || lng === undefined) {
      return res.status(400).json({ success: false, message: "Thiếu dữ liệu deviceId, lat hoặc lng" });
    }

    if (id) {
      // Cập nhật geofence đã có
      const updated = await Geofence.findOneAndUpdate(
        { _id: id, userId: req.user.userId },
        {
          name: name || "Vùng an toàn",
          lat: Number(lat),
          lng: Number(lng),
          radius: Number(radius) || 200,
          enabled: enabled !== undefined ? enabled : true
        },
        { new: true }
      );
      if (!updated) {
        return res.status(404).json({ success: false, message: "Không tìm thấy vùng an toàn để cập nhật" });
      }
      return res.json({ success: true, message: "Đã cập nhật vùng an toàn", data: updated });
    }

    // Tạo mới
    const geofence = new Geofence({
      userId: req.user.userId,
      deviceId: deviceId,
      name: name || "Vùng an toàn",
      lat: Number(lat),
      lng: Number(lng),
      radius: Number(radius) || 200,
      enabled: enabled !== undefined ? enabled : true
    });

    await geofence.save();
    res.json({ success: true, message: "Đã lưu vùng an toàn mới", data: geofence });
  } catch (err) {
    res.status(500).json({ success: false, error: err.message });
  }
});

// TOGGLE OR UPDATE GEOFENCE
router.put("/:id", authMiddleware, async (req, res) => {
  try {
    const { name, lat, lng, radius, enabled } = req.body;
    const updateFields = {};
    if (name !== undefined) updateFields.name = name;
    if (lat !== undefined) updateFields.lat = Number(lat);
    if (lng !== undefined) updateFields.lng = Number(lng);
    if (radius !== undefined) updateFields.radius = Number(radius);
    if (enabled !== undefined) updateFields.enabled = enabled;

    const updated = await Geofence.findOneAndUpdate(
      { _id: req.params.id, userId: req.user.userId },
      updateFields,
      { new: true }
    );

    if (!updated) {
      return res.status(404).json({ success: false, message: "Không tìm thấy vùng an toàn" });
    }

    res.json({ success: true, message: "Cập nhật thành công", data: updated });
  } catch (err) {
    res.status(500).json({ success: false, error: err.message });
  }
});

// DELETE GEOFENCE
router.delete("/:id", authMiddleware, async (req, res) => {
  try {
    const deleted = await Geofence.findOneAndDelete({
      _id: req.params.id,
      userId: req.user.userId
    });

    if (!deleted) {
      return res.status(404).json({ success: false, message: "Không tìm thấy vùng an toàn cần xóa" });
    }

    res.json({ success: true, message: "Đã xóa vùng an toàn thành công" });
  } catch (err) {
    res.status(500).json({ success: false, error: err.message });
  }
});

module.exports = router;
