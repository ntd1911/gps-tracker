package com.example.gpstracker.data.model

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Phân loại trạng thái của từng điểm GPS sau pipeline làm sạch
 */
enum class GpsPointStatus(val description: String) {
    MOVING("Đang di chuyển hợp lệ"),
    STOPPED("Đứng yên / Dừng đỗ (Đã triệt tiêu GPS drift)"),
    GPS_NOISE("Nhiễu GPS / Tốc độ suy diễn vượt ngưỡng vô lý"),
    INVALID("Tọa độ không hợp lệ / Thiếu dữ liệu"),
    GPS_GAP("Bản ghi sau khoảng thời gian gián đoạn tín hiệu")
}

/**
 * Cấu hình các tham số ngưỡng của Pipeline làm sạch dữ liệu GPS
 * Cho phép tùy biến linh hoạt và tinh chỉnh theo thực nghiệm.
 */
data class GpsCleaningConfig(
    // Phạm vi tọa độ hợp lệ trên Trái Đất
    val minLat: Double = -90.0,
    val maxLat: Double = 90.0,
    val minLon: Double = -180.0,
    val maxLon: Double = 180.0,

    // Cửa sổ thời gian nhận diện dừng đỗ (3 - 5 phút = 180_000 - 300_000 ms)
    val stopWindowMillis: Long = 3 * 60 * 1000L,

    // Bán kính cụm dao động GPS drift khi xe đứng yên (20 - 30 mét)
    val stopRadiusMeters: Double = 25.0,

    // Ngưỡng tốc độ chip GPS tối thiểu để xem xét di chuyển (km/h)
    val minMovingSpeedKmh: Double = 2.5,

    // Vận tốc suy diễn tối đa hợp lý giữa 2 điểm liên tiếp (km/h)
    val maxReasonableSpeedKmh: Double = 130.0,

    // Gia tốc suy diễn tối đa hợp lý giữa 2 điểm liên tiếp (m/s^2)
    val maxReasonableAccelMs2: Double = 5.5,

    // Ngưỡng thời gian gián đoạn GPS để tách chuyến (10 phút = 600_000 ms)
    val maxGapMillis: Long = 10 * 60 * 1000L,

    // Ngưỡng thời gian coi là bản ghi trùng lặp (1000 ms = 1 giây)
    val duplicateToleranceMillis: Long = 1000L,

    // Khoảng cách tối thiểu giữa 2 điểm MOVING để cộng dồn quãng đường (mét)
    val minMovingStepMeters: Double = 4.0
)

/**
 * Điểm GPS đã qua xử lý làm sạch, giữ lại điểm raw gốc để đối chiếu
 */
data class CleanedGpsPoint(
    val raw: GpsPoint,
    val status: GpsPointStatus,
    val impliedSpeedKmh: Double = 0.0,
    val distanceToPrevMeters: Double = 0.0,
    val timeDeltaSec: Double = 0.0,
    val reason: String? = null
)

/**
 * Các chỉ số hành trình sạch được tính toán từ các điểm đã làm sạch
 */
data class CleanedTripMetrics(
    val rawPointCount: Int,
    val cleanedPointCount: Int,
    val movingPointCount: Int,
    val stoppedPointCount: Int,
    val noisePointCount: Int,
    val gapCount: Int,
    val distanceKm: Double,
    val durationMinutes: Long,
    val stopDurationMinutes: Long,
    val avgSpeedKmH: Double,
    val maxSpeedKmH: Double,
    val stopCount: Int,
    val stopRatio: Double,
    // Danh sách tọa độ sạch để vẽ polyline bản đồ (không chứa GPS_NOISE / INVALID)
    val displayPoints: List<GpsPoint>
)

/**
 * Pipeline làm sạch dữ liệu GPS chuyên biệt
 */
object GpsCleaningPipeline {

