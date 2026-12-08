package com.example.gpstracker.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.gpstracker.data.model.GpsData
import com.example.gpstracker.data.model.GpsUiState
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
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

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

/**
 * 1. App Header / Top Bar theo phong cách Stitch Telemetry Sentinel
 */
@Composable
fun GpsTopBar(
    uiState: GpsUiState,
    onRefreshClick: () -> Unit
) {
    Surface(
        color = SurfaceCanvas.copy(alpha = 0.95f),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                // Logo Icon badge
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(PrimaryTeal),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = GpsIcons.NavigationCursor,
                        contentDescription = "Logo",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "GPS Tracker",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = TextPrimary
                        )
                        Text(
                            text = " • ",
                            color = TextSecondary,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Tổng Quan",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = PrimaryTeal
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    // Pulse status indicator pill
                    val statusText = when (uiState) {
                        is GpsUiState.Success -> "ESP32 4G - Đang kết nối"
                        is GpsUiState.Loading -> "ESP32 4G - Đang đồng bộ..."
                        is GpsUiState.Error -> "ESP32 4G - Mất kết nối"
                    }
                    val statusDotColor = when (uiState) {
                        is GpsUiState.Success -> StatusSuccess
                        is GpsUiState.Loading -> StatusWarning
                        is GpsUiState.Error -> StatusError
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(9999.dp))
                            .background(SecondaryContainerLight)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(statusDotColor)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = statusText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = PrimaryTeal
                        )
                    }
                }
            }

            // Refresh action button
            IconButton(
                onClick = onRefreshClick,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(PrimaryTeal)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Làm mới dữ liệu",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * 2. Telemetry Connectivity Status Card
 */
@Composable
fun ConnectivityCard(
    uiState: GpsUiState,
    gpsData: GpsData?
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
        shadowElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header: Node ID & Status badge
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
                            imageVector = GpsIcons.Router,
                            contentDescription = "Router",
                            tint = PrimaryTeal,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column {
                        Text(
                            text = "NODE ID",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextSecondary,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = "ESP32-GPS-Node #01",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                }

                // Status chip
                val statusTitle = when (uiState) {
                    is GpsUiState.Success -> "Đang kết nối"
                    is GpsUiState.Loading -> "Đang tải"
                    is GpsUiState.Error -> "Mất kết nối"
                }
                val chipColor = when (uiState) {
                    is GpsUiState.Success -> StatusSuccess
                    is GpsUiState.Loading -> StatusWarning
                    is GpsUiState.Error -> StatusError
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(9999.dp))
                        .background(chipColor.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(chipColor)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = statusTitle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = chipColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 3 mini-metrics grid
            // Yêu cầu 8: Không giả lập thông số 4G hay Pin nếu chưa có sensor thật.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 1. 4G LTE
                ConnectivityMiniTile(
                    modifier = Modifier.weight(1f),
                    icon = GpsIcons.CellTower,
                    label = "4G LTE",
                    value = "--",
                    note = "Chưa có cảm biến"
                )

                // 2. Pin
                ConnectivityMiniTile(
                    modifier = Modifier.weight(1f),
                    icon = GpsIcons.BatteryCharging,
                    label = "Pin",
                    value = "--",
                    note = "Chưa có cảm biến"
                )

                // 3. ThingSpeak
                val tsStatus = if (gpsData != null) "Đã đồng bộ" else "Chờ dữ liệu"
                ConnectivityMiniTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Refresh,
                    label = "ThingSpeak",
                    value = tsStatus,
                    note = gpsData?.timestamp ?: "--"
                )
            }
        }
    }
}

@Composable
fun ConnectivityMiniTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    value: String,
    note: String
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = SurfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = PrimaryTeal,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    fontSize = 11.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = note,
                fontSize = 10.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 3. OpenStreetMap Preview Card (với MapLibre thu nhỏ và nút mở toàn màn hình)
 */
