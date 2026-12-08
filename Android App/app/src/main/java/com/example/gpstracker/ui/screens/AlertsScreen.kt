package com.example.gpstracker.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import com.example.gpstracker.data.model.AiBaselineProfile
import com.example.gpstracker.data.model.TripDisplayPointDto
import com.example.gpstracker.data.model.AiUiState
import com.example.gpstracker.data.model.AnomalyPointDto
import com.example.gpstracker.data.model.AlertConfig
import com.example.gpstracker.data.model.AlertItem
import com.example.gpstracker.data.model.AlertUiState
import com.example.gpstracker.data.model.GeofenceItem
import com.example.gpstracker.data.model.GpsData
import com.example.gpstracker.data.model.GpsUiState
import com.example.gpstracker.data.model.TripAnomalyItem
import com.example.gpstracker.ui.AlertViewModel
import com.example.gpstracker.ui.GpsViewModel
import com.example.gpstracker.ui.components.GpsIcons
import com.example.gpstracker.ui.components.GpsTopBar
import com.example.gpstracker.ui.theme.BorderOutline
import com.example.gpstracker.ui.theme.PrimaryTeal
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
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsScreen(
    gpsViewModel: GpsViewModel,
    alertViewModel: AlertViewModel
) {
    val context = LocalContext.current
    val gpsUiState by gpsViewModel.uiState.collectAsState()
    val alertUiState by alertViewModel.uiState.collectAsState()
    androidx.compose.runtime.LaunchedEffect(alertViewModel) {
        while (true) {
            alertViewModel.loadData(isSilent = true)
            kotlinx.coroutines.delay(20_000)
        }
    }
    val alertConfig by alertViewModel.config.collectAsState()
    val aiUiState by alertViewModel.aiUiState.collectAsState()
    val baselineProfile by alertViewModel.baselineProfile.collectAsState()
    val aiFilter by alertViewModel.aiFilter.collectAsState()

    var currentTab by remember { mutableIntStateOf(0) } // 0 = Theo luật, 1 = AI Hành trình
    var selectedFilterIndex by remember { mutableIntStateOf(0) }
    var showGeofenceDialog by remember { mutableStateOf(false) }
    var showAddFenceDialog by remember { mutableStateOf(false) }
    var showConfigDialog by remember { mutableStateOf(false) }
    var showConfirmClearDialog by remember { mutableStateOf(false) }
    var selectedAnomalyPoints by remember { mutableStateOf<List<AnomalyPointDto>?>(null) }
    var selectedTripForDetail by remember { mutableStateOf<TripAnomalyItem?>(null) }

    // Dữ liệu GPS hiện tại (dùng để gán vị trí nhanh cho Geofence)
    val currentGpsData = (gpsUiState as? GpsUiState.Success)?.data

    Scaffold(
        topBar = {
            GpsTopBar(
                uiState = gpsUiState,
                onRefreshClick = {
                    gpsViewModel.fetchGpsData()
                    alertViewModel.loadData(isSilent = true)
                    Toast.makeText(context, "Đang làm mới dữ liệu và kiểm tra cảnh báo...", Toast.LENGTH_SHORT).show()
                }
            )
        },
        containerColor = SurfaceCanvas
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(SurfaceCanvas)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header: Title & Trạng thái hệ thống
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(SecondaryContainerLight),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Cảnh báo",
                            tint = PrimaryTeal,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Hệ thống Cảnh báo theo dữ liệu nhập vào",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Giám sát Geofence, Quá tốc độ, Mất tín hiệu",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9999.dp))
                        .background(StatusSuccess.copy(alpha = 0.15f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (currentTab == 0) "Đang giám sát" else "Mô hình AI: Sẵn sàng",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = StatusSuccess
                    )
                }
            }

            // Thanh Chuyển Chế độ: Cảnh báo theo luật vs AI Hành trình
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceContainerHigh)
                    .padding(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (currentTab == 0) PrimaryTeal else Color.Transparent)
                        .clickable { currentTab = 0 }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Cảnh báo theo dữ liệu",
                        fontSize = 12.sp,
                        fontWeight = if (currentTab == 0) FontWeight.Bold else FontWeight.Medium,
                        color = if (currentTab == 0) Color.White else TextSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (currentTab == 1) PrimaryTeal else Color.Transparent)
                        .clickable { currentTab = 1 }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Phân tích AI",
                            fontSize = 12.sp,
                            fontWeight = if (currentTab == 1) FontWeight.Bold else FontWeight.Medium,
                            color = if (currentTab == 1) Color.White else TextSecondary
                        )
                    }
                }
            }

            if (currentTab == 0) {
                // =========================================================
                // CHẾ ĐỘ 1: CẢNH BÁO THEO LUẬT (GEOFENCE, QUÁ TỐC ĐỘ, MẤT TÍN HIỆU)
                // =========================================================
                when (val state = alertUiState) {
                is AlertUiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = PrimaryTeal, modifier = Modifier.size(32.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Đang tải dữ liệu cảnh báo...", fontSize = 12.sp, color = TextSecondary)
                        }
                    }
                }

                is AlertUiState.Error -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(12.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                is AlertUiState.Success -> {
                    val alerts = state.alerts
                    val geofences = state.geofences

                    // 1. 3 Card Thống kê Thật
                    val highCount = alerts.count { it.severity.equals("HIGH", ignoreCase = true) }
                    val activeFenceCount = geofences.count { it.enabled }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatTile(
                            modifier = Modifier.weight(1f),
                            label = "Tổng cảnh báo",
                            value = "${alerts.size}",
                            unit = "lần",
                            note = "Ghi nhận thật",
                            valueColor = TextPrimary
                        )
                        StatTile(
                            modifier = Modifier.weight(1f),
                            label = "Mức độ Cao",
                            value = "$highCount",
                            unit = "sự cố",
                            note = "Vượt ngưỡng/Rời vùng",
                            valueColor = if (highCount > 0) StatusError else StatusSuccess
                        )
                        StatTile(
                            modifier = Modifier.weight(1f),
                            label = "Vùng an toàn",
                            value = "$activeFenceCount/${geofences.size}",
                            unit = "vùng",
                            note = "Đang kích hoạt",
                            valueColor = PrimaryTeal
                        )
                    }

                    // 2. Hàng Nút Quản lý & Cấu hình nhanh
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showGeofenceDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryTeal)
                        ) {
                            Icon(Icons.Default.Place, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Vùng an toàn", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }

                        OutlinedButton(
                            onClick = { showConfigDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cài đặt ngưỡng", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }

                        if (alerts.isNotEmpty()) {
                            IconButton(
                                onClick = { showConfirmClearDialog = true },
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(StatusError.copy(alpha = 0.1f))
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Xóa tất cả",
                                    tint = StatusError,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // 3. Khuyến nghị theo luật
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = SurfaceContainerLow,
                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = PrimaryTeal,
                                modifier = Modifier.size(18.dp).padding(top = 1.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Hệ thống tự động phát hiện vi phạm dựa trên GPS thật: Tốc độ tối đa ${state.config.overspeedThresholdKmH.toInt()} km/h, Cảnh báo mất tín hiệu sau ${state.config.maxSignalAgeMinutes} phút.",
                                fontSize = 12.sp,
                                color = TextPrimary,
                                lineHeight = 17.sp
                            )
                        }
                    }

                    // 4. Filter Chips
                    val filters = listOf(
                        "Tất cả" to alerts.size,
                        "Mức độ Cao" to highCount,
                        "Vùng an toàn" to alerts.count { it.type.startsWith("GEOFENCE") },
                        "Quá tốc độ" to alerts.count { it.type == "OVERSPEED" },
                        "Mất tín hiệu" to alerts.count { it.type == "SIGNAL_LOST" }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        filters.forEachIndexed { index, (label, count) ->
                            val isSelected = selectedFilterIndex == index
                            Surface(
                                modifier = Modifier.clickable { selectedFilterIndex = index },
                                shape = RoundedCornerShape(9999.dp),
                                color = if (isSelected) PrimaryTeal else SurfaceContainerLowest,
                                border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else TextPrimary
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(9999.dp))
                                            .background(if (isSelected) Color.White.copy(alpha = 0.25f) else SurfaceContainerHigh)
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "$count",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) Color.White else TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. Danh sách Cảnh báo đã lọc
                    val filteredAlerts = alerts.filter { alert ->
                        when (selectedFilterIndex) {
                            1 -> alert.severity.equals("HIGH", ignoreCase = true)
                            2 -> alert.type.startsWith("GEOFENCE")
                            3 -> alert.type == "OVERSPEED"
                            4 -> alert.type == "SIGNAL_LOST"
                            else -> true
                        }
                    }

                    if (filteredAlerts.isEmpty()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = SurfaceContainerLowest,
                            border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(StatusSuccess.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = StatusSuccess,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Chưa có cảnh báo nào",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Phương tiện đang hoạt động trong ngưỡng an toàn bình thường.",
                                    fontSize = 12.sp,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        filteredAlerts.forEach { alert ->
                            RuleAlertCard(
                                alert = alert,
                                onRead = { alert.id?.let { id -> alertViewModel.acknowledge(id) { ok ->
                                    if (!ok) android.widget.Toast.makeText(context, "Chưa xác nhận được, vui lòng thử lại.", android.widget.Toast.LENGTH_SHORT).show()
                                } } },
                                onDelete = {
                                    alert.id?.let { alertViewModel.deleteAlert(it) }
                                }
                            )
                        }
                    }
                }
            }
            } else {
                // =========================================================
                // CHẾ ĐỘ 2: PHÂN TÍCH AI HÀNH TRÌNH BẤT THƯỜNG (ISOLATION FOREST)
                // =========================================================
                AiAnomaliesSection(
                    aiUiState = aiUiState,
                    baseline = baselineProfile,
                    currentFilter = aiFilter,
                    onFilterChange = { alertViewModel.setAiFilter(it) },
                    onTriggerScan = {
                        alertViewModel.loadAiAnomalies(triggerScan = true)
                    },
                    onViewAnomalyPoints = { points ->
                        selectedAnomalyPoints = points
                    },
                    onViewTripDetail = { trip ->
                        selectedTripForDetail = trip
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // ==========================================
    // DIALOGS: VÙNG AN TOÀN & CẤU HÌNH NGƯỠNG
    // ==========================================

    // 1. Dialog Quản lý Vùng an toàn (Geofence Manager)
    if (showGeofenceDialog) {
        val currentFences = (alertUiState as? AlertUiState.Success)?.geofences ?: emptyList()

        AlertDialog(
            onDismissRequest = { showGeofenceDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Vùng an toàn (Geofence)", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    IconButton(
                        onClick = {
                            showGeofenceDialog = false
                            showAddFenceDialog = true
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Thêm vùng", tint = PrimaryTeal)
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (currentFences.isEmpty()) {
                        Text(
                            text = "Chưa thiết lập vùng an toàn nào. Bấm nút '+' góc trên để thêm vùng.",
                            fontSize = 12.sp,
                            color = TextSecondary
                        )
                    } else {
                        currentFences.forEach { fence ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = SurfaceContainerLow,
                                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = fence.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                        Text(
                                            text = "Tâm: ${"%.4f".format(fence.lat)}, ${"%.4f".format(fence.lng)}",
                                            fontSize = 11.sp,
                                            color = TextSecondary
                                        )
                                        Text(
                                            text = "Bán kính: ${fence.radius.toInt()} mét",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = PrimaryTeal
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Switch(
                                            checked = fence.enabled,
                                            onCheckedChange = { isChecked ->
                                                fence.id?.let { alertViewModel.toggleGeofence(it, isChecked) }
                                            },
                                            colors = SwitchDefaults.colors(checkedThumbColor = PrimaryTeal)
                                        )
                                        IconButton(
                                            onClick = {
                                                fence.id?.let { alertViewModel.deleteGeofence(it) }
                                            }
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Xóa", tint = StatusError, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showGeofenceDialog = false
                        showAddFenceDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Thêm vùng mới")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGeofenceDialog = false }) {
                    Text("Đóng")
                }
            }
        )
    }

    // 2. Dialog Thêm Vùng An Toàn Mới
    if (showAddFenceDialog) {
        var fenceName by remember { mutableStateOf("Vùng an toàn mới") }
        var fenceLat by remember { mutableStateOf(currentGpsData?.latitude ?: "20.2445") }
        var fenceLng by remember { mutableStateOf(currentGpsData?.longitude ?: "105.9853") }
        var fenceRadius by remember { mutableDoubleStateOf(200.0) }

        AlertDialog(
            onDismissRequest = { showAddFenceDialog = false },
            title = {
                Text("Tạo Vùng An Toàn Mới", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = fenceName,
                        onValueChange = { fenceName = it },
                        label = { Text("Tên khu vực") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = fenceLat,
                            onValueChange = { fenceLat = it },
                            label = { Text("Vĩ độ (Lat)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = fenceLng,
                            onValueChange = { fenceLng = it },
                            label = { Text("Kinh độ (Lng)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Nút lấy tọa độ hiện tại của xe
                    currentGpsData?.let { gps ->
                        OutlinedButton(
                            onClick = {
                                fenceLat = gps.latitude
                                fenceLng = gps.longitude
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Place, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Dùng vị trí GPS hiện tại của xe", fontSize = 11.sp)
                        }
                    }

                    Text("Bán kính vùng an toàn: ${fenceRadius.toInt()} mét", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(100.0, 200.0, 500.0, 1000.0).forEach { r ->
                            val isSel = fenceRadius == r
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { fenceRadius = r },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSel) PrimaryTeal else SurfaceContainerLow,
                                border = if (isSel) null else androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
                            ) {
                                Text(
                                    text = "${r.toInt()}m",
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSel) Color.White else TextPrimary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val latVal = fenceLat.toDoubleOrNull()
                        val lngVal = fenceLng.toDoubleOrNull()
                        if (latVal != null && lngVal != null && fenceName.isNotBlank()) {
                            alertViewModel.saveGeofence(
                                name = fenceName.trim(),
                                lat = latVal,
                                lng = lngVal,
                                radius = fenceRadius,
                                onDone = { ok, msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    if (ok) showAddFenceDialog = false
                                }
                            )
                        } else {
                            Toast.makeText(context, "Vui lòng nhập tọa độ hợp lệ", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
                ) {
                    Text("Lưu vùng")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddFenceDialog = false }) {
                    Text("Hủy")
                }
            }
        )
    }

    // 3. Dialog Cài đặt Ngưỡng Cảnh báo (Alert Config)
    if (showConfigDialog) {
        var speedLimit by remember { mutableDoubleStateOf(alertConfig.overspeedThresholdKmH) }
        var signalTimeoutMin by remember { mutableIntStateOf(alertConfig.maxSignalAgeMinutes) }

        AlertDialog(
            onDismissRequest = { showConfigDialog = false },
            title = {
                Text("Cấu hình Ngưỡng Cảnh báo", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "1. Ngưỡng cảnh báo quá tốc độ (${speedLimit.toInt()} km/h):",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(40.0, 50.0, 60.0, 80.0).forEach { s ->
                            val isSel = speedLimit == s
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { speedLimit = s },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSel) PrimaryTeal else SurfaceContainerLow,
                                border = if (isSel) null else androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
                            ) {
                                Text(
                                    text = "${s.toInt()}",
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSel) Color.White else TextPrimary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "2. Ngưỡng cảnh báo mất tín hiệu GPS ($signalTimeoutMin phút không bản ghi mới):",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(5, 10, 15, 30).forEach { min ->
                            val isSel = signalTimeoutMin == min
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { signalTimeoutMin = min },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSel) PrimaryTeal else SurfaceContainerLow,
                                border = if (isSel) null else androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
                            ) {
                                Text(
                                    text = "${min}p",
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSel) Color.White else TextPrimary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val newCfg = AlertConfig(
                            overspeedThresholdKmH = speedLimit,
                            maxSignalAgeMinutes = signalTimeoutMin
                        )
                        alertViewModel.updateConfig(newCfg)
                        showConfigDialog = false
                        Toast.makeText(context, "Đã lưu cài đặt ngưỡng cảnh báo", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
                ) {
                    Text("Lưu cấu hình")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfigDialog = false }) {
                    Text("Hủy")
                }
            }
        )
    }

    // 4. Dialog Xác nhận Xóa tất cả cảnh báo
    if (showConfirmClearDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmClearDialog = false },
            title = { Text("Xác nhận xóa lịch sử") },
            text = { Text("Bạn có chắc chắn muốn xóa toàn bộ lịch sử cảnh báo của thiết bị này không?") },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmClearDialog = false
                        alertViewModel.clearAllAlerts { ok ->
                            if (ok) {
                                Toast.makeText(context, "Đã xóa toàn bộ cảnh báo", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError)
                ) {
                    Text("Xóa tất cả")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClearDialog = false }) {
                    Text("Hủy")
                }
            }
        )
    }

    // 5. Dialog Hiển thị Điểm Dị Thường Cục Bộ từ AI
    val pointsToDisplay = selectedAnomalyPoints
    if (pointsToDisplay != null) {
        AnomalyPointsDialog(
            points = pointsToDisplay,
            onDismiss = { selectedAnomalyPoints = null }
        )
    }

    // 6. Dialog Chi tiết Đánh giá Hành trình & Bản đồ
    val tripToDisplay = selectedTripForDetail
    if (tripToDisplay != null) {
        TripDetailDialog(
            trip = tripToDisplay,
            baseline = baselineProfile,
            onDismiss = { selectedTripForDetail = null }
        )
    }
}

@Composable
fun StatTile(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    unit: String,
    note: String = "",
    valueColor: Color
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = SurfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
        shadowElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = label, fontSize = 11.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(text = value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = valueColor)
                Spacer(modifier = Modifier.width(3.dp))
                Text(text = unit, fontSize = 10.sp, color = TextSecondary, modifier = Modifier.padding(bottom = 2.dp))
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = note, fontSize = 10.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun RuleAlertCard(
    alert: AlertItem,
    onRead: () -> Unit,
    onDelete: () -> Unit
) {
    val cardContext = LocalContext.current
    val severityColor = when (alert.severity.uppercase()) {
        "HIGH" -> StatusError
        "MEDIUM" -> StatusWarning
        else -> PrimaryTeal
    }

    val typeLabel = when (alert.type) {
        "LIVE_TRIP" -> "TRONG CHUYẾN ĐI"
        "GEOFENCE_EXIT" -> "RỜI VÙNG AN TOÀN"
        "GEOFENCE_ENTER" -> "ĐI VÀO VÙNG AN TOÀN"
        "OVERSPEED" -> "QUÁ TỐC ĐỘ"
        "SIGNAL_LOST" -> "MẤT TÍN HIỆU GPS"
        "GPS_JUMP" -> "BƯỚC NHẢY TỌA ĐỘ"
        else -> alert.type
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
        shadowElevation = 1.dp
    ) {
        Column {
            // Thanh màu chỉ thị mức độ trên cùng
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(severityColor)
            )

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9999.dp))
                                .background(severityColor.copy(alpha = 0.12f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = typeLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = severityColor
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = formatAlertTime(alert.createdAt),
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Xóa",
                                tint = TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                // Tiêu đề & Mô tả
                Text(
                    text = alert.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    lineHeight = 18.sp
                )
                Text(
                    text = alert.description,
                    fontSize = 12.sp,
                    color = TextSecondary,
                    lineHeight = 16.sp
                )

                // Chi tiết tọa độ / vận tốc nếu có
                if (alert.type == "LIVE_TRIP") {
                    Row {
                        TextButton(onClick = onRead, enabled = !alert.isRead) {
                            Text(if (alert.isRead) "Đã xác nhận" else "Đã xem")
                        }
                        if (alert.lat != null && alert.lng != null) {
                            TextButton(onClick = {
                                val position = "${alert.lat},${alert.lng}"
                                val uri = android.net.Uri.parse("geo:$position?q=$position")
                                try {
                                    cardContext.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri))
                                } catch (_: android.content.ActivityNotFoundException) {
                                    android.widget.Toast.makeText(cardContext, "Chưa có ứng dụng bản đồ", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }) { Text("Xem bản đồ") }
                        }
                    }
                }
                if (alert.lat != null && alert.lng != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SurfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Place, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${"%.6f".format(alert.lat)}, ${"%.6f".format(alert.lng)}",
                                    fontSize = 11.sp,
                                    color = TextPrimary
                                )
                            }
                            if (alert.speed != null && alert.speed > 0) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(GpsIcons.Speed, contentDescription = null, tint = severityColor, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "${alert.speed} km/h",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = severityColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatAlertTime(raw: String?): String {
    if (raw.isNullOrBlank()) return "Vừa xong"
    return try {
        // Hỗ trợ ISO 8601 từ MongoDB
        val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = isoFormat.parse(raw) ?: return raw
        val outFormat = SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
        }
        outFormat.format(date)
    } catch (_: Exception) {
        raw
    }
}

@Composable
private fun AiAnomaliesSection(
    aiUiState: AiUiState,
    baseline: AiBaselineProfile?,
    currentFilter: String,
    onFilterChange: (String) -> Unit,
    onTriggerScan: () -> Unit,
    onViewAnomalyPoints: (List<AnomalyPointDto>) -> Unit,
    onViewTripDetail: (TripAnomalyItem) -> Unit
) {
    val anomalies = (aiUiState as? AiUiState.Success)?.anomalies ?: emptyList()
    val anomalousCount = anomalies.count { it.status == "ANOMALOUS" || it.isAnomaly }
    val normalCount = anomalies.count { it.status == "NORMAL" && !it.isAnomaly }
    val insufficientCount = anomalies.count { it.status == "INSUFFICIENT_DATA" }
    val aiStatus = (aiUiState as? AiUiState.Success)?.aiStatus ?: "online"

    // Áp dụng bộ lọc 4 trạng thái
    val filteredAnomalies = when (currentFilter) {
        "ANOMALOUS" -> anomalies.filter { it.status == "ANOMALOUS" || it.isAnomaly }
        "NORMAL" -> anomalies.filter { it.status == "NORMAL" && !it.isAnomaly }
        "INSUFFICIENT_DATA" -> anomalies.filter { it.status == "INSUFFICIENT_DATA" }
        else -> anomalies
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. Bảng 4 chỉ số thống kê phân loại AI
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatTile(
                modifier = Modifier.weight(1f),
                label = "Tổng chuyến",
                value = "${anomalies.size}",
                unit = "",
                note = "Đã đánh giá",
                valueColor = TextPrimary
            )
            StatTile(
                modifier = Modifier.weight(1f),
                label = "Bất thường",
                value = "$anomalousCount",
                unit = "",
                note = "Cần lưu ý",
                valueColor = if (anomalousCount > 0) StatusError else TextSecondary
            )
            StatTile(
                modifier = Modifier.weight(1f),
                label = "Bình thường",
                value = "$normalCount",
                unit = "",
                note = "Đúng chuẩn",
                valueColor = StatusSuccess
            )
            StatTile(
                modifier = Modifier.weight(1f),
                label = "Thiếu data",
                value = "$insufficientCount",
                unit = "",
                note = "GPS yếu",
                valueColor = if (insufficientCount > 0) StatusWarning else TextSecondary
            )
        }

        // 2. Thẻ "Hồ sơ hành vi chuẩn" (Baseline Normal Profile)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = SurfaceContainerLowest,
            border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.35f)),
            shadowElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(PrimaryTeal.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = PrimaryTeal,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Hồ sơ hành trình chuẩn (Mẫu)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = baseline?.routeName ?: "Nhà ↔ Trường (Đi bộ)",
                                fontSize = 11.sp,
                                color = PrimaryTeal,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Grid thông số chuẩn
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SurfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Cự ly chuẩn", fontSize = 10.sp, color = TextSecondary)
                            Text("0.45 - 0.55 km", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Thời lượng chuẩn", fontSize = 10.sp, color = TextSecondary)
                            Text("7 - 14 phút", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Vận tốc đi bộ", fontSize = 10.sp, color = TextSecondary)
                            Text("3.5 - 5.5 km/h", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Khung giờ", fontSize = 10.sp, color = TextSecondary)
                            Text("Sáng & Chiều", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                    }
                }
            }
        }

        // 3. Thanh Bộ lọc 4 trạng thái (Tất cả, Bất thường, Bình thường, Chưa đủ dữ liệu)
        val filterOptions = listOf(
            Triple("ALL", "Tất cả", anomalies.size),
            Triple("ANOMALOUS", "Bất thường", anomalousCount),
            Triple("NORMAL", "Bình thường", normalCount),
            Triple("INSUFFICIENT_DATA", "Thiếu data", insufficientCount)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            filterOptions.forEach { (key, label, count) ->
                val isSelected = currentFilter == key
                val btnColor = when (key) {
                    "ANOMALOUS" -> if (isSelected) StatusError else StatusError.copy(alpha = 0.1f)
                    "NORMAL" -> if (isSelected) StatusSuccess else StatusSuccess.copy(alpha = 0.1f)
                    "INSUFFICIENT_DATA" -> if (isSelected) StatusWarning else StatusWarning.copy(alpha = 0.1f)
                    else -> if (isSelected) PrimaryTeal else SurfaceContainerHigh
                }
                val textColor = if (isSelected) Color.White else TextPrimary

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(btnColor)
                        .clickable { onFilterChange(key) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$label ($count)",
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = textColor
                    )
                }
            }
        }

        // 4. Nút kích hoạt Quét phân tích AI mới nhất
        Button(
            onClick = onTriggerScan,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
            enabled = aiUiState !is AiUiState.Loading
        ) {
            if (aiUiState is AiUiState.Loading) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Đang phân tích đánh giá hành trình...", fontSize = 12.sp, color = Color.White)
            } else {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Quét & Đánh giá AI mới nhất", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 5. Danh sách các chuyến đi sau khi lọc
        when (aiUiState) {
            is AiUiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxWidth().height(160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = PrimaryTeal, modifier = Modifier.size(32.dp))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Mô hình AI đang đối chiếu dữ liệu với hồ sơ chuẩn...", fontSize = 12.sp, color = TextSecondary)
                    }
                }
            }
            is AiUiState.Error -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(aiUiState.message, color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 12.sp, textAlign = TextAlign.Center)
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = onTriggerScan, shape = RoundedCornerShape(8.dp)) {
                            Text("Thử lại", fontSize = 11.sp)
                        }
                    }
                }
            }
            is AiUiState.Success, is AiUiState.Idle -> {
                if (filteredAnomalies.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = SurfaceContainerLowest,
                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Không có chuyến đi nào trong mục này", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                            Text("Hãy chọn bộ lọc 'Tất cả' hoặc bấm nút quét để cập nhật đánh giá mới nhất.", fontSize = 12.sp, color = TextSecondary, textAlign = TextAlign.Center)
                        }
                    }
                } else {
                    filteredAnomalies.forEach { item ->
                        AiTripAnomalyCard(
                            anomaly = item,
                            onViewAnomalyPoints = { onViewAnomalyPoints(item.anomalyPoints) },
                            onViewTripDetail = { onViewTripDetail(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiTripAnomalyCard(
    anomaly: TripAnomalyItem,
    onViewAnomalyPoints: () -> Unit,
    onViewTripDetail: () -> Unit
) {
    val isInsufficient = anomaly.status == "INSUFFICIENT_DATA"
    val isAnomalous = anomaly.status == "ANOMALOUS" || anomaly.isAnomaly

    val statusColor = when {
        isInsufficient -> Color(0xFF78909C)
        isAnomalous -> if (anomaly.riskLevel == "HIGH_RISK") StatusError else StatusWarning
        else -> StatusSuccess
    }

    val statusTitle = when {
        isInsufficient -> "CHƯA ĐỦ DỮ LIỆU"
        isAnomalous -> if (anomaly.riskLevel == "HIGH_RISK") "AI: RỦI RO CAO" else "AI: BẤT THƯỜNG"
        else -> "AI: BÌNH THƯỜNG"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
        shadowElevation = 1.dp
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(statusColor)
            )

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header row: Tuyến đường & Trạng thái
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = anomaly.routeSummary.ifBlank { "Lộ trình tự do" },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        if (anomaly.isSimulated) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(PrimaryTeal.copy(alpha = 0.12f))
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            ) {
                                Text("Mô phỏng", fontSize = 9.sp, color = PrimaryTeal, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9999.dp))
                            .background(statusColor.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (isAnomalous) "$statusTitle (${(anomaly.anomalyScore * 100).toInt()}%)" else statusTitle,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                    }
                }

                // Thời gian hành trình
                Text(
                    text = "Thời gian: ${formatAlertTime(anomaly.startTime)} - ${formatAlertTime(anomaly.endTime)}",
                    fontSize = 11.sp,
                    color = TextSecondary
                )

                // Bảng chỉ số vật lý thật
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SurfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Quãng đường", fontSize = 9.sp, color = TextSecondary)
                            Text("${anomaly.distanceKm} km", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Thời lượng", fontSize = 9.sp, color = TextSecondary)
                            Text("${"%.1f".format(anomaly.durationMinutes)} ph", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Tốc độ TB", fontSize = 9.sp, color = TextSecondary)
                            Text("${anomaly.avgSpeedKmH} km/h", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Tốc độ Max", fontSize = 9.sp, color = TextSecondary)
                            Text("${anomaly.maxSpeedKmH} km/h", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Dừng đỗ", fontSize = 9.sp, color = TextSecondary)
                            Text("${"%.0f".format(anomaly.stopDurationMinutes)} ph (${anomaly.stopCount}l)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                    }
                }

                // Danh sách lý do giải thích
                if (anomaly.reasons.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Đánh giá mô hình:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                        anomaly.reasons.forEach { r ->
                            Row(verticalAlignment = Alignment.Top) {
                                Text("• ", fontSize = 11.sp, color = statusColor, fontWeight = FontWeight.Bold)
                                Text(r, fontSize = 11.sp, color = TextSecondary, lineHeight = 15.sp)
                            }
                        }
                    }
                }

                // Nút Xem chi tiết & Bản đồ
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onViewTripDetail,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryTeal)
                    ) {
                        Icon(Icons.Default.Place, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Chi tiết & Bản đồ",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (anomaly.anomalyPoints.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onViewAnomalyPoints,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError)
                        ) {
                            Text(
                                text = "${anomaly.anomalyPoints.size} điểm dị biệt",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TripDetailDialog(
    trip: TripAnomalyItem,
    baseline: AiBaselineProfile?,
    onDismiss: () -> Unit
) {
    val isInsufficient = trip.status == "INSUFFICIENT_DATA"
    val isAnomalous = trip.status == "ANOMALOUS" || trip.isAnomaly
    val statusColor = when {
        isInsufficient -> Color(0xFF78909C)
        isAnomalous -> if (trip.riskLevel == "HIGH_RISK") StatusError else StatusWarning
        else -> StatusSuccess
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Đánh Giá Hành Trình",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9999.dp))
                            .background(statusColor.copy(alpha = 0.15f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = when {
                                isInsufficient -> "CHƯA ĐỦ DATA"
                                isAnomalous -> "BẤT THƯỜNG ${(trip.anomalyScore * 100).toInt()}%"
                                else -> "BÌNH THƯỜNG"
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                    }
                }
                Text(
                    text = "${trip.routeSummary} • ${formatAlertTime(trip.startTime)}",
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Bản đồ mini trực quan (Canvas Polyline vẽ quỹ đạo GPS sạch)
                Text("Quỹ đạo di chuyển (Cleaned GPS Polyline):", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = SurfaceContainerLow,
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
                ) {
                    val points = trip.displayPoints
                    if (points.size >= 2) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                            val minLat = points.minOf { it.latitude }
                            val maxLat = points.maxOf { it.latitude }
                            val minLng = points.minOf { it.longitude }
                            val maxLng = points.maxOf { it.longitude }

                            val latSpan = maxOf(0.0001, maxLat - minLat)
                            val lngSpan = maxOf(0.0001, maxLng - minLng)

                            fun toOffset(lat: Double, lng: Double): Offset {
                                val x = ((lng - minLng) / lngSpan * (size.width - 24.dp.toPx()) + 12.dp.toPx()).toFloat()
                                val y = (size.height - ((lat - minLat) / latSpan * (size.height - 24.dp.toPx()) + 12.dp.toPx())).toFloat()
                                return Offset(x, y)
                            }

                            val path = Path()
                            val first = toOffset(points.first().latitude, points.first().longitude)
                            path.moveTo(first.x, first.y)

                            for (i in 1 until points.size) {
                                val pt = toOffset(points[i].latitude, points[i].longitude)
                                path.lineTo(pt.x, pt.y)
                            }

                            // Vẽ đường dẫn polyline
                            drawPath(
                                path = path,
                                color = PrimaryTeal,
                                style = Stroke(
                                    width = 4.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )

                            // Điểm bắt đầu (Màu xanh lá)
                            drawCircle(
                                color = StatusSuccess,
                                radius = 6.dp.toPx(),
                                center = first
                            )

                            // Điểm kết thúc (Màu đỏ cờ)
                            val last = toOffset(points.last().latitude, points.last().longitude)
                            drawCircle(
                                color = StatusError,
                                radius = 6.dp.toPx(),
                                center = last
                            )

                            // Vẽ điểm dị biệt nếu có (Màu vàng cam)
                            trip.anomalyPoints.forEach { anom ->
                                val pt = toOffset(anom.latitude, anom.longitude)
                                drawCircle(
                                    color = StatusWarning,
                                    radius = 5.dp.toPx(),
                                    center = pt
                                )
                            }
                        }
                    } else {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Text("Chưa đủ tọa độ polyline để vẽ bản đồ thu nhỏ", fontSize = 11.sp, color = TextSecondary)
                        }
                    }
                }

                // 2. Bảng Đối chiếu Chuyến này vs Hồ sơ chuẩn (Benchmark Table)
                Text("Bảng đối chiếu với Mẫu chuẩn (Baseline):", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SurfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Chỉ số", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextSecondary, modifier = Modifier.weight(1.2f))
                            Text("Chuyến này", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                            Text("Mẫu chuẩn", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        }

                        // Hàng 1: Quãng đường
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Quãng đường", fontSize = 11.sp, color = TextPrimary, modifier = Modifier.weight(1.2f))
                            Text("${trip.distanceKm} km", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                            Text("0.45 - 0.55 km", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        }

                        // Hàng 2: Thời lượng
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Thời lượng", fontSize = 11.sp, color = TextPrimary, modifier = Modifier.weight(1.2f))
                            Text("${"%.1f".format(trip.durationMinutes)} ph", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                            Text("7 - 14 ph", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        }

                        // Hàng 3: Vận tốc TB
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Vận tốc TB", fontSize = 11.sp, color = TextPrimary, modifier = Modifier.weight(1.2f))
                            Text("${trip.avgSpeedKmH} km/h", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                            Text("3.5 - 5.5 km/h", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        }

                        // Hàng 4: Dừng đỗ
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Dừng đỗ", fontSize = 11.sp, color = TextPrimary, modifier = Modifier.weight(1.2f))
                            Text("${"%.0f".format(trip.stopDurationMinutes)} ph (${trip.stopCount}l)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                            Text("0 - 3 ph (<= 1l)", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        }
                    }
                }

                // 3. Giải thích chi tiết từ AI
                Text("Kết luận và giải thích của mô hình:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                trip.reasons.forEach { r ->
                    Row(verticalAlignment = Alignment.Top) {
                        Text("• ", fontSize = 11.sp, color = statusColor, fontWeight = FontWeight.Bold)
                        Text(r, fontSize = 11.sp, color = TextSecondary, lineHeight = 15.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Đóng")
            }
        }
    )
}

@Composable
private fun AnomalyPointsDialog(
    points: List<AnomalyPointDto>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Place, contentDescription = null, tint = StatusError, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Điểm Dị Thường Cục Bộ", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Mô hình phát hiện ${points.size} điểm GPS có gia tốc ngầm định đột biến hoặc vận tốc tăng vọt:",
                    fontSize = 12.sp,
                    color = TextSecondary
                )
                points.forEachIndexed { idx, pt ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = SurfaceContainerLow
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("#${idx + 1} Tọa độ:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                Text("${"%.6f".format(pt.latitude)}, ${"%.6f".format(pt.longitude)}", fontSize = 11.sp, color = PrimaryTeal)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Vận tốc: ${pt.speed} km/h", fontSize = 11.sp, color = TextSecondary)
                                Text(formatAlertTime(pt.timestamp), fontSize = 11.sp, color = TextSecondary)
                            }
                            Text("Lý do: ${pt.reason}", fontSize = 11.sp, color = StatusError, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Đóng")
            }
        }
    )
}
