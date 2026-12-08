package com.example.gpstracker.data.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Địa điểm đã biết (Nhà, Trường học, Siêu thị, Lớp học thêm, v.v.)
 */
data class KnownPlace(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double = 250.0
)

/**
 * Điểm dừng đỗ trong một chuyến đi
 */
data class TripStopPoint(
    val latitude: Double,
    val longitude: Double,
    val startMillis: Long,
    val endMillis: Long,
    val durationMinutes: Long,
    val formattedTime: String,
    val label: String = "Điểm dừng"
)

/**
 * Cấu hình tham số phân đoạn hành trình (Trip Segmentation)
 * Cho phép tùy biến linh hoạt theo tần suất gửi GPS thực tế của thiết bị (ESP32 gửi ~20s/lần)
 */
data class TripSegmentationConfig(
    // Khoảng trống thời gian mất tín hiệu GPS để tách sang chuyến mới (10 phút = 600.000 ms)
    val maxGapMillis: Long = 10 * 60 * 1000L,

    // Thời gian dừng liên tục tối thiểu để coi là đã kết thúc chuyến đi (5 phút = 300.000 ms)
    val minStopDurationForTripEndMillis: Long = 5 * 60 * 1000L,

    // Bán kính cụm dừng đỗ triệt tiêu GPS drift (25 mét)
    val stopRadiusMeters: Double = 25.0,

    // Ngưỡng vận tốc tối thiểu để nhận diện bắt đầu di chuyển (km/h)
    val minMovingSpeedKmh: Double = 2.0,

    // Số điểm tối thiểu để tạo thành một chuyến đi hợp lệ
    val minTripPoints: Int = 3,

    // Quãng đường di chuyển tối thiểu để tránh tạo chuyến đi giả khi đứng yên trong nhà (40 mét = 0.04 km)
    val minTripDistanceKm: Double = 0.04,

    // Thời lượng di chuyển tối thiểu (phút)
    val minTripDurationMinutes: Long = 1L
)

/**
 * Động cơ phân đoạn hành trình tự động từ dữ liệu GPS thực tế
 * Hỗ trợ phát hiện MỌI chuyến đi:
 * - Nhà → Trường
 * - Trường → Nhà
 * - Nhà → Siêu thị
 * - Trường → Lớp học thêm
 * - Siêu thị → Nhà
 * - Một địa điểm bất kỳ → Một địa điểm bất kỳ
 */
object TripSegmentationEngine {

    val defaultKnownPlaces = listOf(
        KnownPlace("Nhà", 21.004869, 105.840545, 250.0),
        KnownPlace("Trường (Bách Khoa)", 21.007500, 105.842647, 250.0)
    )

