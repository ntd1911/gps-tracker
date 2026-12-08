package com.example.gpstracker.rule

import android.util.Log
import com.example.gpstracker.data.model.AlertConfig
import com.example.gpstracker.data.model.AlertItem
import com.example.gpstracker.data.model.GeofenceItem
import com.example.gpstracker.data.model.GpsData
import com.example.gpstracker.data.model.TripConfig
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Động cơ phân tích và đánh giá cảnh báo theo luật (Rule-based Alert Engine)
 * Đảm bảo các nguyên tắc:
 * - So sánh GPS thật với vùng an toàn (tâm & bán kính)
 * - Phát hiện ra/vào và chống cảnh báo lặp khi trạng thái không đổi
 * - Phát hiện quá tốc độ theo ngưỡng người dùng
 * - Phát hiện mất tín hiệu khi dữ liệu cũ quá thời gian cho phép
 * - Phát hiện bước nhảy tọa độ bất hợp lý (GPS drift/jump)
 */
class RuleAlertEngine {

    companion object {
        private const val TAG = "RuleAlertEngine"
        private const val OVERSPEED_COOLDOWN_MS = 60_000L // Giãn cách 60 giây giữa các lần cảnh báo quá tốc
        private const val GPS_JUMP_COOLDOWN_MS = 120_000L

        private fun logD(tag: String, msg: String) {
            try {
                android.util.Log.d(tag, msg)
            } catch (_: Throwable) {
                // JVM unit test fallback
            }
        }

        private fun logW(tag: String, msg: String) {
            try {
                android.util.Log.w(tag, msg)
            } catch (_: Throwable) {
                // JVM unit test fallback
            }
        }
    }

    // Lưu trạng thái trước đó của từng vùng an toàn (true: trong vùng, false: ngoài vùng)
    private val geofenceStates = mutableMapOf<String, Boolean>()

    private var lastOverspeedAlertTime = 0L
    private var lastGpsJumpAlertTime = 0L
    private var isSignalLostAlertActive = false

    // Lưu điểm GPS hợp lệ cuối cùng để phát hiện bước nhảy tọa độ bất hợp lý
    private var lastValidLat: Double? = null
    private var lastValidLng: Double? = null
    private var lastValidTimestampMillis: Long = 0L

    private val timeFormat = SimpleDateFormat("HH:mm:ss dd/MM/yyyy", Locale.getDefault()).apply {
        timeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
    }

