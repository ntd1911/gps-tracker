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
 * Một điểm GPS trong hành trình
 */
data class GpsPoint(
    val latitude: Double,
    val longitude: Double,
    val speed: Double,
    val satellites: Int,
    val timestampMillis: Long,
    val formattedTime: String,
    val isSimulated: Boolean = false,
    val tripType: String? = null,
    val activityType: String = "WALKING"
)

/**
 * Một chuyến đi hoàn chỉnh được phân đoạn từ các điểm GPS thực tế
 */
data class GpsTrip(
    val id: String,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val startTimeFormatted: String,
    val endTimeFormatted: String,
    val durationMinutes: Long,
    val distanceKm: Double,
    val avgSpeedKmH: Double,
    val maxSpeedKmH: Double,
    val points: List<GpsPoint>,
    val startPoint: GpsPoint,
    val endPoint: GpsPoint,
    val stopCount: Int,
    val stopDurationMinutes: Long = 0L,
    val cleanedPoints: List<CleanedGpsPoint> = emptyList(),
    val tripType: String? = null,
    val tripName: String? = null,
    val activityType: String = "WALKING",
    val activityLabel: String = "Đi bộ",
    val isSimulated: Boolean = false,
    val dateFormatted: String = "",
    val startLocationName: String = "",
    val endLocationName: String = "",
    val stopPoints: List<TripStopPoint> = emptyList(),
    val aiStatus: String? = null, // "NORMAL", "ANOMALOUS", "INSUFFICIENT_DATA"
    val anomalyScore: Double? = null,
    val aiReasons: List<String> = emptyList()
)

/**
 * Cấu hình các ngưỡng phân nhóm chuyến đi (Trip Segmentation)
 */
object TripConfig {
    const val MAX_GAP_MILLIS = 10 * 60 * 1000L
    const val MIN_MOVING_SPEED_KMH = 1.0
    const val MIN_POINT_DISTANCE_METERS = 5.0
    const val MIN_POINTS_PER_TRIP = 2

    fun calculateDistanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadius = 6371000.0 // meters
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadius * c
    }
}

/**
 * Trạng thái giao diện Lịch sử hành trình
 */
sealed interface HistoryUiState {
    data object Loading : HistoryUiState

    data class Success(
        val trips: List<GpsTrip>,
        val totalDistanceKm: Double,
        val totalDurationMinutes: Long,
        val totalTrips: Int,
        val selectedTrip: GpsTrip? = null
    ) : HistoryUiState

    data class Empty(
        val message: String
    ) : HistoryUiState

    data class Error(
        val message: String
    ) : HistoryUiState
}

/**
 * Tùy chọn lọc theo cự ly di chuyển
 */
enum class TripDistanceFilter(val label: String) {
    ALL("Tất cả cự ly"),
    SHORT("Dưới 1 km"),       // < 1.0 km
    MEDIUM("1 - 3 km"),       // 1.0 .. 3.0 km
    LONG("Trên 3 km")         // > 3.0 km
}

/**
 * Tùy chọn lọc theo trạng thái đánh giá AI
 */
enum class TripAiStatusFilter(val label: String, val statusValue: String?) {
    ALL("Tất cả trạng thái", null),
    NORMAL("Bình thường", "NORMAL"),
    ANOMALOUS("Bất thường", "ANOMALOUS"),
    INSUFFICIENT("Chưa đủ dữ liệu", "INSUFFICIENT_DATA")
}

/**
 * Tùy chọn lọc theo khung giờ xuất phát
 */
enum class TripTimeOfDayFilter(val label: String, val startHour: Int = 0, val endHour: Int = 24) {
    ALL("Cả ngày", 0, 24),
    MORNING("Sáng (05h - 12h)", 5, 12),
    AFTERNOON("Chiều (12h - 18h)", 12, 18),
    EVENING("Tối (18h - 24h)", 18, 24)
}

/**
 * Mục ngày linh động hiển thị trong thanh lọc
 */
data class DateFilterOption(
    val id: String,
    val label: String,
    val dateString: String? = null // dd/MM/yyyy
)

/**
 * Tiêu chí lọc kết hợp cho màn hình Lịch sử hành trình
 */
data class HistoryFilterCriteria(
    val selectedDate: String? = null, // "dd/MM/yyyy" hoặc null nếu xem tất cả
    val customStartMillis: Long? = null,
    val customEndMillis: Long? = null,
    val distanceFilter: TripDistanceFilter = TripDistanceFilter.ALL,
    val aiStatusFilter: TripAiStatusFilter = TripAiStatusFilter.ALL,
    val timeOfDayFilter: TripTimeOfDayFilter = TripTimeOfDayFilter.ALL
)

/**
 * Bộ lọc ngày tương thích ngược
 */
enum class HistoryDateFilter(val label: String, val dateMatch: String? = null) {
    ALL("Tất cả"),
    DATA_30_OCT("30/10", "30/10/2026"),
    DATA_31_OCT("31/10", "31/10/2026"),
    DATA_01_NOV("01/11", "01/11/2026"),
    DATA_02_NOV("02/11", "02/11/2026"),
    DATA_03_NOV("03/11", "03/11/2026"),
    DATA_04_NOV("04/11", "04/11/2026"),
    DATA_05_NOV("05/11", "05/11/2026"),
    DATA_06_NOV("06/11", "06/11/2026"),
    DATA_07_NOV("07/11", "07/11/2026"),
    DATA_08_NOV("08/11", "08/11/2026"),
    CUSTOM("Tùy chọn")
}
