package com.example.gpstracker.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.gpstracker.data.model.GpsUiState
import com.example.gpstracker.ui.components.GpsIcons
import com.example.gpstracker.ui.components.GpsInfoCard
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
import org.maplibre.android.annotations.Marker
import org.maplibre.android.annotations.MarkerOptions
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    viewModel: GpsViewModel,
    onBackClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    remember {
        MapLibre.getInstance(context)
    }

    val uiState by viewModel.uiState.collectAsState()
    var maplibreMapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var currentMarker by remember { mutableStateOf<Marker?>(null) }

    val currentGpsData = (uiState as? GpsUiState.Success)?.data
    val lat = currentGpsData?.latitude?.toDoubleOrNull()
    val lng = currentGpsData?.longitude?.toDoubleOrNull()
    val hasValidCoord = lat != null && lng != null && (lat != 0.0 || lng != 0.0)

    val currentLatLng = remember(lat, lng) {
        if (hasValidCoord) LatLng(lat!!, lng!!) else null
    }

    var selectedFilterIndex by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }

    // Cập nhật marker khi có tọa độ mới
    LaunchedEffect(maplibreMapInstance, currentLatLng) {
        val map = maplibreMapInstance ?: return@LaunchedEffect
        val latLng = currentLatLng ?: LatLng(21.0285, 105.8542)

        currentMarker?.let { map.removeMarker(it) }
        currentMarker = map.addMarker(
            MarkerOptions()
                .position(latLng)
                .title("Xe số 1 (35A-888.99)")
                .snippet("Tốc độ: ${currentGpsData?.speed ?: 0} km/h")
        )

        map.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 16.0), 1000)
    }

    Scaffold(
        topBar = {
            GpsTopBar(
                uiState = uiState,
                onRefreshClick = {
                    viewModel.fetchGpsData()
                    Toast.makeText(context, "Đang làm mới GPS từ ThingSpeak...", Toast.LENGTH_SHORT).show()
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
        ) {
            // Phần 1: Khung bản đồ toàn màn hình tương tác với các Floating Controls
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(460.dp)
            ) {
                val mapView = remember {
                    MapView(context).apply {
                        getMapAsync { map ->
                            map.uiSettings.apply {
                                isZoomGesturesEnabled = true
                                isScrollGesturesEnabled = true
                                isRotateGesturesEnabled = true
                                isTiltGesturesEnabled = true
                                isDoubleTapGesturesEnabled = true
                                isQuickZoomGesturesEnabled = true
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

                AndroidView(
                    factory = { mapView },
                    modifier = Modifier.fillMaxSize()
                )

                // FLOATING TOP CONTROLS: Thanh tìm kiếm OSM & Bộ lọc nhanh (Theo Stitch)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .align(Alignment.TopCenter),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Search Bar
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = SurfaceContainerLowest.copy(alpha = 0.95f),
                        shadowElevation = 4.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = GpsIcons.NavigationCursor,
                                contentDescription = "Search",
                                tint = PrimaryTeal,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (hasValidCoord) "Vị trí: ${currentGpsData?.latitude}, ${currentGpsData?.longitude}" else "Tìm kiếm địa điểm, lộ trình OSM...",
                                fontSize = 13.sp,
                                color = if (hasValidCoord) TextPrimary else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SurfaceContainerHigh)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "OSM",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryTeal
                                )
                            }
                        }
                    }

                    // Filter Chips (Tất cả, Đang chạy, Điểm dừng)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val filters = listOf("Tất cả (1)", "Đang chạy (1)", "Điểm dừng (0)")
                        filters.forEachIndexed { index, label ->
                            val isSelected = selectedFilterIndex == index
                            Surface(
                                modifier = Modifier.clickable { selectedFilterIndex = index },
                                shape = RoundedCornerShape(9999.dp),
                                color = if (isSelected) PrimaryTeal else SurfaceContainerLowest.copy(alpha = 0.92f),
                                shadowElevation = 2.dp
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else TextPrimary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // FLOATING GPS STATUS BEACON (Góc trên bên trái dưới search)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 16.dp, top = 98.dp)
                        .clip(RoundedCornerShape(9999.dp))
                        .background(SurfaceContainerLowest.copy(alpha = 0.95f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    val infiniteTransition = rememberInfiniteTransition(label = "beacon")
                    val beaconAlpha by infiniteTransition.animateFloat(
                        initialValue = 0.4f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1000, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "beaconAlpha"
                    )

                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(StatusSuccess.copy(alpha = beaconAlpha))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "GPS LIVE",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = " • ",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = if (uiState is GpsUiState.Success) "Vừa xong" else "Đang đồng bộ",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }

                // FLOATING MAP CONTROLS (Cột nút bên phải theo Stitch)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 16.dp, top = 98.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Nút Zoom In (+)
                    Surface(
                        modifier = Modifier
                            .size(42.dp)
                            .clickable {
                                maplibreMapInstance?.animateCamera(CameraUpdateFactory.zoomIn(), 300)
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = SurfaceContainerLowest.copy(alpha = 0.95f),
                        shadowElevation = 3.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(text = "+", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                    }

                    // Nút Zoom Out (-)
                    Surface(
                        modifier = Modifier
                            .size(42.dp)
                            .clickable {
                                maplibreMapInstance?.animateCamera(CameraUpdateFactory.zoomOut(), 300)
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = SurfaceContainerLowest.copy(alpha = 0.95f),
                        shadowElevation = 3.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(text = "−", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                    }

                    // Nút Căn giữa xe (Re-center FAB màu Teal nổi bật)
                    Surface(
                        modifier = Modifier
                            .size(48.dp)
                            .clickable {
                                currentLatLng?.let { latLng ->
                                    maplibreMapInstance?.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 16.0), 800)
                                    Toast.makeText(context, "Đã định vị về xe", Toast.LENGTH_SHORT).show()
                                }
                            },
                        shape = CircleShape,
                        color = PrimaryTeal,
                        shadowElevation = 6.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = GpsIcons.NavigationCursor,
                                contentDescription = "Căn giữa xe",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                // Bản quyền OpenStreetMap ở góc dưới bên phải
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = 0.85f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "© OpenStreetMap contributors",
                        fontSize = 10.sp,
                        color = TextSecondary
                    )
                }
            }

            // Phần 2: NATIVE DRAGGABLE MODAL BOTTOM SHEET (HUD Panel theo Stitch)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 0.dp),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = SurfaceContainerLowest,
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Thanh gạt (Drag Handle)
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(9999.dp))
                            .background(BorderOutline)
                            .align(Alignment.CenterHorizontally)
                    )

                    // Header Row: Tên xe & Tốc độ
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(PrimaryTeal)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Xe số 1 (29A-883.12)",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                            }
                            Text(
                                text = "ESP32 4G Tracker • Node #01",
                                fontSize = 12.sp,
                                color = TextSecondary,
                                modifier = Modifier.padding(start = 17.dp)
                            )
                        }

                        // Speed Chip
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(9999.dp))
                                .background(SecondaryContainerLight)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = GpsIcons.Speed,
                                contentDescription = "Speed",
                                tint = PrimaryTeal,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${currentGpsData?.speed ?: 0} km/h",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryTeal
                            )
                        }
                    }

                    // Live Telemetry Matrix (2x2 Grid theo Stitch)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = SurfaceContainerLow
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                // Tọa độ GPS
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = "Tọa độ GPS", fontSize = 11.sp, color = TextSecondary)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (hasValidCoord) "${currentGpsData?.latitude}, ${currentGpsData?.longitude}" else "Đang chờ vị trí...",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Số vệ tinh GNSS
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = "Độ chính xác", fontSize = 11.sp, color = TextSecondary)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "${currentGpsData?.satellites ?: 0} vệ tinh",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(SecondaryContainerLight)
                                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth()) {
                                // Cập nhật lần cuối
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = "Cập nhật lần cuối", fontSize = 11.sp, color = TextSecondary)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = currentGpsData?.timestamp ?: "--",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Kênh ThingSpeak
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = "Máy chủ IoT", fontSize = 11.sp, color = TextSecondary)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "ThingSpeak #3348114",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    // Card Địa chỉ vị trí hiện tại
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = SurfaceContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SurfaceContainerLowest),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = "Pin",
                                    tint = PrimaryTeal,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "ĐỊA CHỈ HIỆN TẠI (WGS84)",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextSecondary,
                                    letterSpacing = 0.5.sp
                                )
                                Text(
                                    text = if (hasValidCoord) "Tọa độ (${currentGpsData?.latitude}, ${currentGpsData?.longitude})" else "Đang chờ tín hiệu GPS từ vệ tinh...",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // 2 Nút hành động chính theo Stitch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Nút 1: Làm mới GPS
                        Button(
                            onClick = {
                                viewModel.fetchGpsData()
                                Toast.makeText(context, "Đang làm mới GPS...", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = "Làm mới GPS", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }

                        // Nút 2: Dẫn đường tới xe (Mở Google Maps / Bản đồ điều hướng)
                        Button(
                            onClick = {
                                if (hasValidCoord) {
                                    val uri = Uri.parse("google.navigation:q=${currentGpsData?.latitude},${currentGpsData?.longitude}")
                                    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                                        setPackage("com.google.android.apps.maps")
                                    }
                                    try {
                                        context.startActivity(intent)
                                    } catch (_: Exception) {
                                        val geoUri = Uri.parse("geo:${currentGpsData?.latitude},${currentGpsData?.longitude}?q=${currentGpsData?.latitude},${currentGpsData?.longitude}(Vị trí xe)")
                                        context.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
                                    }
                                } else {
                                    Toast.makeText(context, "Chưa có tọa độ GPS hợp lệ để dẫn đường", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SurfaceContainerHigh,
                                contentColor = TextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = GpsIcons.NavigationCursor,
                                contentDescription = "Navigate",
                                tint = PrimaryTeal,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = "Dẫn đường tới xe", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Nút Chia sẻ vị trí thời gian thực (Link OpenStreetMap)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (hasValidCoord) {
                                    val osmLink = "https://www.openstreetmap.org/?mlat=${currentGpsData?.latitude}&mlon=${currentGpsData?.longitude}#map=17/${currentGpsData?.latitude}/${currentGpsData?.longitude}"
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Vị trí GPS Xe số 1")
                                        putExtra(Intent.EXTRA_TEXT, "Vị trí thời gian thực: $osmLink")
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Chia sẻ vị trí xe"))
                                } else {
                                    Toast.makeText(context, "Chưa có tọa độ xe để chia sẻ", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share",
                            tint = PrimaryTeal,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Chia sẻ vị trí thời gian thực (Link OSM)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryTeal
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}