    /**
     * Đánh giá dữ liệu GPS mới nhất với danh sách Geofence và cấu hình ngưỡng
     * @return Danh sách các cảnh báo mới phát sinh (nếu có)
     */
    fun evaluate(
        deviceId: String,
        gpsData: GpsData,
        geofences: List<GeofenceItem>,
        config: AlertConfig = AlertConfig()
    ): List<AlertItem> {
        val newAlerts = mutableListOf<AlertItem>()

        // 1. Phân tích tọa độ và tốc độ từ dữ liệu GPS
        val lat = gpsData.latitude.toDoubleOrNull()
        val lng = gpsData.longitude.toDoubleOrNull()
        val speed = gpsData.speed.toDoubleOrNull() ?: 0.0
        val satellites = gpsData.satellites.toIntOrNull() ?: 0

        val gpsTimeMillis = parseGpsTimestamp(gpsData.timestamp)
        val currentTime = System.currentTimeMillis()

        // 2. LUẬT 1: KIỂM TRA MẤT TÍN HIỆU GPS (Dữ liệu cũ quá ngưỡng cấu hình)
        if (gpsTimeMillis > 0) {
            val dataAgeMillis = currentTime - gpsTimeMillis
            val maxAllowedAgeMillis = config.maxSignalAgeMinutes * 60 * 1000L

            if (dataAgeMillis > maxAllowedAgeMillis) {
                if (!isSignalLostAlertActive) {
                    val ageMinutes = dataAgeMillis / (60 * 1000L)
                    val alert = AlertItem(
                        deviceId = deviceId,
                        type = "SIGNAL_LOST",
                        severity = "MEDIUM",
                        title = "Mất tín hiệu GPS",
                        description = "Thiết bị không gửi bản ghi mới trong ${ageMinutes} phút (Lần cuối nhận: ${gpsData.timestamp}).",
                        lat = lat,
                        lng = lng,
                        speed = speed
                    )
                    newAlerts.add(alert)
                    isSignalLostAlertActive = true
                    logD(TAG, "Phát hiện mất tín hiệu GPS: tuổi dữ liệu $ageMinutes phút")
                }
            } else {
                // Tín hiệu đã hồi phục hoặc dữ liệu còn mới
                if (isSignalLostAlertActive) {
                    logD(TAG, "Tín hiệu GPS đã được hồi phục.")
                    isSignalLostAlertActive = false
                }
            }
        }

        // Nếu tọa độ không hợp lệ (lỗi cú pháp hoặc 0.0), không xét tiếp Geofence & bước nhảy
        if (lat == null || lng == null || (lat == 0.0 && lng == 0.0) || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
            logW(TAG, "Tọa độ GPS không hợp lệ, bỏ qua xét Geofence: lat=$lat, lng=$lng")
            return newAlerts
        }

        // 3. LUẬT 2: KIỂM TRA BƯỚC NHẢY TỌA ĐỘ BẤT HỢP LÝ (GPS Jump / Sai số trôi định vị)
        if (lastValidLat != null && lastValidLng != null && lastValidTimestampMillis > 0) {
            val deltaSeconds = (gpsTimeMillis - lastValidTimestampMillis) / 1000.0
            if (deltaSeconds in 1.0..600.0) { // Trong vòng 10 phút
                val distanceMeters = TripConfig.calculateDistanceMeters(
                    lastValidLat!!, lastValidLng!!, lat, lng
                )
                val impliedSpeedKmH = (distanceMeters / deltaSeconds) * 3.6

                // Nếu vận tốc ngầm định vượt quá ngưỡng phi lý (vd: > 250 km/h)
                if (impliedSpeedKmH > config.maxImpliedSpeedKmH) {
                    val now = System.currentTimeMillis()
                    if (now - lastGpsJumpAlertTime > GPS_JUMP_COOLDOWN_MS) {
                        lastGpsJumpAlertTime = now
                        val alert = AlertItem(
                            deviceId = deviceId,
                            type = "GPS_JUMP",
                            severity = "LOW",
                            title = "Bước nhảy tọa độ bất thường",
                            description = "Tọa độ thay đổi ${distanceMeters.toInt()}m trong ${deltaSeconds.toInt()}s (tương đương ${impliedSpeedKmH.toInt()} km/h). Có thể do trôi sai số vệ tinh GNSS ($satellites vệ tinh).",
                            lat = lat,
                            lng = lng,
                            speed = speed
                        )
                        newAlerts.add(alert)
                        logD(TAG, "Phát hiện bước nhảy GPS bất hợp lý: $impliedSpeedKmH km/h")
                    }
                    // Bỏ qua không cập nhật lastValidLat/Lng với điểm nhảy ảo này
                    return newAlerts
                }
            }
        }

        // Cập nhật điểm hợp lệ
        lastValidLat = lat
        lastValidLng = lng
        lastValidTimestampMillis = if (gpsTimeMillis > 0) gpsTimeMillis else currentTime

        // 4. LUẬT 3: KIỂM TRA VÙNG AN TOÀN (GEOFENCE)
        val activeFences = geofences.filter { it.enabled }
        for (fence in activeFences) {
            val fenceId = fence.id ?: continue
            val distance = TripConfig.calculateDistanceMeters(lat, lng, fence.lat, fence.lng)
            val isInside = distance <= fence.radius

            val prevState = geofenceStates[fenceId]
            if (prevState != null) {
                if (prevState && !isInside) {
                    // Trạng thái: Từ TRONG ra NGOÀI -> GEOFENCE_EXIT
                    val alert = AlertItem(
                        deviceId = deviceId,
                        type = "GEOFENCE_EXIT",
                        severity = "HIGH",
                        title = "Rời khỏi vùng an toàn: ${fence.name}",
                        description = "Phương tiện đã di chuyển ra ngoài khu vực '${fence.name}' (Cách tâm ${distance.toInt()}m, bán kính ${fence.radius.toInt()}m).",
                        lat = lat,
                        lng = lng,
                        speed = speed
                    )
                    newAlerts.add(alert)
                    logD(TAG, "GEOFENCE_EXIT: ${fence.name}, d=${distance.toInt()}m")
                } else if (!prevState && isInside) {
                    // Trạng thái: Từ NGOÀI vào TRONG -> GEOFENCE_ENTER
                    val alert = AlertItem(
                        deviceId = deviceId,
                        type = "GEOFENCE_ENTER",
                        severity = "MEDIUM",
                        title = "Đi vào vùng an toàn: ${fence.name}",
                        description = "Phương tiện đã đi vào trong khu vực '${fence.name}' (Cách tâm ${distance.toInt()}m).",
                        lat = lat,
                        lng = lng,
                        speed = speed
                    )
                    newAlerts.add(alert)
                    logD(TAG, "GEOFENCE_ENTER: ${fence.name}, d=${distance.toInt()}m")
                }
                // Nếu prevState == isInside -> Trạng thái không đổi, KHÔNG sinh cảnh báo lặp
            }

            // Cập nhật trạng thái vùng hiện tại
            geofenceStates[fenceId] = isInside
        }

        // 5. LUẬT 4: KIỂM TRA QUÁ TỐC ĐỘ (OVERSPEED)
        if (speed > config.overspeedThresholdKmH) {
            val now = System.currentTimeMillis()
            if (now - lastOverspeedAlertTime > OVERSPEED_COOLDOWN_MS) {
                lastOverspeedAlertTime = now
                val alert = AlertItem(
                    deviceId = deviceId,
                    type = "OVERSPEED",
                    severity = "HIGH",
                    title = "Cảnh báo vượt quá tốc độ",
                    description = "Vận tốc hiện tại đạt ${speed} km/h, vượt quá ngưỡng an toàn cho phép (${config.overspeedThresholdKmH.toInt()} km/h).",
                    lat = lat,
                    lng = lng,
                    speed = speed
                )
                newAlerts.add(alert)
                logD(TAG, "OVERSPEED: $speed km/h > threshold ${config.overspeedThresholdKmH}")
            }
        }

        return newAlerts
    }

    /**
     * Khởi tạo trạng thái ban đầu của các Geofence (để tránh báo lặp khi mới mở app)
     */
    fun syncInitialGeofenceStates(lat: Double, lng: Double, geofences: List<GeofenceItem>) {
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return
        for (fence in geofences) {
            val fenceId = fence.id ?: continue
            val distance = TripConfig.calculateDistanceMeters(lat, lng, fence.lat, fence.lng)
            geofenceStates[fenceId] = distance <= fence.radius
        }
    }

    private fun parseGpsTimestamp(ts: String): Long {
        if (ts.isBlank() || ts == "--") return 0L
        return try {
            val format = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).apply {
                timeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
            }
            format.parse(ts)?.time ?: 0L
        } catch (_: Exception) {
            0L
        }
    }
}
