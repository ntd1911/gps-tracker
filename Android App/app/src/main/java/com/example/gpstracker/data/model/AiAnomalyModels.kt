package com.example.gpstracker.data.model

import com.google.gson.annotations.SerializedName

data class AnomalyPointDto(
    @SerializedName("latitude")
    val latitude: Double,
    @SerializedName("longitude")
    val longitude: Double,
    @SerializedName("speed")
    val speed: Double = 0.0,
    @SerializedName("timestamp")
    val timestamp: String = "",
    @SerializedName("reason")
    val reason: String = ""
)

data class TripDisplayPointDto(
    @SerializedName("latitude")
    val latitude: Double,
    @SerializedName("longitude")
    val longitude: Double
)

data class TripAnomalyItem(
    @SerializedName("_id")
    val id: String = "",
    @SerializedName("deviceId")
    val deviceId: String = "",
    @SerializedName("tripId")
    val tripId: String = "",
    @SerializedName("startTime")
    val startTime: String = "",
    @SerializedName("endTime")
    val endTime: String = "",
    @SerializedName("distanceKm")
    val distanceKm: Double = 0.0,
    @SerializedName("durationMinutes")
    val durationMinutes: Double = 0.0,
    @SerializedName("avgSpeedKmH")
    val avgSpeedKmH: Double = 0.0,
    @SerializedName("maxSpeedKmH")
    val maxSpeedKmH: Double = 0.0,
    @SerializedName("status")
    val status: String = "NORMAL", // NORMAL, ANOMALOUS, INSUFFICIENT_DATA
    @SerializedName("riskLevel")
    val riskLevel: String = "NORMAL", // NORMAL, SUSPICIOUS, HIGH_RISK
    @SerializedName("routeSummary")
    val routeSummary: String = "Lộ trình tự do",
    @SerializedName("stopDurationMinutes")
    val stopDurationMinutes: Double = 0.0,
    @SerializedName("stopCount")
    val stopCount: Int = 0,
    @SerializedName("isSimulated")
    val isSimulated: Boolean = false,
    @SerializedName("displayPoints")
    val displayPoints: List<TripDisplayPointDto> = emptyList(),
    @SerializedName("anomalyScore")
    val anomalyScore: Double = 0.0,
    @SerializedName("isAnomaly")
    val isAnomaly: Boolean = false,
    @SerializedName("reasons")
    val reasons: List<String> = emptyList(),
    @SerializedName("anomalyPoints")
    val anomalyPoints: List<AnomalyPointDto> = emptyList(),
    @SerializedName("analyzedAt")
    val analyzedAt: String = ""
)

data class AiBaselineProfile(
    @SerializedName("route_name")
    val routeName: String = "Nhà ↔ Trường",
    @SerializedName("normal_distance_km_range")
    val normalDistanceRange: List<Double> = listOf(0.45, 0.55),
    @SerializedName("normal_duration_min_range")
    val normalDurationRange: List<Double> = listOf(7.0, 14.0),
    @SerializedName("normal_avg_speed_kmh_range")
    val normalAvgSpeedRange: List<Double> = listOf(3.5, 5.5),
    @SerializedName("normal_max_speed_kmh")
    val normalMaxSpeedKmH: Double = 6.5,
    @SerializedName("max_safe_speed_kmh")
    val maxSafeSpeedKmH: Double = 25.0,
    @SerializedName("learned_from_trips")
    val learnedFromTrips: Int = 20,
    @SerializedName("activity_type")
    val activityType: String = "WALKING"
)

data class AiBaselineResponse(
    @SerializedName("success")
    val success: Boolean,
    @SerializedName("baseline")
    val baseline: AiBaselineProfile? = null
)

data class AiAnomaliesResponse(
    @SerializedName("success")
    val success: Boolean,
    @SerializedName("aiStatus")
    val aiStatus: String? = "online",
    @SerializedName("message")
    val message: String? = "",
    @SerializedName("count")
    val count: Int = 0,
    @SerializedName("anomalies")
    val anomalies: List<TripAnomalyItem> = emptyList()
)

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Success(
        val anomalies: List<TripAnomalyItem>,
        val aiStatus: String,
        val message: String
    ) : AiUiState
    data class Error(val message: String) : AiUiState
}