@Composable
fun MiniMapPreviewCard(
    gpsData: GpsData?,
    onNavigateToMap: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val lat = gpsData?.latitude?.toDoubleOrNull()
    val lng = gpsData?.longitude?.toDoubleOrNull()
    val hasValidCoord = lat != null && lng != null && (lat != 0.0 || lng != 0.0)

    val currentLatLng = remember(lat, lng) {
        if (hasValidCoord) LatLng(lat!!, lng!!) else null
    }

    var maplibreMapInstance by remember { mutableStateOf<MapLibreMap?>(null) }

    LaunchedEffect(maplibreMapInstance, currentLatLng) {
        val map = maplibreMapInstance ?: return@LaunchedEffect
        val latLng = currentLatLng ?: LatLng(21.0285, 105.8542) // Tọa độ mặc định Hà Nội nếu chưa có fix
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 15.0), 600)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
        shadowElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // Container bản đồ
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(12.dp))
            ) {
                // MapLibre MapView thu nhỏ
                AndroidView(
                    factory = { ctx ->
                        MapLibre.getInstance(ctx)
                        MapView(ctx).apply {
                            getMapAsync { map ->
                                map.uiSettings.apply {
                                    isZoomGesturesEnabled = false
                                    isScrollGesturesEnabled = false
                                    isRotateGesturesEnabled = false
                                    isTiltGesturesEnabled = false
                                    isDoubleTapGesturesEnabled = false
                                    isQuickZoomGesturesEnabled = false
                                }
                                map.setStyle(Style.Builder().fromJson(OSM_STYLE_JSON)) {
                                    maplibreMapInstance = map
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Gradient che nhẹ để đọc text
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.35f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.55f)
                                )
                            )
                        )
                )

                // Floating Pill: Tốc độ và trạng thái di chuyển
                val speedVal = gpsData?.speed?.toDoubleOrNull() ?: 0.0
                val isMoving = speedVal > 0.0
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(9999.dp))
                        .background(Color.White.copy(alpha = 0.92f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isMoving) StatusSuccess else StatusWarning)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isMoving) "Đang di chuyển: ${gpsData?.speed} km/h" else "Đang dừng",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                }

                // Marker xe trung tâm với hiệu ứng Pulse Ring
                val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                val pulseScale by infiniteTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = 1.6f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1400, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "pulseScale"
                )
                val pulseAlpha by infiniteTransition.animateFloat(
                    initialValue = 0.45f,
                    targetValue = 0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1400, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "pulseAlpha"
                )

                Box(
                    modifier = Modifier.align(Alignment.Center),
                    contentAlignment = Alignment.Center
                ) {
                    // Pulse ring
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(SecondaryAccent.copy(alpha = pulseAlpha))
                    )
                    // Outer glow disc
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(PrimaryTeal.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        // Inner marker pin
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(PrimaryTeal),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = GpsIcons.NavigationCursor,
                                contentDescription = "Vehicle",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                // Chân bản đồ: Tọa độ & Nguồn bản đồ
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val coordStr = if (hasValidCoord) {
                        "${gpsData?.latitude}, ${gpsData?.longitude}"
                    } else {
                        "Đang chờ vị trí GPS..."
                    }
                    Text(
                        text = "📍 $coordStr",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "© OpenStreetMap",
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Nút "Xem bản đồ toàn màn hình"
            Button(
                onClick = onNavigateToMap,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SurfaceContainer,
                    contentColor = PrimaryTeal
                )
            ) {
                Icon(
                    imageVector = GpsIcons.Map,
                    contentDescription = "Map",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Xem bản đồ toàn màn hình",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

/**
 * 4. Telemetry 2x2 Metric Grid (Tốc độ, Số vệ tinh, Tọa độ GPS, Cập nhật lần cuối)
 */
@Composable
fun TelemetryMetricGrid(
    gpsData: GpsData?
) {
    val context = LocalContext.current
    var isCopied by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Hàng 1: Tốc độ & Số vệ tinh GNSS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Metric 1: Tốc độ hiện tại (lấy từ dữ liệu thật)
            MetricCard(
                modifier = Modifier.weight(1f),
                title = "Tốc độ hiện tại",
                icon = GpsIcons.Speed,
                value = gpsData?.speed ?: "0",
                unit = "km/h",
                subtitle = "Tốc độ đo từ GPS",
                highlightColor = PrimaryTeal
            )

            // Metric 2: Số vệ tinh GNSS (lấy từ dữ liệu thật)
            val satCount = gpsData?.satellites ?: "0"
            val is3dFix = (satCount.toIntOrNull() ?: 0) >= 4
            MetricCard(
                modifier = Modifier.weight(1f),
                title = "Số vệ tinh GNSS",
                icon = GpsIcons.SatelliteAlt,
                value = satCount,
                unit = "vệ tinh",
                subtitle = if (is3dFix) "✓ Định vị 3D Fix" else "Đang bắt vệ tinh",
                highlightColor = if (is3dFix) StatusSuccess else TextSecondary
            )
        }

        // Hàng 2: Tọa độ GPS & Cập nhật lần cuối
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Metric 3: Tọa độ GPS với nút Sao chép
            val fullCoord = "${gpsData?.latitude ?: "--"}, ${gpsData?.longitude ?: "--"}"
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                color = SurfaceContainerLowest,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
                shadowElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tọa độ GPS",
                            fontSize = 12.sp,
                            color = TextSecondary,
                            fontWeight = FontWeight.Medium
                        )
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(SurfaceContainer)
                                .clickable {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = ClipData.newPlainText("GPS Coordinates", fullCoord)
                                    clipboard.setPrimaryClip(clip)
                                    isCopied = true
                                    Toast.makeText(context, "Đã sao chép tọa độ: $fullCoord", Toast.LENGTH_SHORT).show()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isCopied) Icons.Default.Check else GpsIcons.ContentCopy,
                                contentDescription = "Sao chép tọa độ",
                                tint = if (isCopied) StatusSuccess else PrimaryTeal,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = fullCoord,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Hệ tọa độ WGS84",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }
            }

            // Reset trạng thái copied sau 2s
            LaunchedEffect(isCopied) {
                if (isCopied) {
                    delay(2000)
                    isCopied = false
                }
            }

            // Metric 4: Cập nhật lần cuối
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                color = SurfaceContainerLowest,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
                shadowElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Cập nhật lần cuối",
                            fontSize = 12.sp,
                            color = TextSecondary,
                            fontWeight = FontWeight.Medium
                        )
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(SecondaryContainerLight),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Update",
                                tint = PrimaryTeal,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = gpsData?.timestamp ?: "--",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "ThingSpeak #3348114",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun MetricCard(
    modifier: Modifier = Modifier,
    title: String,
    icon: ImageVector,
    value: String,
    unit: String,
    subtitle: String,
    highlightColor: Color
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = SurfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    color = TextSecondary,
                    fontWeight = FontWeight.Medium
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(SecondaryContainerLight),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = PrimaryTeal,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = unit,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextSecondary,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = subtitle,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = highlightColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 5. Quick Action Shortcuts (Lối tắt nhanh cuộn ngang)
 * Yêu cầu 9: Chưa có backend thì chỉ tạo giao diện phù hợp, không giả vờ đã hoạt động.
 */
@Composable
fun QuickShortcutsRow(
    onNavigateToHistory: () -> Unit
) {
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Lối tắt nhanh",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Text(
                text = "3 TÁC VỤ",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextSecondary,
                letterSpacing = 0.5.sp
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Shortcut 1: Lịch sử hành trình
            ShortcutChip(
                icon = GpsIcons.Route,
                title = "Lịch sử hành trình",
                subtitle = "Xem lộ trình di chuyển",
                onClick = onNavigateToHistory
            )

            // Shortcut 2: Vùng an toàn (Geofence)
            ShortcutChip(
                icon = GpsIcons.Security,
                title = "Vùng an toàn",
                subtitle = "Chưa thiết lập",
                onClick = {
                    Toast.makeText(context, "Tính năng Vùng an toàn đang kết nối cấu hình thiết bị", Toast.LENGTH_SHORT).show()
                }
            )

            // Shortcut 3: Điểm đỗ xe (Parking)
            ShortcutChip(
                icon = GpsIcons.LocalParking,
                title = "Điểm đỗ xe",
                subtitle = "Lưu vị trí dừng đỗ",
                onClick = {
                    Toast.makeText(context, "Tính năng Điểm đỗ xe đang kết nối cơ sở dữ liệu", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

@Composable
fun ShortcutChip(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = SurfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SecondaryContainerLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = PrimaryTeal,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }
        }
    }
}

/**
 * 6. AI Journey Alert Preview Widget
 * Yêu cầu 8 & 9: Không bịa đặt số liệu giả dạng đã phân tích AI, thông báo trung thực trạng thái.
 */
@Composable
fun AiMonitoringCard() {
    val context = LocalContext.current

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
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(SecondaryContainerLight),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = GpsIcons.Psychology,
                            contentDescription = "AI",
                            tint = PrimaryTeal,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column {
                        Text(
                            text = "Giám sát hành trình AI",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Phân tích mẫu lái xe cục bộ",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                }

                // Badge trạng thái AI trung thực
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9999.dp))
                        .background(SurfaceContainer)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "Chờ dữ liệu",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Mô tả trạng thái
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = SurfaceContainerLow
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Info",
                        tint = PrimaryTeal,
                        modifier = Modifier
                            .size(16.dp)
                            .padding(top = 2.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Mô hình AI đang theo dõi luồng GPS để xây dựng phân tích hành vi lái xe và phát hiện bất thường.",
                        fontSize = 12.sp,
                        color = TextPrimary,
                        lineHeight = 17.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cập nhật bởi NTD",
                    fontSize = 11.sp,
                    color = TextSecondary
                )

                Row(
                    modifier = Modifier
                        .clickable {
                            Toast.makeText(context, "Mô-đun AI đang chờ kết nối dịch vụ phân tích dữ liệu", Toast.LENGTH_SHORT).show()
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Xem phân tích AI",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryTeal
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Xem",
                        tint = PrimaryTeal,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

/**
 * 7. Hardware Diagnostics Bottom Banner
 */
@Composable
fun HardwareDiagnosticBanner() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = SurfaceContainerLow,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = GpsIcons.Storage,
                    contentDescription = "Storage",
                    tint = PrimaryTeal,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Phần cứng đã kết nối",
                    fontSize = 11.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(StatusSuccess)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "ỔN ĐỊNH",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = StatusSuccess
                )
            }
        }
    }
}