    /**
     * Tính khoảng cách Haversine giữa 2 tọa độ GPS (trả về mét)
     */
    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadius = 6371000.0 // meters
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(maxOf(0.0, 1.0 - a)))
        return earthRadius * c
    }

    /**
     * Bước 1 & Bước 2: Kiểm tra dữ liệu thô, loại trùng, lọc phạm vi, sắp xếp thời gian
     */
    fun validateAndDeduplicate(
        rawPoints: List<GpsPoint>,
        config: GpsCleaningConfig = GpsCleaningConfig()
    ): List<CleanedGpsPoint> {
        if (rawPoints.isEmpty()) return emptyList()

        // Sắp xếp tăng dần theo thời gian
        val sorted = rawPoints.sortedBy { it.timestampMillis }
        val result = mutableListOf<CleanedGpsPoint>()
        var lastValidPoint: GpsPoint? = null

        for (pt in sorted) {
            // Kiểm tra tọa độ không hợp lệ hoặc tọa độ (0,0)
            if (pt.latitude.isNaN() || pt.longitude.isNaN() ||
                (pt.latitude == 0.0 && pt.longitude == 0.0) ||
                pt.latitude < config.minLat || pt.latitude > config.maxLat ||
                pt.longitude < config.minLon || pt.longitude > config.maxLon
            ) {
                result.add(
                    CleanedGpsPoint(
                        raw = pt,
                        status = GpsPointStatus.INVALID,
                        reason = "Tọa độ nằm ngoài phạm vi hoặc bằng (0,0)"
                    )
                )
                continue
            }

            // Kiểm tra bản ghi trùng lặp
            if (lastValidPoint != null) {
                val dt = pt.timestampMillis - lastValidPoint.timestampMillis
                val dist = haversineMeters(lastValidPoint.latitude, lastValidPoint.longitude, pt.latitude, pt.longitude)

                if (dt <= config.duplicateToleranceMillis && dist < 1.0) {
                    result.add(
                        CleanedGpsPoint(
                            raw = pt,
                            status = GpsPointStatus.INVALID,
                            reason = "Bản ghi trùng lặp mốc thời gian/tọa độ"
                        )
                    )
                    continue
                }
            }

            // Điểm ban đầu hợp lệ cú pháp
            result.add(
                CleanedGpsPoint(
                    raw = pt,
                    status = GpsPointStatus.MOVING // Tạm thời, sẽ phân loại chi tiết ở bước tiếp theo
                )
            )
            lastValidPoint = pt
        }

        return result
    }

    /**
     * Bước 3, 4, 5: Phát hiện gián đoạn (GPS_GAP), điểm nhảy bất thường (GPS_NOISE) và GPS Drift khi dừng đỗ (STOPPED)
     */
    fun processFullPipeline(
        rawPoints: List<GpsPoint>,
        config: GpsCleaningConfig = GpsCleaningConfig()
    ): List<CleanedGpsPoint> {
        val validated = validateAndDeduplicate(rawPoints, config)
        if (validated.size < 2) return validated

        val candidatePoints = validated.filter { it.status != GpsPointStatus.INVALID }
        if (candidatePoints.isEmpty()) return validated

        // 1. Nhận diện điểm nhảy đột biến (GPS Jump) và gián đoạn (GPS_GAP)
        var lastAnchorValidPoint: GpsPoint = candidatePoints.first().raw
        val jumpChecked = mutableListOf<CleanedGpsPoint>()
        jumpChecked.add(candidatePoints.first())

        for (i in 1 until candidatePoints.size) {
            val currPt = candidatePoints[i].raw
            val dtMillis = currPt.timestampMillis - lastAnchorValidPoint.timestampMillis
            val dtSec = maxOf(0.1, dtMillis / 1000.0)

            // Kiểm tra gián đoạn GPS
            if (dtMillis > config.maxGapMillis) {
                jumpChecked.add(
                    CleanedGpsPoint(
                        raw = currPt,
                        status = GpsPointStatus.GPS_GAP,
                        timeDeltaSec = dtSec,
                        reason = "Gián đoạn tín hiệu GPS (${dtMillis / 60000} phút > ${config.maxGapMillis / 60000} phút)"
                    )
                )
                lastAnchorValidPoint = currPt
                continue
            }

            val dist = haversineMeters(lastAnchorValidPoint.latitude, lastAnchorValidPoint.longitude, currPt.latitude, currPt.longitude)
            val impliedSpeedKmh = (dist / dtSec) * 3.6

            // Nếu vận tốc suy diễn vượt ngưỡng hợp lý (ví dụ > 130 km/h) -> Đánh dấu GPS_NOISE
            if (impliedSpeedKmh > config.maxReasonableSpeedKmh && dtSec < 120.0) {
                jumpChecked.add(
                    CleanedGpsPoint(
                        raw = currPt,
                        status = GpsPointStatus.GPS_NOISE,
                        impliedSpeedKmh = impliedSpeedKmh,
                        distanceToPrevMeters = dist,
                        timeDeltaSec = dtSec,
                        reason = "Vận tốc suy diễn bất thường (${impliedSpeedKmh.toInt()} km/h > ${config.maxReasonableSpeedKmh} km/h)"
                    )
                )
                // Quan trọng: KHÔNG cập nhật lastAnchorValidPoint thành điểm nhảy nhiễu
                continue
            }

            jumpChecked.add(
                CleanedGpsPoint(
                    raw = currPt,
                    status = GpsPointStatus.MOVING,
                    impliedSpeedKmh = impliedSpeedKmh,
                    distanceToPrevMeters = dist,
                    timeDeltaSec = dtSec
                )
            )
            lastAnchorValidPoint = currPt
        }

        // 2. Nhận diện GPS Drift khi xe đứng yên (STOPPED Detection)
        // Sử dụng thuật toán cửa sổ không - thời gian (Spatiotemporal Window)
        val finalClassified = mutableListOf<CleanedGpsPoint>()
        var windowStartIdx = 0

        while (windowStartIdx < jumpChecked.size) {
            val startCleaned = jumpChecked[windowStartIdx]
            if (startCleaned.status == GpsPointStatus.GPS_NOISE || startCleaned.status == GpsPointStatus.GPS_GAP) {
                finalClassified.add(startCleaned)
                windowStartIdx++
                continue
            }

            val anchor = startCleaned.raw
            var windowEndIdx = windowStartIdx
            var maxDistFromAnchor = 0.0

            // Mở rộng cửa sổ chừng nào các điểm tiếp theo vẫn nằm trong bán kính stopRadiusMeters
            while (windowEndIdx + 1 < jumpChecked.size) {
                val nextCandidate = jumpChecked[windowEndIdx + 1]
                if (nextCandidate.status == GpsPointStatus.GPS_NOISE || nextCandidate.status == GpsPointStatus.GPS_GAP) {
                    break
                }

                val dist = haversineMeters(anchor.latitude, anchor.longitude, nextCandidate.raw.latitude, nextCandidate.raw.longitude)
                if (dist <= config.stopRadiusMeters) {
                    windowEndIdx++
                    maxDistFromAnchor = maxOf(maxDistFromAnchor, dist)
                } else {
                    break
                }
            }

            val windowDurationMillis = jumpChecked[windowEndIdx].raw.timestampMillis - jumpChecked[windowStartIdx].raw.timestampMillis

            // Nếu cụm điểm kéo dài >= stopWindowMillis (ví dụ 3-5 phút) hoặc tốc độ chip báo đứng yên
            val isStationaryCluster = windowDurationMillis >= config.stopWindowMillis ||
                    (windowEndIdx > windowStartIdx && jumpChecked.slice(windowStartIdx..windowEndIdx).all { it.raw.speed < config.minMovingSpeedKmh })

            if (isStationaryCluster && windowEndIdx > windowStartIdx) {
                // Toàn bộ các điểm trong cụm này được phân loại là STOPPED
                for (k in windowStartIdx..windowEndIdx) {
                    val p = jumpChecked[k]
                    finalClassified.add(
                        p.copy(
                            status = GpsPointStatus.STOPPED,
                            reason = "Phương tiện đứng yên (Dao động tối đa ${maxDistFromAnchor.toInt()}m <= ${config.stopRadiusMeters}m trong ${windowDurationMillis / 1000}s)"
                        )
                    )
                }
                windowStartIdx = windowEndIdx + 1
            } else {
                // Điểm đơn lẻ hoặc chuyển động thực tế
                val pt = jumpChecked[windowStartIdx]
                val status = if (pt.raw.speed >= config.minMovingSpeedKmh || pt.distanceToPrevMeters >= config.minMovingStepMeters) {
                    GpsPointStatus.MOVING
                } else {
                    GpsPointStatus.STOPPED
                }
                finalClassified.add(pt.copy(status = status))
                windowStartIdx++
            }
        }

        // Hợp nhất lại các điểm INVALID ban đầu để giữ trọn vẹn toàn bộ bản ghi gốc
        val fullCombined = mutableListOf<CleanedGpsPoint>()
        var classifiedPtr = 0
        for (v in validated) {
            if (v.status == GpsPointStatus.INVALID) {
                fullCombined.add(v)
            } else if (classifiedPtr < finalClassified.size) {
                fullCombined.add(finalClassified[classifiedPtr])
                classifiedPtr++
            }
        }

        return fullCombined
    }

    /**
     * Bước 6: Tính toán các chỉ số hành trình sạch từ chuỗi điểm đã phân loại
     */
    fun calculateCleanedTripMetrics(
        cleanedPoints: List<CleanedGpsPoint>,
        config: GpsCleaningConfig = GpsCleaningConfig()
    ): CleanedTripMetrics {
        val validPoints = cleanedPoints.filter { it.status != GpsPointStatus.INVALID }
        if (validPoints.size < 2) {
            return CleanedTripMetrics(
                rawPointCount = cleanedPoints.size,
                cleanedPointCount = validPoints.size,
                movingPointCount = 0,
                stoppedPointCount = 0,
                noisePointCount = 0,
                gapCount = 0,
                distanceKm = 0.0,
                durationMinutes = 0L,
                stopDurationMinutes = 0L,
                avgSpeedKmH = 0.0,
                maxSpeedKmH = 0.0,
                stopCount = 0,
                stopRatio = 0.0,
                displayPoints = validPoints.map { it.raw }
            )
        }

        val startMillis = validPoints.first().raw.timestampMillis
        val endMillis = validPoints.last().raw.timestampMillis
        val durationMinutes = maxOf(1L, (endMillis - startMillis) / (60 * 1000L))

        var totalMeters = 0.0
        var movingCount = 0
        var stoppedCount = 0
        var noiseCount = 0
        var gapCount = 0
        var stopEpisodes = 0
        var inStopEpisode = false
        var stopDurationMillis = 0L

        var lastMovingPoint: GpsPoint? = null
        var lastPointTime = validPoints.first().raw.timestampMillis
        val displayPolyline = mutableListOf<GpsPoint>()

        for (cp in validPoints) {
            val dt = cp.raw.timestampMillis - lastPointTime
            lastPointTime = cp.raw.timestampMillis

            when (cp.status) {
                GpsPointStatus.MOVING -> {
                    movingCount++
                    inStopEpisode = false

                    if (lastMovingPoint != null) {
                        val d = haversineMeters(lastMovingPoint.latitude, lastMovingPoint.longitude, cp.raw.latitude, cp.raw.longitude)
                        if (d >= config.minMovingStepMeters) {
                            totalMeters += d
                        }
                    }
                    lastMovingPoint = cp.raw
                    displayPolyline.add(cp.raw)
                }

                GpsPointStatus.STOPPED -> {
                    stoppedCount++
                    stopDurationMillis += maxOf(0L, dt)

                    if (!inStopEpisode) {
                        stopEpisodes++
                        inStopEpisode = true
                    }
                    // Điểm dừng hợp lệ vẫn được thêm vào polyline để hiển thị vị trí đỗ, nhưng không cộng dồn khoảng cách trôi
                    displayPolyline.add(cp.raw)
                }

                GpsPointStatus.GPS_NOISE -> {
                    noiseCount++
                    // KHÔNG thêm GPS_NOISE vào displayPolyline để tránh vẽ đường nhảy giật
                }

                GpsPointStatus.GPS_GAP -> {
                    gapCount++
                    inStopEpisode = false
                    lastMovingPoint = null // Ngắt kết nối quãng đường qua khoảng gián đoạn
                }

                GpsPointStatus.INVALID -> {}
            }
        }

        val distanceKm = Math.round((totalMeters / 1000.0) * 100.0) / 100.0
        val movingPoints = validPoints.filter { it.status == GpsPointStatus.MOVING }
        val maxSpeed = movingPoints.maxOfOrNull { it.raw.speed } ?: 0.0

        val stopDurationMinutes = stopDurationMillis / (60 * 1000L)
        val movingDurationHours = maxOf(0.01, (durationMinutes - stopDurationMinutes) / 60.0)

        val avgSpeed = if (distanceKm > 0.0) {
            Math.round((distanceKm / movingDurationHours) * 10.0) / 10.0
        } else {
            0.0
        }

        val stopRatio = if (validPoints.isNotEmpty()) {
            Math.round((stoppedCount.toDouble() / validPoints.size) * 100.0) / 100.0
        } else 0.0

        return CleanedTripMetrics(
            rawPointCount = cleanedPoints.size,
            cleanedPointCount = validPoints.size,
            movingPointCount = movingCount,
            stoppedPointCount = stoppedCount,
            noisePointCount = noiseCount,
            gapCount = gapCount,
            distanceKm = distanceKm,
            durationMinutes = durationMinutes,
            stopDurationMinutes = stopDurationMinutes,
            avgSpeedKmH = minOf(avgSpeed, maxSpeed),
            maxSpeedKmH = Math.round(maxSpeed * 10.0) / 10.0,
            stopCount = stopEpisodes,
            stopRatio = stopRatio,
            displayPoints = displayPolyline
        )
    }
}
