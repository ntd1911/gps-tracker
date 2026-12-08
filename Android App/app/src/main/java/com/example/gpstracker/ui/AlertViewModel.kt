package com.example.gpstracker.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.gpstracker.data.model.AlertConfig
import com.example.gpstracker.data.model.AlertItem
import com.example.gpstracker.data.model.AlertUiState
import com.example.gpstracker.data.model.AiAnomaliesResponse
import com.example.gpstracker.data.model.AiUiState
import com.example.gpstracker.data.model.GeofenceItem
import com.example.gpstracker.data.model.GpsData
import com.example.gpstracker.data.model.TripAnomalyItem
import com.example.gpstracker.data.repository.AiAnomalyRepository
import com.example.gpstracker.data.repository.AlertRepository
import com.example.gpstracker.notification.AlertNotificationManager
import com.example.gpstracker.rule.RuleAlertEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AlertViewModel(
    application: Application,
    private val repository: AlertRepository,
    private val aiRepository: AiAnomalyRepository = AiAnomalyRepository()
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application,
        AlertRepository(),
        AiAnomalyRepository()
    )

    private val ruleEngine = RuleAlertEngine()

    private val _uiState = MutableStateFlow<AlertUiState>(AlertUiState.Loading)
    val uiState: StateFlow<AlertUiState> = _uiState.asStateFlow()

    private val _config = MutableStateFlow(AlertConfig())
    val config: StateFlow<AlertConfig> = _config.asStateFlow()

    // State cho hệ thống Phân tích AI Bất thường (Isolation Forest)
    private val _aiUiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiUiState: StateFlow<AiUiState> = _aiUiState.asStateFlow()

    private val _baselineProfile = MutableStateFlow<com.example.gpstracker.data.model.AiBaselineProfile?>(null)
    val baselineProfile: StateFlow<com.example.gpstracker.data.model.AiBaselineProfile?> = _baselineProfile.asStateFlow()

    private val _aiFilter = MutableStateFlow("ALL") // ALL, ANOMALOUS, NORMAL, INSUFFICIENT_DATA
    val aiFilter: StateFlow<String> = _aiFilter.asStateFlow()

    fun setAiFilter(filter: String) {
        _aiFilter.value = filter
    }

    private var currentGeofences = listOf<GeofenceItem>()
    private var currentAlerts = listOf<AlertItem>()

    init {
        AlertNotificationManager.initNotificationChannel(application)
        loadData()
        loadAiAnomalies(triggerScan = false)
    }

    /**
     * Tải danh sách các chuyến đi bất thường được phân tích bởi AI
     */
    fun loadAiAnomalies(deviceId: String = "3348114", triggerScan: Boolean = false) {
        viewModelScope.launch {
            _aiUiState.value = AiUiState.Loading

            // Tải Baseline profile cho tuyến mẫu chuẩn
            val baselineRes = aiRepository.getAiBaseline()
            if (baselineRes.isSuccess) {
                _baselineProfile.value = baselineRes.getOrNull()
            }

            val result = if (triggerScan) {
                aiRepository.triggerAiAnalysis(deviceId)
            } else {
                aiRepository.getAiAnomalies(deviceId)
            }

            result.onSuccess { res ->
                val list = res.anomalies
                _aiUiState.value = AiUiState.Success(
                    anomalies = list,
                    aiStatus = res.aiStatus ?: "online",
                    message = res.message ?: "Phân tích thành công"
                )

                // Chỉ gửi Push Notification cho chuyến ANOMALOUS khi quét mới
                // Tuyệt đối KHÔNG gửi thông báo cho chuyến NORMAL hoặc INSUFFICIENT_DATA
                if (triggerScan) {
                    val anomalousTrips = list.filter { it.status == "ANOMALOUS" || it.isAnomaly }
                    if (anomalousTrips.isNotEmpty()) {
                        val latestAnom = anomalousTrips.first()
                        val reasonText = latestAnom.reasons.firstOrNull() ?: "Phát hiện chỉ số lệch chuẩn hành trình"
                        AlertNotificationManager.showNotification(
                            context = getApplication(),
                            title = "AI: Phát hiện hành trình bất thường (${(latestAnom.anomalyScore * 100).toInt()}%)",
                            message = "${latestAnom.routeSummary}: $reasonText",
                            alertType = "AI_ANOMALY"
                        )
                    }
                }
            }.onFailure { err ->
                _aiUiState.value = AiUiState.Error(
                    err.localizedMessage ?: "Không thể kết nối đến dịch vụ AI"
                )
            }
        }
    }

    /**
     * Tải danh sách Geofence và lịch sử Cảnh báo từ backend
     */
    fun loadData(deviceId: String = "3348114", isSilent: Boolean = false) {
        viewModelScope.launch {
            if (!isSilent && _uiState.value !is AlertUiState.Success) {
                _uiState.value = AlertUiState.Loading
            }

            try {
                val fenceRes = repository.getGeofences(deviceId)
                val alertRes = repository.getAlerts(deviceId)

                if (fenceRes.isSuccess) {
                    currentGeofences = fenceRes.getOrDefault(emptyList())
                }
                if (alertRes.isSuccess) {
                    currentAlerts = alertRes.getOrDefault(emptyList())
                }

                _uiState.value = AlertUiState.Success(
                    alerts = currentAlerts,
                    geofences = currentGeofences,
                    config = _config.value
                )
            } catch (e: Exception) {
                Log.e("AlertViewModel", "Lỗi tải dữ liệu cảnh báo", e)
                if (_uiState.value !is AlertUiState.Success) {
                    _uiState.value = AlertUiState.Error("Không thể tải dữ liệu cảnh báo: ${e.localizedMessage}")
                }
            }
        }
    }

    /**
     * Đánh giá dữ liệu GPS mới nhất theo các luật
     */
    fun evaluateGps(gpsData: GpsData, deviceId: String = "3348114") {
        viewModelScope.launch {
            val generatedAlerts = ruleEngine.evaluate(
                deviceId = deviceId,
                gpsData = gpsData,
                geofences = currentGeofences,
                config = _config.value
            )

            if (generatedAlerts.isNotEmpty()) {
                Log.d("AlertViewModel", "Đã phát hiện ${generatedAlerts.size} cảnh báo mới!")

                val updatedList = currentAlerts.toMutableList()

                for (newAlert in generatedAlerts) {
                    // 1. Gửi thông báo Android (Push Notification)
                    AlertNotificationManager.showNotification(
                        context = getApplication(),
                        title = newAlert.title,
                        message = newAlert.description,
                        alertType = newAlert.type
                    )

                    // 2. Lưu vào backend MongoDB
                    val saveRes = repository.createAlert(newAlert)
                    val savedAlert = saveRes.getOrNull() ?: newAlert

                    // 3. Thêm vào đầu danh sách UI
                    updatedList.add(0, savedAlert)
                }

                currentAlerts = updatedList
                _uiState.value = AlertUiState.Success(
                    alerts = currentAlerts,
                    geofences = currentGeofences,
                    config = _config.value
                )
            }
        }
    }

    /**
     * Thêm hoặc cập nhật Geofence
     */
    fun saveGeofence(
        name: String,
        lat: Double,
        lng: Double,
        radius: Double,
        enabled: Boolean = true,
        id: String? = null,
        deviceId: String = "3348114",
        onDone: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.saveGeofence(
                deviceId = deviceId,
                name = name,
                lat = lat,
                lng = lng,
                radius = radius,
                enabled = enabled,
                id = id
            )
            res.onSuccess { item ->
                loadData(deviceId, isSilent = true)
                onDone(true, "Đã lưu vùng an toàn '${item.name}'")
            }.onFailure { err ->
                onDone(false, err.message ?: "Lỗi khi lưu vùng an toàn")
            }
        }
    }

    /**
     * Bật / Tắt một vùng an toàn
     */
    fun toggleGeofence(id: String, enabled: Boolean, deviceId: String = "3348114") {
        viewModelScope.launch {
            val res = repository.toggleGeofence(id, enabled)
            res.onSuccess {
                loadData(deviceId, isSilent = true)
            }
        }
    }

    /**
     * Xóa một vùng an toàn
     */
    fun deleteGeofence(id: String, deviceId: String = "3348114", onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.deleteGeofence(id)
            if (res.isSuccess) {
                loadData(deviceId, isSilent = true)
                onDone(true)
            } else {
                onDone(false)
            }
        }
    }

    /**
     * Cập nhật cấu hình ngưỡng cảnh báo
     */
    fun updateConfig(newConfig: AlertConfig) {
        _config.value = newConfig
        val current = _uiState.value
        if (current is AlertUiState.Success) {
            _uiState.value = current.copy(config = newConfig)
        }
    }

    /**
     * Xóa toàn bộ lịch sử cảnh báo của thiết bị
     */
    fun clearAllAlerts(deviceId: String = "3348114", onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.clearAlerts(deviceId)
            if (res.isSuccess) {
                currentAlerts = emptyList()
                val current = _uiState.value
                if (current is AlertUiState.Success) {
                    _uiState.value = current.copy(alerts = emptyList())
                }
                onDone(true)
            } else {
                onDone(false)
            }
        }
    }

    /**
     * Xóa 1 cảnh báo cụ thể
     */
    fun acknowledge(id: String, done: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = repository.acknowledge(id).getOrDefault(false)
            if (ok) loadData(isSilent = true)
            done(ok)
        }
    }

    fun deleteAlert(id: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.deleteAlert(id)
            if (res.isSuccess) {
                currentAlerts = currentAlerts.filter { it.id != id }
                val current = _uiState.value
                if (current is AlertUiState.Success) {
                    _uiState.value = current.copy(alerts = currentAlerts)
                }
                onDone(true)
            } else {
                onDone(false)
            }
        }
    }
}
