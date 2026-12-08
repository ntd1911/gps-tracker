package com.example.gpstracker.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.gpstracker.data.model.DateFilterOption
import com.example.gpstracker.data.model.GpsPoint
import com.example.gpstracker.data.model.GpsTrip
import com.example.gpstracker.data.model.GpsUiState
import com.example.gpstracker.data.model.HistoryDateFilter
import com.example.gpstracker.data.model.HistoryFilterCriteria
import com.example.gpstracker.data.model.HistoryUiState
import com.example.gpstracker.data.model.TripAiStatusFilter
import com.example.gpstracker.data.model.TripDistanceFilter
import com.example.gpstracker.data.model.TripSegmentationEngine
import com.example.gpstracker.data.model.TripTimeOfDayFilter
import com.example.gpstracker.data.repository.AiAnomalyRepository
import com.example.gpstracker.data.repository.GpsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class GpsViewModel(
    private val repository: GpsRepository = GpsRepository(),
    private val aiRepository: AiAnomalyRepository = AiAnomalyRepository()
) : ViewModel() {

    private val vnTimeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")

    // State cho GPS Realtime (GpsScreen & MapScreen)
    private val _uiState = MutableStateFlow<GpsUiState>(GpsUiState.Loading)
    val uiState: StateFlow<GpsUiState> = _uiState.asStateFlow()

    // State cho Lịch sử hành trình (HistoryScreen)
    private val _historyUiState = MutableStateFlow<HistoryUiState>(HistoryUiState.Loading)
    val historyUiState: StateFlow<HistoryUiState> = _historyUiState.asStateFlow()

    // Bộ lọc ngày cũ (tương thích ngược)
    private val _selectedFilter = MutableStateFlow(HistoryDateFilter.ALL)
    val selectedFilter: StateFlow<HistoryDateFilter> = _selectedFilter.asStateFlow()

    // Tiêu chí lọc đa chiều nâng cao
    private val _filterCriteria = MutableStateFlow(HistoryFilterCriteria())
    val filterCriteria: StateFlow<HistoryFilterCriteria> = _filterCriteria.asStateFlow()

    // Danh sách ngày có dữ liệu thực tế (được trích xuất động từ tập dữ liệu)
    private val _availableDateOptions = MutableStateFlow<List<DateFilterOption>>(
        listOf(DateFilterOption("ALL", "Tất cả"))
    )
    val availableDateOptions: StateFlow<List<DateFilterOption>> = _availableDateOptions.asStateFlow()

    private val _selectedTrip = MutableStateFlow<GpsTrip?>(null)
    val selectedTrip: StateFlow<GpsTrip?> = _selectedTrip.asStateFlow()

    // Danh sách toàn bộ các chuyến đi trong lịch sử
    private var allHistoryTrips: List<GpsTrip> = emptyList()

    private var autoRefreshJob: Job? = null
    private val refreshIntervalMs = 20_000L

    init {
        fetchGpsData(isSilent = false)
        startAutoRefresh()
    }

    /**
     * Bắt đầu vòng lặp tự động lấy dữ liệu định kỳ mỗi 20s cho Realtime GPS
     */
    fun startAutoRefresh() {
        autoRefreshJob?.cancel()
        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(refreshIntervalMs)
                fetchGpsData(channelId = "3348114", isSilent = true)
            }
        }
    }

    /**
     * Dừng vòng lặp tự động lấy dữ liệu
     */
    fun stopAutoRefresh() {
        autoRefreshJob?.cancel()
        autoRefreshJob = null
    }

    /**
     * Lấy dữ liệu GPS mới nhất từ ThingSpeak cho màn hình Realtime
     */
    fun fetchGpsData(channelId: String = "3348114", isSilent: Boolean = false) {
        viewModelScope.launch {
            if (!isSilent && _uiState.value !is GpsUiState.Success) {
                _uiState.value = GpsUiState.Loading
            }

            try {
                Log.d("GpsViewModel", "Bắt đầu tải GPS Realtime (isSilent=$isSilent)...")
                val data = repository.getLatestGps(channelId)
                Log.d("GpsViewModel", "Tải GPS Realtime thành công: $data")
                _uiState.value = GpsUiState.Success(data)
            } catch (e: UnknownHostException) {
                Log.e("GpsViewModel", "Lỗi DNS/mạng", e)
                if (_uiState.value !is GpsUiState.Success) {
                    _uiState.value = GpsUiState.Error("Không thể phân giải địa chỉ ThingSpeak. Vui lòng kiểm tra kết nối Internet trên thiết bị.")
                }
            } catch (e: SocketTimeoutException) {
                Log.e("GpsViewModel", "Hết thời gian chờ kết nối", e)
                if (_uiState.value !is GpsUiState.Success) {
                    _uiState.value = GpsUiState.Error("Hết thời gian chờ kết nối tới máy chủ ThingSpeak. Vui lòng thử lại.")
                }
            } catch (e: IOException) {
                Log.e("GpsViewModel", "Lỗi I/O mạng", e)
                if (_uiState.value !is GpsUiState.Success) {
                    _uiState.value = GpsUiState.Error("Lỗi kết nối mạng: ${e.localizedMessage}")
                }
            } catch (t: Throwable) {
                Log.e("GpsViewModel", "Lỗi khác khi tải GPS", t)
                if (_uiState.value !is GpsUiState.Success) {
                    _uiState.value = GpsUiState.Error(t.localizedMessage ?: "Đã xảy ra lỗi không xác định.")
                }
            }
        }
    }

    // ==========================================
    // QUẢN LÝ LỊCH SỬ HÀNH TRÌNH TẤT CẢ CHUYẾN ĐI
    // ==========================================

    /**
     * Nạp lịch sử hành trình từ nguồn dữ liệu thực tế ThingSpeak kết hợp dữ liệu mô phỏng
     */
    fun ensureHistoryLoaded(context: Context, channelId: String = "3348114") {
        if (allHistoryTrips.isEmpty()) {
            loadHistory(context, forceRemote = false, channelId = channelId)
        } else {
            applyCurrentFilter()
        }
    }

    /**
     * Tải lại lịch sử hành trình từ ThingSpeak và phân đoạn tự động
     */
    fun loadHistory(context: Context? = null, forceRemote: Boolean = false, channelId: String = "3348114") {
        viewModelScope.launch {
            _historyUiState.value = HistoryUiState.Loading

            try {
                // 1. Lấy kết quả đánh giá AI (nếu backend đang chạy) để ghép nối trạng thái AI
                val aiAssessments = try {
                    val aiRes = aiRepository.getAiAnomalies(channelId)
                    if (aiRes.isSuccess) aiRes.getOrNull()?.anomalies ?: emptyList() else emptyList()
                } catch (_: Exception) {
                    emptyList()
                }

                // 2. Tải toàn bộ chuyến đi thật từ ThingSpeak kết hợp chuyến đi mẫu GPX
                val trips = if (context != null) {
                    repository.loadAllTrips(
                        context = context,
                        channelId = channelId,
                        knownPlaces = TripSegmentationEngine.defaultKnownPlaces,
                        aiAssessments = aiAssessments
                    )
                } else {
                    repository.loadRealTripsFromThingSpeak(
                        channelId = channelId,
                        knownPlaces = TripSegmentationEngine.defaultKnownPlaces,
                        aiAssessments = aiAssessments
                    )
                }

                allHistoryTrips = trips
                Log.d("GpsViewModel", "Tổng cộng đã nạp ${trips.size} chuyến đi vào lịch sử.")

                // 3. Trích xuất danh sách ngày có dữ liệu thực tế
                updateAvailableDateOptions(trips)

                applyCurrentFilter()
            } catch (e: Exception) {
                Log.e("GpsViewModel", "Lỗi nạp lịch sử hành trình", e)
                _historyUiState.value = HistoryUiState.Error("Không thể tải lịch sử hành trình: ${e.localizedMessage}")
            }
        }
    }

    /**
     * Tự động trích xuất các ngày có trong tập dữ liệu để sinh bộ lọc linh hoạt
     */
    private fun updateAvailableDateOptions(trips: List<GpsTrip>) {
        val uniqueDates = trips.mapNotNull { it.dateFormatted.takeIf { d -> d.isNotBlank() } }.distinct()
        val options = mutableListOf<DateFilterOption>()

        options.add(DateFilterOption("ALL", "Tất cả"))

        val todayStr = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).apply { timeZone = vnTimeZone }.format(Date())
        val cal = Calendar.getInstance(vnTimeZone).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yesterdayStr = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).apply { timeZone = vnTimeZone }.format(cal.time)

        for (dateStr in uniqueDates) {
            val label = when (dateStr) {
                todayStr -> "Hôm nay"
                yesterdayStr -> "Hôm qua"
                else -> {
                    // Cắt bớt năm để chip ngắn gọn (vd "03/11/2026" -> "03/11")
                    val parts = dateStr.split("/")
                    if (parts.size >= 2) "${parts[0]}/${parts[1]}" else dateStr
                }
            }
            options.add(DateFilterOption(id = "DATE_$dateStr", label = label, dateString = dateStr))
        }

        options.add(DateFilterOption("CUSTOM", "Tùy chọn..."))
        _availableDateOptions.value = options
    }

    /**
     * Chọn mục lọc ngày từ danh sách động
     */
    fun setDateFilterOption(option: DateFilterOption) {
        if (option.id == "ALL") {
            _filterCriteria.value = _filterCriteria.value.copy(
                selectedDate = null,
                customStartMillis = null,
                customEndMillis = null
            )
            _selectedFilter.value = HistoryDateFilter.ALL
        } else if (option.id != "CUSTOM" && option.dateString != null) {
            _filterCriteria.value = _filterCriteria.value.copy(
                selectedDate = option.dateString,
                customStartMillis = null,
                customEndMillis = null
            )
        }
        applyCurrentFilter()
    }

    /**
     * Chọn bộ lọc ngày tương thích ngược
     */
    fun setDateFilter(filter: HistoryDateFilter) {
        _selectedFilter.value = filter
        if (filter == HistoryDateFilter.ALL) {
            _filterCriteria.value = _filterCriteria.value.copy(
                selectedDate = null,
                customStartMillis = null,
                customEndMillis = null
            )
        } else if (filter.dateMatch != null) {
            _filterCriteria.value = _filterCriteria.value.copy(
                selectedDate = filter.dateMatch,
                customStartMillis = null,
                customEndMillis = null
            )
        }
        applyCurrentFilter()
    }

    /**
     * Lọc tùy chọn theo khoảng thời gian tùy chọn (millis)
     */
    fun setCustomDateRange(startMillis: Long, endMillis: Long) {
        _selectedFilter.value = HistoryDateFilter.CUSTOM
        _filterCriteria.value = _filterCriteria.value.copy(
            selectedDate = null,
            customStartMillis = startMillis,
            customEndMillis = endMillis
        )
        applyCurrentFilter()
    }

    /**
     * Lọc theo cự ly di chuyển
     */
    fun setDistanceFilter(filter: TripDistanceFilter) {
        _filterCriteria.value = _filterCriteria.value.copy(distanceFilter = filter)
        applyCurrentFilter()
    }

    /**
     * Lọc theo trạng thái đánh giá AI
     */
    fun setAiStatusFilter(filter: TripAiStatusFilter) {
        _filterCriteria.value = _filterCriteria.value.copy(aiStatusFilter = filter)
        applyCurrentFilter()
    }

    /**
     * Lọc theo khung giờ trong ngày
     */
    fun setTimeOfDayFilter(filter: TripTimeOfDayFilter) {
        _filterCriteria.value = _filterCriteria.value.copy(timeOfDayFilter = filter)
        applyCurrentFilter()
    }

    /**
     * Đặt lại toàn bộ bộ lọc về mặc định
     */
    fun resetFilters() {
        _selectedFilter.value = HistoryDateFilter.ALL
        _filterCriteria.value = HistoryFilterCriteria()
        applyCurrentFilter()
    }

    /**
     * Chọn hoặc bỏ chọn một chuyến đi cụ thể để xem chi tiết
     */
    fun selectTrip(trip: GpsTrip?) {
        _selectedTrip.value = trip
        val current = _historyUiState.value
        if (current is HistoryUiState.Success) {
            _historyUiState.value = current.copy(selectedTrip = trip)
        }
    }

    /**
     * Áp dụng toàn bộ tiêu chí lọc lên danh sách chuyến đi thực tế
     */
    private fun applyCurrentFilter() {
        if (allHistoryTrips.isEmpty()) {
            _historyUiState.value = HistoryUiState.Empty("Chưa có chuyến đi nào được ghi nhận.")
            return
        }

        val criteria = _filterCriteria.value

        val filtered = allHistoryTrips.filter { trip ->
            // 1. Lọc theo ngày
            if (criteria.selectedDate != null) {
                if (trip.dateFormatted != criteria.selectedDate) return@filter false
            } else if (criteria.customStartMillis != null && criteria.customEndMillis != null) {
                if (trip.startTimeMillis !in criteria.customStartMillis..criteria.customEndMillis) return@filter false
            }

            // 2. Lọc theo cự ly
            when (criteria.distanceFilter) {
                TripDistanceFilter.ALL -> {}
                TripDistanceFilter.SHORT -> if (trip.distanceKm >= 1.0) return@filter false
                TripDistanceFilter.MEDIUM -> if (trip.distanceKm < 1.0 || trip.distanceKm > 3.0) return@filter false
                TripDistanceFilter.LONG -> if (trip.distanceKm <= 3.0) return@filter false
            }

            // 3. Lọc theo trạng thái AI
            when (criteria.aiStatusFilter) {
                TripAiStatusFilter.ALL -> {}
                TripAiStatusFilter.NORMAL -> if (trip.aiStatus != "NORMAL") return@filter false
                TripAiStatusFilter.ANOMALOUS -> if (trip.aiStatus != "ANOMALOUS") return@filter false
                TripAiStatusFilter.INSUFFICIENT -> if (trip.aiStatus != "INSUFFICIENT_DATA") return@filter false
            }

            // 4. Lọc theo khung giờ
            if (criteria.timeOfDayFilter != TripTimeOfDayFilter.ALL) {
                val cal = Calendar.getInstance(vnTimeZone).apply { timeInMillis = trip.startTimeMillis }
                val hour = cal.get(Calendar.HOUR_OF_DAY)
                if (hour < criteria.timeOfDayFilter.startHour || hour >= criteria.timeOfDayFilter.endHour) {
                    return@filter false
                }
            }

            true
        }

        if (filtered.isEmpty()) {
            _historyUiState.value = HistoryUiState.Empty("Không tìm thấy chuyến đi nào phù hợp với bộ lọc hiện tại.")
            return
        }

        emitTripsSuccess(filtered)
    }

    private fun emitTripsSuccess(trips: List<GpsTrip>) {
        val totalDistance = Math.round(trips.sumOf { it.distanceKm } * 10.0) / 10.0
        val totalDuration = trips.sumOf { it.durationMinutes }

        _historyUiState.value = HistoryUiState.Success(
            trips = trips,
            totalDistanceKm = totalDistance,
            totalDurationMinutes = totalDuration,
            totalTrips = trips.size,
            selectedTrip = _selectedTrip.value
        )
    }

    override fun onCleared() {
        super.onCleared()
        stopAutoRefresh()
    }
}
