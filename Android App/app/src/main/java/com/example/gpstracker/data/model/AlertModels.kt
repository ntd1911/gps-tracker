package com.example.gpstracker.data.model

import com.google.gson.annotations.SerializedName

/**
 * Đối tượng Cảnh báo theo luật lưu trữ trên MongoDB
 */
data class AlertItem(
    @SerializedName("_id")
    val id: String? = null,
    val deviceId: String,
    val type: String, // GEOFENCE_EXIT, GEOFENCE_ENTER, OVERSPEED, SIGNAL_LOST, GPS_JUMP
    val severity: String = "MEDIUM", // HIGH, MEDIUM, LOW
    val title: String,
    val description: String,
    val lat: Double? = null,
    val lng: Double? = null,
    val speed: Double? = null,
    val createdAt: String? = null,
    val isRead: Boolean = false
)

/**
 * Đối tượng Vùng an toàn (Geofence)
 */
data class GeofenceItem(
    @SerializedName("_id")
    val id: String? = null,
    val deviceId: String,
    val name: String,
    val lat: Double,
    val lng: Double,
    val radius: Double, // bán kính tính bằng mét
    val enabled: Boolean = true,
    val createdAt: String? = null
)

/**
 * Cấu hình ngưỡng cảnh báo theo luật
 */
data class AlertConfig(
    val overspeedThresholdKmH: Double = 60.0,
    val maxSignalAgeMinutes: Int = 10,
    val maxImpliedSpeedKmH: Double = 250.0
)

data class GeofenceSaveResponse(
    val success: Boolean,
    val message: String? = null,
    val data: GeofenceItem? = null
)

data class AlertSaveResponse(
    val success: Boolean,
    val message: String? = null,
    val data: AlertItem? = null,
    val duplicate: Boolean? = false
)

data class SimpleResponse(
    val success: Boolean? = true,
    val message: String? = null
)

/**
 * Trạng thái giao diện Cảnh báo
 */
sealed interface AlertUiState {
    data object Loading : AlertUiState
    data class Success(
        val alerts: List<AlertItem>,
        val geofences: List<GeofenceItem>,
        val config: AlertConfig,
        val isEvaluating: Boolean = false
    ) : AlertUiState
    data class Error(val message: String) : AlertUiState
}