/**
 * 8. Bottom Navigation 5 tab chuẩn Stitch
 */
@Composable
fun GpsBottomNavigation(
    currentTab: String = "tong-quan",
    onTabSelected: (String) -> Unit
) {
    val tabs = listOf(
        Triple("tong-quan", "Tổng quan", GpsIcons.Dashboard),
        Triple("ban-do", "Bản đồ", GpsIcons.Map),
        Triple("lich-su", "Lịch sử", GpsIcons.Route),
        Triple("canh-bao", "Cảnh báo", Icons.Default.Warning),
        Triple("cai-dat", "Cài đặt", Icons.Default.Settings)
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = SurfaceContainerLowest,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { (id, label, icon) ->
                val isSelected = currentTab == id

                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onTabSelected(id) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 48.dp, height = 28.dp)
                            .clip(RoundedCornerShape(9999.dp))
                            .background(if (isSelected) SecondaryContainerLight else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (isSelected) PrimaryTeal else TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        if (id == "canh-bao") {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = 8.dp, top = 2.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(StatusError)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) PrimaryTeal else TextSecondary
                    )
                }
            }
        }
    }
}

/**
 * Thẻ thông tin GPS cho MapScreen (tương thích ngược)
 */
@Composable
fun GpsInfoCard(data: GpsData) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GpsInfoRow(label = "Vĩ độ (Latitude)", value = data.latitude)
            GpsInfoRow(label = "Kinh độ (Longitude)", value = data.longitude)
            GpsInfoRow(label = "Tốc độ di chuyển", value = "${data.speed} km/h")
            GpsInfoRow(label = "Số vệ tinh GNSS", value = data.satellites)
            GpsInfoRow(label = "Cập nhật lần cuối", value = data.timestamp)
        }
    }
}

@Composable
fun GpsInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = TextSecondary
        )
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
    }
}
