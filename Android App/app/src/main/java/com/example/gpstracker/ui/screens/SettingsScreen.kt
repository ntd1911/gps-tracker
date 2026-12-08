package com.example.gpstracker.ui.screens

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import com.example.gpstracker.data.api.BackendRetrofitClient
import com.example.gpstracker.data.repository.saveSmsNumber
import kotlinx.coroutines.launch
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gpstracker.data.model.GpsUiState
import com.example.gpstracker.ui.AuthViewModel
import com.example.gpstracker.ui.GpsViewModel
import com.example.gpstracker.ui.components.GpsIcons
import com.example.gpstracker.ui.theme.BorderOutline
import com.example.gpstracker.ui.theme.PrimaryTeal
import com.example.gpstracker.ui.theme.SecondaryContainerLight
import com.example.gpstracker.ui.theme.StatusError
import com.example.gpstracker.ui.theme.StatusSuccess
import com.example.gpstracker.ui.theme.SurfaceCanvas
import com.example.gpstracker.ui.theme.SurfaceContainerLow
import com.example.gpstracker.ui.theme.SurfaceContainerLowest
import com.example.gpstracker.ui.theme.TextPrimary
import com.example.gpstracker.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: GpsViewModel,
    authViewModel: AuthViewModel? = null,
    onLogoutClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val currentUser by authViewModel?.currentUser?.collectAsState() ?: androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Cài đặt hệ thống",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = TextPrimary
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SurfaceCanvas
                )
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Nhóm 0: Tài khoản người dùng (Xác thực Backend Node.js)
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
                        Text(
                            text = "Tài khoản hệ thống",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9999.dp))
                                .background(SecondaryContainerLight)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (currentUser != null) "Đã đăng nhập" else "Chưa đăng nhập",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryTeal
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    SettingInfoRow(label = "Tên tài khoản", value = currentUser?.username ?: "Chưa xác thực")
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingInfoRow(label = "User ID", value = currentUser?.userId ?: "--")
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingInfoRow(label = "Địa chỉ Backend", value = authViewModel?.getServerUrl() ?: "http://10.0.2.2:3000/")

                    Spacer(modifier = Modifier.height(14.dp))

                    if (currentUser != null) {
                        androidx.compose.runtime.key(currentUser?.userId) { SmsNumberSetting() }
                        Spacer(modifier = Modifier.height(14.dp))
                    }

                    // Nút Đăng xuất
                    OutlinedButton(
                        onClick = {
                            authViewModel?.logout()
                            onLogoutClick()
                            Toast.makeText(context, "Đã đăng xuất thành công", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = StatusError
                        ),
                        border = androidx.compose.foundation.BorderStroke(1.dp, StatusError.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = "Logout",
                            tint = StatusError,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "Đăng xuất tài khoản", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Nhóm 1: Cấu hình ThingSpeak
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = SurfaceContainerLowest,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
                shadowElevation = 1.dp
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Máy chủ ThingSpeak IoT",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    SettingInfoRow(label = "Kênh giám sát (Channel ID)", value = "3348114")
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingInfoRow(label = "Trường vĩ độ (Latitude)", value = "Field 1")
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingInfoRow(label = "Trường kinh độ (Longitude)", value = "Field 2")
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingInfoRow(label = "Trường tốc độ (Speed)", value = "Field 3")
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingInfoRow(label = "Trường số vệ tinh (Satellites)", value = "Field 4")

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            viewModel.fetchGpsData()
                            Toast.makeText(context, "Đã gửi yêu cầu kiểm tra kết nối tới ThingSpeak", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Test",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "Kiểm tra kết nối ngay", fontSize = 14.sp)
                    }
                }
            }

            // Nhóm 2: Thông tin phần cứng
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = SurfaceContainerLowest,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
                shadowElevation = 1.dp
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Thiết bị phần cứng",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    SettingInfoRow(label = "Model thiết bị", value = "ESP32 4G LTE GPS")
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingInfoRow(label = "Mã định danh Node", value = "ESP32-GPS-Node #01")
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingInfoRow(label = "Bản đồ số", value = "OpenStreetMap (MapLibre)")
                }
            }

            // Nhóm 3: Thông tin ứng dụng
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = SurfaceContainerLow
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "GPS Tracker Native Android v1.0",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
fun SettingInfoRow(label: String, value: String) {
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
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary
        )
    }
}

@Composable
private fun SmsNumberSetting() {
    val scope = rememberCoroutineScope()
    var input by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(
        value = input,
        onValueChange = { input = it; message = "" },
        enabled = !saving,
        label = { Text("Số điện thoại nhận SMS") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        modifier = Modifier.fillMaxWidth()
    )
    Button(enabled = !saving && input.isNotBlank(), onClick = {
        saving = true
        message = ""
        scope.launch {
            try {
                message = saveSmsNumber(input, BackendRetrofitClient.backendApi)
            } finally {
                saving = false
            }
        }
    }) { Text(if (saving) "Đang lưu…" else "Lưu số") }
    if (message.isNotEmpty()) Text(message, fontSize = 13.sp)
}
