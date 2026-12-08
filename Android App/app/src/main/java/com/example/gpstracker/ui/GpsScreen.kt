package com.example.gpstracker.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.gpstracker.data.model.GpsData
import com.example.gpstracker.data.model.GpsUiState
import com.example.gpstracker.ui.components.AiMonitoringCard
import com.example.gpstracker.ui.components.ConnectivityCard
import com.example.gpstracker.ui.components.GpsTopBar
import com.example.gpstracker.ui.components.HardwareDiagnosticBanner
import com.example.gpstracker.ui.components.MiniMapPreviewCard
import com.example.gpstracker.ui.components.QuickShortcutsRow
import com.example.gpstracker.ui.components.TelemetryMetricGrid
import com.example.gpstracker.ui.theme.PrimaryTeal
import com.example.gpstracker.ui.theme.SurfaceCanvas

@Composable
fun GpsScreen(
    viewModel: GpsViewModel = viewModel(),
    onNavigateToMap: () -> Unit = {},
    onNavigateToHistory: () -> Unit = {},
    onNavigateToAlerts: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    val currentData: GpsData? = when (val state = uiState) {
        is GpsUiState.Success -> state.data
        else -> null
    }

    Scaffold(
        topBar = {
            GpsTopBar(
                uiState = uiState,
                onRefreshClick = {
                    viewModel.fetchGpsData()
                    Toast.makeText(context, "Đang tải dữ liệu từ ThingSpeak...", Toast.LENGTH_SHORT).show()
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
            // Hiển thị Banner nếu có lỗi mạng
            if (uiState is GpsUiState.Error) {
                val errorMsg = (uiState as GpsUiState.Error).message
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Không thể kết nối máy chủ ThingSpeak",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = errorMsg,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { viewModel.fetchGpsData() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryTeal
                            ),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(text = "Thử lại ngay", fontSize = 13.sp)
                        }
                    }
                }
            }

            // Trạng thái Loading ban đầu nếu chưa có bất kỳ dữ liệu nào
            if (uiState is GpsUiState.Loading && currentData == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = PrimaryTeal)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Đang đồng bộ dữ liệu GPS từ ThingSpeak...",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 1. Thẻ thông số kết nối Node
            ConnectivityCard(
                uiState = uiState,
                gpsData = currentData
            )

            // 2. OpenStreetMap Preview Card (Nút mở chuyển sang tab Bản đồ)
            MiniMapPreviewCard(
                gpsData = currentData,
                onNavigateToMap = onNavigateToMap
            )

            // 3. Telemetry 2x2 Metric Grid (Tốc độ, Vệ tinh, Tọa độ, Thời gian cập nhật)
            TelemetryMetricGrid(
                gpsData = currentData
            )

            // 4. Lối tắt nhanh (Quick Action Shortcuts - chuyển sang tab Lịch sử)
            QuickShortcutsRow(
                onNavigateToHistory = onNavigateToHistory
            )

            // 5. Giám sát hành trình thông minh AI
            AiMonitoringCard()

            // 6. Chẩn đoán phần cứng (Hardware Diagnostics Bottom Banner)
            HardwareDiagnosticBanner()

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
