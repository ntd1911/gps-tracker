package com.example.gpstracker.ui.screens

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.gpstracker.data.model.DateFilterOption
import com.example.gpstracker.data.model.GpsPoint
import com.example.gpstracker.data.model.GpsTrip
import com.example.gpstracker.data.model.HistoryDateFilter
import com.example.gpstracker.data.model.HistoryUiState
import com.example.gpstracker.data.model.TripAiStatusFilter
import com.example.gpstracker.data.model.TripDistanceFilter
import com.example.gpstracker.data.model.TripTimeOfDayFilter
import com.example.gpstracker.ui.GpsViewModel
import com.example.gpstracker.ui.components.GpsIcons
import com.example.gpstracker.ui.components.GpsTopBar
import com.example.gpstracker.ui.theme.BorderOutline
import com.example.gpstracker.ui.theme.PrimaryTeal
import com.example.gpstracker.ui.theme.SecondaryAccent
import com.example.gpstracker.ui.theme.SecondaryContainerLight
import com.example.gpstracker.ui.theme.StatusError
import com.example.gpstracker.ui.theme.StatusSuccess
import com.example.gpstracker.ui.theme.StatusWarning
import com.example.gpstracker.ui.theme.SurfaceCanvas
import com.example.gpstracker.ui.theme.SurfaceContainer
import com.example.gpstracker.ui.theme.SurfaceContainerHigh
import com.example.gpstracker.ui.theme.SurfaceContainerLow
import com.example.gpstracker.ui.theme.SurfaceContainerLowest
import com.example.gpstracker.ui.theme.TextPrimary
import com.example.gpstracker.ui.theme.TextSecondary
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

