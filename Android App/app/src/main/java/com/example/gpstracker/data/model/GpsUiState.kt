package com.example.gpstracker.data.model

data class GpsData(
    val latitude: String,
    val longitude: String,
    val speed: String,
    val satellites: String,
    val timestamp: String
)

sealed interface GpsUiState {
    data object Loading : GpsUiState
    data class Success(val data: GpsData) : GpsUiState
    data class Error(val message: String) : GpsUiState
}
