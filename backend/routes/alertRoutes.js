const express = require("express");
const router = express.Router();
const Alert = require("../models/Alert");
const authMiddleware = require("../middleware/authMiddleware");

// GET ALERTS FOR A DEVICE
router.get("/:deviceId", authMiddleware, async (req, res) => {
  try {
    const alerts = await Alert.find({
      deviceId: req.params.deviceId,
      hidden: { $ne: true },
      userId: req.user.userId
    })
      .sort({ createdAt: -1 })
      .limit(100);

    res.json(alerts);
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// CREATE ALERT
router.post("/", authMiddleware, async (req, res) => {
  try {
    const { deviceId, type, severity, title, description, lat, lng, speed, createdAt } = req.body;

    if (type === "LIVE_TRIP") return res.sendStatus(400);
    if (!deviceId || !type || !title || !description) {
      return res.status(400).json({ success: false, message: "Thiếu các trường bắt buộc" });
    }

    // Chống trùng lặp (Deduplication trong vòng 60 giây đối với cùng loại cảnh báo và thiết bị)
    const oneMinuteAgo = new Date(Date.now() - 60 * 1000);
    const recentDuplicate = await Alert.findOne({
      deviceId,
      userId: req.user.userId,
      type,
      createdAt: { $gte: oneMinuteAgo }
    });

    if (recentDuplicate) {
      return res.json({
        success: true,
        message: "Cảnh báo tương tự vừa được tạo cách đây ít hơn 1 phút, đã bỏ qua để tránh trùng lặp.",
        data: recentDuplicate,
        duplicate: true
      });
    }

    const alert = new Alert({
      userId: req.user.userId,
      deviceId,
      type,
      severity: severity || "MEDIUM",
      title,
      description,
      lat: lat ? Number(lat) : undefined,
      lng: lng ? Number(lng) : undefined,
      speed: speed ? Number(speed) : 0,
      createdAt: createdAt ? new Date(createdAt) : new Date()
    });

    await alert.save();
    res.json({ success: true, message: "Đã lưu cảnh báo thành công", data: alert });
  } catch (err) {
    res.status(500).json({ success: false, error: err.message });
  }
});

// MARK ALERT AS READ
router.put("/read/:id", authMiddleware, async (req, res) => {
  try {
    const updated = await Alert.findOneAndUpdate(
      { _id: req.params.id, userId: req.user.userId },
      { isRead: true },
      { new: true }
    );

    if (!updated) {
      return res.status(404).json({ success: false, message: "Không tìm thấy cảnh báo" });
    }

    res.json({ success: true, data: updated });
  } catch (err) {
    res.status(500).json({ success: false, error: err.message });
  }
});

// CLEAR ALL ALERTS FOR A DEVICE
router.delete("/clear/:deviceId", authMiddleware, async (req, res) => {
  try {
    const scope = {deviceId: req.params.deviceId, userId: req.user.userId};
    const hidden = await Alert.updateMany({...scope, type: "LIVE_TRIP", hidden: {$ne: true}},
      {$set: {hidden: true, isRead: true}});
    const result = await Alert.deleteMany({...scope, type: {$ne: "LIVE_TRIP"}});
    res.json({ success: true, message: `Đã xóa ${result.deletedCount + hidden.modifiedCount} cảnh báo` });
  } catch (err) {
    res.status(500).json({ success: false, error: err.message });
  }
});

// DELETE SINGLE ALERT
router.delete("/:id", authMiddleware, async (req, res) => {
  try {
    const hidden = await Alert.findOneAndUpdate(
      {_id: req.params.id, userId: req.user.userId, type: "LIVE_TRIP"},
      {$set: {hidden: true, isRead: true}}
    );
    if (hidden) return res.json({success: true});
    const deleted = await Alert.findOneAndDelete({
      _id: req.params.id,
      userId: req.user.userId
    });

    if (!deleted) {
      return res.status(404).json({ success: false, message: "Không tìm thấy cảnh báo cần xóa" });
    }

    res.json({ success: true, message: "Đã xóa cảnh báo" });
  } catch (err) {
    res.status(500).json({ success: false, error: err.message });
  }
});

module.exports = router;