private const val OSM_STYLE_JSON = """
{
  "version": 8,
  "sources": {
    "osm": {
      "type": "raster",
      "tiles": [
        "https://tile.openstreetmap.de/{z}/{x}/{y}.png",
        "https://a.tile.openstreetmap.fr/hot/{z}/{x}/{y}.png",
        "https://b.tile.openstreetmap.fr/hot/{z}/{x}/{y}.png"
      ],
      "tileSize": 256,
      "attribution": "© OpenStreetMap Contributors"
    }
  },
  "layers": [
    {
      "id": "osm-tiles",
      "type": "raster",
      "source": "osm",
      "minzoom": 0,
      "maxzoom": 20
    }
  ]
}
"""

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: GpsViewModel,
    onNavigateToMap: () -> Unit = {}
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val historyState by viewModel.historyUiState.collectAsState()
    val filterCriteria by viewModel.filterCriteria.collectAsState()
    val availableDates by viewModel.availableDateOptions.collectAsState()
    val selectedTrip by viewModel.selectedTrip.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.ensureHistoryLoaded(context)
    }

    Scaffold(
        topBar = {
            GpsTopBar(
                uiState = uiState,
                onRefreshClick = {
                    viewModel.loadHistory(context, forceRemote = true)
                    Toast.makeText(context, "Đang đồng bộ toàn bộ lịch sử GPS...", Toast.LENGTH_SHORT).show()
                }
            )
        },
        containerColor = SurfaceCanvas
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(SurfaceCanvas)
        ) {
            // Nếu người dùng đang chọn 1 chuyến đi, hiển thị màn hình Chi tiết hành trình
            if (selectedTrip != null) {
                TripDetailView(
                    trip = selectedTrip!!,
                    onBackClick = { viewModel.selectTrip(null) }
                )
            } else {
                // Màn hình chính: Danh sách lịch sử hành trình toàn bộ
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header Section: Title & Dynamic Badge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Lịch sử hành trình",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = "Nhật ký mọi chuyến đi của thiết bị GPS",
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                        }

                        val badgeText = when (val s = historyState) {
                            is HistoryUiState.Success -> "${s.totalTrips} chuyến"
                            else -> "Tất cả tuyến"
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9999.dp))
                                .background(SecondaryContainerLight)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = badgeText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryTeal
                            )
                        }
                    }

                    // HÀNG LỌC 1: Danh sách ngày động (trích xuất từ dữ liệu thực tế)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "LỌC THEO NGÀY",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextSecondary,
                            letterSpacing = 0.5.sp
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableDates.forEach { option ->
                                val isSelected = when {
                                    option.id == "ALL" -> filterCriteria.selectedDate == null && filterCriteria.customStartMillis == null
                                    option.id == "CUSTOM" -> filterCriteria.customStartMillis != null
                                    else -> filterCriteria.selectedDate == option.dateString
                                }

                                Surface(
                                    modifier = Modifier.clickable {
                                        if (option.id == "CUSTOM") {
                                            showCustomDatePicker(context) { startMillis, endMillis ->
                                                viewModel.setCustomDateRange(startMillis, endMillis)
                                            }
                                        } else {
                                            viewModel.setDateFilterOption(option)
                                        }
                                    },
                                    shape = RoundedCornerShape(9999.dp),
                                    color = if (isSelected) PrimaryTeal else SurfaceContainerLowest,
                                    border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        if (option.id == "CUSTOM") {
                                            Icon(
                                                imageVector = Icons.Default.DateRange,
                                                contentDescription = null,
                                                tint = if (isSelected) Color.White else PrimaryTeal,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        Text(
                                            text = option.label,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) Color.White else TextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // HÀNG LỌC 2: Tiêu chí lọc mở rộng (Cự ly, Đánh giá AI, Khung giờ)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "BỘ LỌC CHI TIẾT",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextSecondary,
                                letterSpacing = 0.5.sp
                            )

                            // Nút xóa toàn bộ lọc khi có bộ lọc đang kích hoạt
                            val isAnyFilterActive = filterCriteria.selectedDate != null ||
                                    filterCriteria.customStartMillis != null ||
                                    filterCriteria.distanceFilter != TripDistanceFilter.ALL ||
                                    filterCriteria.aiStatusFilter != TripAiStatusFilter.ALL ||
                                    filterCriteria.timeOfDayFilter != TripTimeOfDayFilter.ALL

                            if (isAnyFilterActive) {
                                Text(
                                    text = "Xóa bộ lọc",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusError,
                                    modifier = Modifier.clickable { viewModel.resetFilters() }
                                )
                            }
                        }

                        // Scrollable chip bar for secondary filters
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Filter: Đánh giá AI
                            TripAiStatusFilter.entries.forEach { aiFilter ->
                                val isSelected = filterCriteria.aiStatusFilter == aiFilter
                                Surface(
                                    modifier = Modifier.clickable { viewModel.setAiStatusFilter(aiFilter) },
                                    shape = RoundedCornerShape(9999.dp),
                                    color = if (isSelected) SecondaryAccent else SurfaceContainerLowest,
                                    border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
                                ) {
                                    Text(
                                        text = aiFilter.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) Color.White else TextPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            // Filter: Cự ly
                            TripDistanceFilter.entries.forEach { distFilter ->
                                val isSelected = filterCriteria.distanceFilter == distFilter
                                Surface(
                                    modifier = Modifier.clickable { viewModel.setDistanceFilter(distFilter) },
                                    shape = RoundedCornerShape(9999.dp),
                                    color = if (isSelected) PrimaryTeal else SurfaceContainerLowest,
                                    border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
                                ) {
                                    Text(
                                        text = distFilter.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) Color.White else TextPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            // Filter: Khung giờ
                            TripTimeOfDayFilter.entries.forEach { timeFilter ->
                                val isSelected = filterCriteria.timeOfDayFilter == timeFilter
                                Surface(
                                    modifier = Modifier.clickable { viewModel.setTimeOfDayFilter(timeFilter) },
                                    shape = RoundedCornerShape(9999.dp),
                                    color = if (isSelected) PrimaryTeal else SurfaceContainerLowest,
                                    border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
                                ) {
                                    Text(
                                        text = timeFilter.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) Color.White else TextPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Nội dung theo trạng thái (Loading, Success, Empty, Error)
                    when (val state = historyState) {
                        is HistoryUiState.Loading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(240.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = PrimaryTeal)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Đang đồng bộ và phân đoạn chuyến đi thực tế...",
                                        fontSize = 13.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        is HistoryUiState.Error -> {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Không thể tải lịch sử hành trình",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = state.message,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = { viewModel.loadHistory(context, forceRemote = true) },
                                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(text = "Thử lại", fontSize = 13.sp)
                                    }
                                }
                            }
                        }

                        is HistoryUiState.Empty -> {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = SurfaceContainerLowest,
                                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = TextSecondary,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "Không tìm thấy chuyến đi nào",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = TextPrimary
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = state.message,
                                        fontSize = 12.sp,
                                        color = TextSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Button(
                                        onClick = { viewModel.resetFilters() },
                                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(text = "Xem tất cả lịch sử", fontSize = 13.sp)
                                    }
                                }
                            }
                        }

                        is HistoryUiState.Success -> {
                            // Thẻ Thống kê tổng hợp (tính từ toàn bộ chuyến đi được lọc)
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = SurfaceContainerLowest,
                                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
                                shadowElevation = 1.dp
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val filterLabel = filterCriteria.selectedDate ?: "TẤT CẢ LỊCH SỬ"
                                        Text(
                                            text = "THỐNG KÊ TỔNG HỢP ($filterLabel)",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextSecondary,
                                            letterSpacing = 0.5.sp
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(9999.dp))
                                                .background(StatusSuccess.copy(alpha = 0.12f))
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "• ${state.trips.size} chuyến hợp lệ",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = StatusSuccess
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(14.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(text = "Tổng quãng đường", fontSize = 11.sp, color = TextSecondary)
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Row(verticalAlignment = Alignment.Bottom) {
                                                Text(text = "${state.totalDistanceKm}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(text = "km", fontSize = 12.sp, color = TextSecondary, modifier = Modifier.padding(bottom = 2.dp))
                                            }
                                        }

                                        Column {
                                            Text(text = "Chuyến đi", fontSize = 11.sp, color = TextSecondary)
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Row(verticalAlignment = Alignment.Bottom) {
                                                Text(text = "${state.totalTrips}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(text = "chuyến", fontSize = 12.sp, color = TextSecondary, modifier = Modifier.padding(bottom = 2.dp))
                                            }
                                        }

                                        Column {
                                            Text(text = "Thời gian di chuyển", fontSize = 11.sp, color = TextSecondary)
                                            Spacer(modifier = Modifier.height(2.dp))
                                            val hours = state.totalDurationMinutes / 60
                                            val mins = state.totalDurationMinutes % 60
                                            val timeStr = if (hours > 0) "${hours}h ${mins}p" else "${mins}p"
                                            Text(text = timeStr, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal)
                                        }
                                    }
                                }
                            }

                            // Danh sách các chuyến đi (Newest first)
                            Text(
                                text = "DANH SÁCH HÀNH TRÌNH THỰC TẾ (${state.trips.size})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextSecondary,
                                letterSpacing = 0.5.sp
                            )

                            state.trips.forEachIndexed { index, trip ->
                                RealTripCard(
                                    tripIndex = state.trips.size - index,
                                    trip = trip,
                                    onClick = { viewModel.selectTrip(trip) }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

/**
 * Thẻ hiển thị một chuyến đi thật với các thông số tính toán từ GPS
 */
@Composable
fun RealTripCard(
    tripIndex: Int,
    trip: GpsTrip,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Mốc thời gian & Badge nguồn/thời lượng
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val datePrefix = if (trip.dateFormatted.isNotBlank()) "${trip.dateFormatted} • " else ""
                    Text(
                        text = "$datePrefix${trip.startTimeFormatted}  →  ${trip.endTimeFormatted}",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = trip.tripName ?: "Chuyến đi #$tripIndex",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }

                // AI Status Badge & Duration Badge
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9999.dp))
                            .background(SecondaryContainerLight)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${trip.durationMinutes}p • ${trip.activityLabel}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryTeal
                        )
                    }

                    // Badge đánh giá AI nếu có
                    if (trip.aiStatus != null) {
                        val (aiBg, aiColor, aiLabel) = when (trip.aiStatus) {
                            "ANOMALOUS" -> Triple(StatusError.copy(alpha = 0.12f), StatusError, "⚠ Bất thường")
                            "INSUFFICIENT_DATA" -> Triple(SurfaceContainerHigh, TextSecondary, "? Chưa đủ dữ liệu")
                            else -> Triple(StatusSuccess.copy(alpha = 0.12f), StatusSuccess, "✓ Bình thường")
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9999.dp))
                                .background(aiBg)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = aiLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = aiColor
                            )
                        }
                    }
                }
            }

            // Điểm xuất phát -> Đích đến (Được giải mã linh động)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = SurfaceContainerLow
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val originLabel = trip.startLocationName.ifBlank {
                        String.format(Locale.US, "%.5f, %.5f", trip.startPoint.latitude, trip.startPoint.longitude)
                    }

                    val destLabel = trip.endLocationName.ifBlank {
                        String.format(Locale.US, "%.5f, %.5f", trip.endPoint.latitude, trip.endPoint.longitude)
                    }

                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(PrimaryTeal))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = originLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(text = " → ", fontSize = 11.sp, color = TextSecondary)
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(StatusError))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = destLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }

            // 4 Grid Metrics từ dữ liệu thật
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = SurfaceContainerLow
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(text = "Quãng đường", fontSize = 10.sp, color = TextSecondary)
                        Text(text = "${trip.distanceKm} km", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                    Column {
                        Text(text = "Thời lượng", fontSize = 10.sp, color = TextSecondary)
                        Text(text = "${trip.durationMinutes} phút", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                    Column {
                        Text(text = "Vận tốc TB", fontSize = 10.sp, color = TextSecondary)
                        Text(text = "${trip.avgSpeedKmH} km/h", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                    Column {
                        Text(text = "MAX", fontSize = 10.sp, color = TextSecondary)
                        Text(text = "${trip.maxSpeedKmH} km/h", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal)
                    }
                }
            }

            // Footer với số lần dừng đỗ & nguồn dữ liệu
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val sourceTag = if (trip.isSimulated) "Mô phỏng GPX" else "Thiết bị thật"
                val stopInfo = if (trip.stopCount > 0) "• ${trip.stopCount} lần dừng" else ""

                Text(
                    text = "$sourceTag $stopInfo • ${trip.points.size} điểm GPS",
                    fontSize = 11.sp,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "Chi tiết", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal)
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Detail",
                        tint = PrimaryTeal,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

/**
 * Màn hình xem Chi tiết hành trình với bản đồ OpenStreetMap & Polyline thật
 */
@Composable
fun TripDetailView(
    trip: GpsTrip,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    remember {
        MapLibre.getInstance(context)
    }

    var maplibreMapInstance by remember { mutableStateOf<MapLibreMap?>(null) }

    // Khi map sẵn sàng, vẽ polyline, marker điểm bắt đầu, kết thúc và các điểm dừng
    LaunchedEffect(maplibreMapInstance, trip) {
        val map = maplibreMapInstance ?: return@LaunchedEffect
        val points = trip.points
        if (points.isEmpty()) return@LaunchedEffect

        map.clear()

        // 1. Vẽ Polyline nối các điểm theo thứ tự thời gian
        val latLngList = points.map { LatLng(it.latitude, it.longitude) }
        val polyline = PolylineOptions()
            .addAll(latLngList)
            .color(android.graphics.Color.parseColor("#008080")) // Màu Teal
            .width(5f)
        map.addPolyline(polyline)

        // 2. Thêm Marker điểm xuất phát
        val startPt = points.first()
        val startTitle = "Xuất phát: ${trip.startLocationName.ifBlank { "Điểm đầu" }}"
        map.addMarker(
            MarkerOptions()
                .position(LatLng(startPt.latitude, startPt.longitude))
                .title(startTitle)
                .snippet("Thời gian: ${startPt.formattedTime}")
        )

        // 3. Thêm Marker điểm kết thúc
        val endPt = points.last()
        val endTitle = "Đích đến: ${trip.endLocationName.ifBlank { "Điểm cuối" }}"
        map.addMarker(
            MarkerOptions()
                .position(LatLng(endPt.latitude, endPt.longitude))
                .title(endTitle)
                .snippet("Thời gian: ${endPt.formattedTime}")
        )

        // 4. Thêm Marker các điểm dừng đỗ nếu có
        for (stop in trip.stopPoints) {
            map.addMarker(
                MarkerOptions()
                    .position(LatLng(stop.latitude, stop.longitude))
                    .title("Điểm dừng: ${stop.label}")
                    .snippet("Bắt đầu lúc ${stop.formattedTime}")
            )
        }

        // 5. Camera bao trọn toàn bộ hành trình
        if (latLngList.size >= 2) {
            val builder = LatLngBounds.Builder()
            latLngList.forEach { builder.include(it) }
            val bounds = builder.build()
            map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 120), 800)
        } else {
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(latLngList.first(), 16.0), 800)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceCanvas)
    ) {
        // Top Bar của màn hình chi tiết
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = SurfaceContainerLowest,
            shadowElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Quay lại",
                        tint = PrimaryTeal
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = trip.tripName ?: "Chi tiết lộ trình di chuyển",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${trip.dateFormatted}  •  ${trip.startTimeFormatted} - ${trip.endTimeFormatted}  •  ${trip.points.size} điểm GPS",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }
            }
        }

        // Khung bản đồ lộ trình
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
        ) {
            val mapView = remember {
                MapView(context).apply {
                    getMapAsync { map ->
                        map.uiSettings.apply {
                            isZoomGesturesEnabled = true
                            isScrollGesturesEnabled = true
                            isRotateGesturesEnabled = true
                            isTiltGesturesEnabled = true
                        }
                        map.setStyle(Style.Builder().fromJson(OSM_STYLE_JSON)) {
                            maplibreMapInstance = map
                        }
                    }
                }
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> mapView.onStart()
                        Lifecycle.Event.ON_RESUME -> mapView.onResume()
                        Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                        Lifecycle.Event.ON_STOP -> mapView.onStop()
                        Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                        else -> {}
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    mapView.onDestroy()
                }
            }

            AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

            // Cột nút điều khiển zoom
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    modifier = Modifier.size(36.dp).clickable { maplibreMapInstance?.animateCamera(CameraUpdateFactory.zoomIn(), 200) },
                    shape = RoundedCornerShape(8.dp),
                    color = SurfaceContainerLowest.copy(alpha = 0.95f),
                    shadowElevation = 2.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = "+", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                }

                Surface(
                    modifier = Modifier.size(36.dp).clickable { maplibreMapInstance?.animateCamera(CameraUpdateFactory.zoomOut(), 200) },
                    shape = RoundedCornerShape(8.dp),
                    color = SurfaceContainerLowest.copy(alpha = 0.95f),
                    shadowElevation = 2.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = "−", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                }
            }
        }

        // Bảng số liệu & Đánh giá AI & Danh sách điểm GPS
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Thẻ tóm tắt thông số chuyến đi
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = SurfaceContainerLowest,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "THÔNG SỐ HÀNH TRÌNH THỰC TẾ",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextSecondary,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(text = "Quãng đường", fontSize = 10.sp, color = TextSecondary)
                            Text(text = "${trip.distanceKm} km", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                        Column {
                            Text(text = "Thời lượng", fontSize = 10.sp, color = TextSecondary)
                            Text(text = "${trip.durationMinutes} phút", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                        Column {
                            Text(text = "Vận tốc TB", fontSize = 10.sp, color = TextSecondary)
                            Text(text = "${trip.avgSpeedKmH} km/h", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                        Column {
                            Text(text = "Vận tốc MAX", fontSize = 10.sp, color = TextSecondary)
                            Text(text = "${trip.maxSpeedKmH} km/h", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal)
                        }
                    }

                    if (trip.stopCount > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Dừng đỗ: ${trip.stopCount} lần • Tổng thời gian dừng: ${trip.stopDurationMinutes} phút",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Thẻ kết quả phân tích AI (nếu có)
            if (trip.aiStatus != null) {
                val (aiBg, aiColor, aiTitle) = when (trip.aiStatus) {
                    "ANOMALOUS" -> Triple(StatusError.copy(alpha = 0.08f), StatusError, "Hành trình có dấu hiệu bất thường")
                    "INSUFFICIENT_DATA" -> Triple(SurfaceContainerHigh, TextSecondary, "Chưa đủ dữ liệu đánh giá")
                    else -> Triple(StatusSuccess.copy(alpha = 0.08f), StatusSuccess, "Hành trình di chuyển bình thường")
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = aiBg,
                    border = androidx.compose.foundation.BorderStroke(1.dp, aiColor.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ĐÁNH GIÁ AI & HÀNH VI",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = aiColor,
                                letterSpacing = 0.5.sp
                            )
                            if (trip.anomalyScore != null) {
                                Text(
                                    text = "Điểm dị biệt: ${String.format(Locale.US, "%.2f", trip.anomalyScore)}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = aiColor
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = aiTitle,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )

                        if (trip.aiReasons.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            trip.aiReasons.forEach { reason ->
                                Row(modifier = Modifier.padding(vertical = 1.dp)) {
                                    Text(text = "• ", fontSize = 11.sp, color = aiColor)
                                    Text(text = reason, fontSize = 11.sp, color = TextPrimary)
                                }
                            }
                        }
                    }
                }
            }

            // Danh sách các điểm GPS cấu thành chuyến đi
            Text(
                text = "CÁC ĐIỂM GPS THEO THỨ TỰ THỜI GIAN (${trip.points.size} ĐIỂM)",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = TextSecondary,
                letterSpacing = 0.5.sp
            )

            trip.points.forEachIndexed { idx, point ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = SurfaceContainerLowest,
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "#${idx + 1}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryTeal,
                                modifier = Modifier.width(32.dp)
                            )
                            Column {
                                Text(
                                    text = point.formattedTime,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = String.format(Locale.US, "%.6f, %.6f", point.latitude, point.longitude),
                                    fontSize = 10.sp,
                                    color = TextSecondary
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${point.speed} km/h",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${point.satellites} sat",
                                fontSize = 10.sp,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Hiển thị DatePickerDialog chọn ngày tùy chọn theo múi giờ Việt Nam
 */
private fun showCustomDatePicker(
    context: android.content.Context,
    onDateSelected: (startMillis: Long, endMillis: Long) -> Unit
) {
    val vnTimeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
    val cal = Calendar.getInstance(vnTimeZone)

    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            val startCal = Calendar.getInstance(vnTimeZone).apply {
                set(year, month, dayOfMonth, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val endCal = Calendar.getInstance(vnTimeZone).apply {
                set(year, month, dayOfMonth, 23, 59, 59)
                set(Calendar.MILLISECOND, 999)
            }
            onDateSelected(startCal.timeInMillis, endCal.timeInMillis)
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH)
    ).show()
}