    private val vnTimeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault()).apply {
        timeZone = vnTimeZone
    }

    private val dateTimeFormat = SimpleDateFormat("HH:mm dd/MM/yyyy", Locale.getDefault()).apply {
        timeZone = vnTimeZone
    }

    private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).apply {
        timeZone = vnTimeZone
    }

    /**
     * Nhận diện tên địa danh dựa trên tọa độ:
     * - Nếu gần địa điểm đã biết (Nhà, Trường, Siêu thị, Vùng an toàn người dùng cài đặt) -> Trả về tên địa điểm
     * - Nếu không gần địa điểm nào -> Trả về định dạng tọa độ hoặc khu vực trực quan
     */
    fun resolveLocationName(
        lat: Double,
        lng: Double,
        knownPlaces: List<KnownPlace> = defaultKnownPlaces
    ): String {
        var closestPlace: KnownPlace? = null
        var minDistance = Double.MAX_VALUE

        for (place in knownPlaces) {
            val dist = GpsCleaningPipeline.haversineMeters(lat, lng, place.latitude, place.longitude)
            if (dist <= place.radiusMeters && dist < minDistance) {
                minDistance = dist
                closestPlace = place
            }
        }

        if (closestPlace != null) {
            return closestPlace.name
        }
        return String.format(Locale.US, "Điểm (%.4f, %.4f)", lat, lng)
    }

    /**
     * Thuật toán phân đoạn chuỗi điểm GPS thành các chuyến đi riêng biệt
     *
     * @param rawPoints Danh sách điểm GPS thô (chưa làm sạch hoặc đã làm sạch)
     * @param cleaningConfig Cấu hình pipeline làm sạch dữ liệu
     * @param segConfig Cấu hình phân đoạn hành trình
     * @param knownPlaces Danh sách địa điểm đã biết để đặt tên chuyến đi
     * @param aiAssessments Danh sách đánh giá AI hiện có để ghép nối kết quả
     * @return Danh sách các chuyến đi (GpsTrip) đã được phân đoạn, sắp xếp mới nhất trước
     */
    fun segmentGpsPoints(
        rawPoints: List<GpsPoint>,
        cleaningConfig: GpsCleaningConfig = GpsCleaningConfig(),
        segConfig: TripSegmentationConfig = TripSegmentationConfig(),
        knownPlaces: List<KnownPlace> = defaultKnownPlaces,
        aiAssessments: List<TripAnomalyItem> = emptyList()
    ): List<GpsTrip> {
        if (rawPoints.isEmpty()) return emptyList()

        // BƯỚC 1: Sắp xếp theo timestamp và chạy toàn bộ Pipeline làm sạch
        val cleanedPoints = GpsCleaningPipeline.processFullPipeline(rawPoints, cleaningConfig)
        if (cleanedPoints.isEmpty()) return emptyList()

        // BƯỚC 2: Tách thành các cụm chuyến đi dựa trên thời gian gián đoạn và thời gian dừng đỗ kéo dài
        val clusters = splitIntoCandidateClusters(cleanedPoints, segConfig)
        val validTrips = mutableListOf<GpsTrip>()

        for ((clusterIndex, cluster) in clusters.withIndex()) {
            val validPointsInCluster = cluster.filter { it.status != GpsPointStatus.INVALID && it.status != GpsPointStatus.GPS_NOISE }
            if (validPointsInCluster.size < segConfig.minTripPoints) {
                // Quá ít điểm, không đủ dữ liệu tạo chuyến
                continue
            }

            // Tính toán các chỉ số hành trình sạch từ cụm
            val metrics = GpsCleaningPipeline.calculateCleanedTripMetrics(cluster, cleaningConfig)

            // Kiểm tra chống chuyến đi giả khi đứng yên trong nhà (Stationary Jitter Suppression)
            val netDisplacement = GpsCleaningPipeline.haversineMeters(
                validPointsInCluster.first().raw.latitude,
                validPointsInCluster.first().raw.longitude,
                validPointsInCluster.last().raw.latitude,
                validPointsInCluster.last().raw.longitude
            )

            // Nếu quãng đường di chuyển và độ dời đầu-cuối đều quá nhỏ (< minTripDistanceKm) -> Bỏ qua
            if (metrics.distanceKm < segConfig.minTripDistanceKm && netDisplacement < (segConfig.minTripDistanceKm * 1000)) {
                continue
            }

            // BƯỚC 3: Phát hiện các điểm dừng ngắn (Short Stops) trong chuyến đi
            val stopPoints = extractStopPoints(cluster, cleaningConfig)

            val startPt = validPointsInCluster.first().raw
            val endPt = validPointsInCluster.last().raw

            val startTimeMillis = startPt.timestampMillis
            val endTimeMillis = endPt.timestampMillis

            val startTimeFormatted = timeFormat.format(Date(startTimeMillis))
            val endTimeFormatted = timeFormat.format(Date(endTimeMillis))
            val dateFormatted = dateFormat.format(Date(startTimeMillis))

            // BƯỚC 4: Nhận diện tên điểm xuất phát và đích đến
            val startLocName = resolveLocationName(startPt.latitude, startPt.longitude, knownPlaces)
            val endLocName = resolveLocationName(endPt.latitude, endPt.longitude, knownPlaces)
            val tripName = "$startLocName → $endLocName"

            // Xác định loại chuyến đi (nếu có gắn liền Nhà/Trường)
            val tripType = when {
                startLocName.contains("Nhà") && endLocName.contains("Trường") -> "HOME_TO_SCHOOL"
                startLocName.contains("Trường") && endLocName.contains("Nhà") -> "SCHOOL_TO_HOME"
                else -> "FREE_ROUTE"
            }

            val tripId = "trip_${startTimeMillis / 1000}_$clusterIndex"

            // BƯỚC 5: Ghép nối với kết quả đánh giá AI (nếu có)
            val matchingAi = aiAssessments.firstOrNull { ai ->
                ai.tripId == tripId ||
                (ai.startTime.isNotEmpty() && isTimeOverlapping(startTimeMillis, endTimeMillis, ai.startTime, ai.endTime))
            }

            val aiStatus = matchingAi?.status ?: when {
                metrics.cleanedPointCount < 4 || (metrics.durationMinutes < 2 && metrics.distanceKm < 0.05) -> "INSUFFICIENT_DATA"
                metrics.distanceKm > 0.05 -> "NORMAL"
                else -> null
            }

            val anomalyScore = matchingAi?.anomalyScore ?: 0.0
            val aiReasons = matchingAi?.reasons ?: emptyList()

            validTrips.add(
                GpsTrip(
                    id = tripId,
                    startTimeMillis = startTimeMillis,
                    endTimeMillis = endTimeMillis,
                    startTimeFormatted = startTimeFormatted,
                    endTimeFormatted = endTimeFormatted,
                    durationMinutes = metrics.durationMinutes,
                    distanceKm = metrics.distanceKm,
                    avgSpeedKmH = metrics.avgSpeedKmH,
                    maxSpeedKmH = metrics.maxSpeedKmH,
                    points = validPointsInCluster.map { it.raw },
                    startPoint = startPt,
                    endPoint = endPt,
                    stopCount = metrics.stopCount,
                    stopDurationMinutes = metrics.stopDurationMinutes,
                    cleanedPoints = cluster,
                    tripType = tripType,
                    tripName = tripName,
                    activityType = "WALKING",
                    activityLabel = if (metrics.maxSpeedKmH > 25.0) "Xe cơ giới" else "Đi bộ",
                    isSimulated = validPointsInCluster.any { it.raw.isSimulated },
                    dateFormatted = dateFormatted,
                    startLocationName = startLocName,
                    endLocationName = endLocName,
                    stopPoints = stopPoints,
                    aiStatus = aiStatus,
                    anomalyScore = anomalyScore,
                    aiReasons = aiReasons
                )
            )
        }

        // BƯỚC 6: Sắp xếp các chuyến đi mới nhất lên đầu (Newest first)
        return validTrips.sortedByDescending { it.startTimeMillis }
    }

    /**
     * Tách chuỗi điểm đã làm sạch thành các cụm chuyến đi tiềm năng
     */
    private fun splitIntoCandidateClusters(
        cleanedPoints: List<CleanedGpsPoint>,
        config: TripSegmentationConfig
    ): List<List<CleanedGpsPoint>> {
        val clusters = mutableListOf<List<CleanedGpsPoint>>()
        var currentCluster = mutableListOf<CleanedGpsPoint>()
        var consecutiveStopDurationMillis = 0L
        var lastValidTime = 0L

        for (pt in cleanedPoints) {
            if (pt.status == GpsPointStatus.INVALID) {
                continue
            }

            if (currentCluster.isEmpty()) {
                currentCluster.add(pt)
                lastValidTime = pt.raw.timestampMillis
                consecutiveStopDurationMillis = if (pt.status == GpsPointStatus.STOPPED) 20_000L else 0L
                continue
            }

            val dt = pt.raw.timestampMillis - lastValidTime
            lastValidTime = pt.raw.timestampMillis

            // Điều kiện 1: Gián đoạn tín hiệu GPS quá lâu (> maxGapMillis) -> Ngắt chuyến
            if (pt.status == GpsPointStatus.GPS_GAP || dt > config.maxGapMillis) {
                if (currentCluster.isNotEmpty()) {
                    clusters.add(currentCluster)
                    currentCluster = mutableListOf()
                }
                currentCluster.add(pt)
                consecutiveStopDurationMillis = 0L
                continue
            }

            // Điều kiện 2: Nhận diện dừng đỗ kéo dài (> minStopDurationForTripEndMillis) kết thúc chuyến
            if (pt.status == GpsPointStatus.STOPPED) {
                consecutiveStopDurationMillis += maxOf(1000L, dt)
                currentCluster.add(pt)

                // Nếu thời gian dừng liên tục vượt ngưỡng kết thúc chuyến (5 phút) và sau đó xe bắt đầu di chuyển
                // Chuyến hiện tại kết thúc tại đây!
            } else if (pt.status == GpsPointStatus.MOVING) {
                if (consecutiveStopDurationMillis >= config.minStopDurationForTripEndMillis && currentCluster.isNotEmpty()) {
                    // Đã dừng đủ lâu ở đích đến và nay bắt đầu chuyến mới
                    clusters.add(currentCluster)
                    currentCluster = mutableListOf()
                }
                consecutiveStopDurationMillis = 0L
                currentCluster.add(pt)
            } else {
                currentCluster.add(pt)
            }
        }

        if (currentCluster.isNotEmpty()) {
            clusters.add(currentCluster)
        }

        return clusters
    }

    /**
     * Trích xuất các điểm dừng đỗ cụ thể trong chuyến đi (Short Stops)
     */
    private fun extractStopPoints(
        cluster: List<CleanedGpsPoint>,
        config: GpsCleaningConfig
    ): List<TripStopPoint> {
        val stopPoints = mutableListOf<TripStopPoint>()
        var stopStartIdx: Int? = null

        for (i in cluster.indices) {
            val pt = cluster[i]
            if (pt.status == GpsPointStatus.STOPPED) {
                if (stopStartIdx == null) {
                    stopStartIdx = i
                }
            } else if (pt.status == GpsPointStatus.MOVING) {
                if (stopStartIdx != null) {
                    val startPt = cluster[stopStartIdx].raw
                    val endPt = cluster[i - 1].raw
                    val durationMillis = endPt.timestampMillis - startPt.timestampMillis

                    // Ghi nhận điểm dừng nếu kéo dài >= 45 giây
                    if (durationMillis >= 45_000L) {
                        val durationMin = maxOf(1L, durationMillis / (60 * 1000L))
                        stopPoints.add(
                            TripStopPoint(
                                latitude = startPt.latitude,
                                longitude = startPt.longitude,
                                startMillis = startPt.timestampMillis,
                                endMillis = endPt.timestampMillis,
                                durationMinutes = durationMin,
                                formattedTime = timeFormat.format(Date(startPt.timestampMillis)),
                                label = "Dừng ${durationMin} phút"
                            )
                        )
                    }
                    stopStartIdx = null
                }
            }
        }

        return stopPoints
    }

    private fun isTimeOverlapping(startMillis: Long, endMillis: Long, isoStart: String, isoEnd: String): Boolean {
        return try {
            val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val sTime = isoFormat.parse(isoStart.take(19))?.time ?: return false
            val eTime = isoFormat.parse(isoEnd.take(19))?.time ?: (sTime + 10 * 60 * 1000L)

            // Kiểm tra giao nhau giữa [startMillis, endMillis] và [sTime, eTime] với dung sai 5 phút
            val tolerance = 5 * 60 * 1000L
            maxOf(startMillis, sTime) <= minOf(endMillis + tolerance, eTime + tolerance)
        } catch (_: Exception) {
            false
        }
    }
}
