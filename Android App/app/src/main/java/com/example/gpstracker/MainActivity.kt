package com.example.gpstracker

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.example.gpstracker.ui.AlertViewModel
import com.example.gpstracker.ui.AuthViewModel
import com.example.gpstracker.ui.GpsViewModel
import com.example.gpstracker.ui.screens.MainScreen
import com.example.gpstracker.ui.screens.auth.LoginScreen
import com.example.gpstracker.ui.screens.auth.RegisterScreen
import com.example.gpstracker.ui.theme.GPSTrackerTheme

class MainActivity : ComponentActivity() {

    private val gpsViewModel: GpsViewModel by viewModels()
    private val authViewModel: AuthViewModel by viewModels()
    private val alertViewModel: AlertViewModel by viewModels()

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Xin quyền thông báo trên Android 13+ (API 33)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            GPSTrackerTheme {
                val currentUser by authViewModel.currentUser.collectAsState()
                var isRegisterScreen by remember { mutableStateOf(false) }

                Crossfade(targetState = currentUser != null, label = "AuthNavigationCrossfade") { isLoggedIn ->
                    if (isLoggedIn) {
                        // Người dùng đã đăng nhập thành công -> Hiển thị MainScreen (5 Tabs)
                        MainScreen(
                            viewModel = gpsViewModel,
                            authViewModel = authViewModel,
                            alertViewModel = alertViewModel,
                            onLogoutClick = {
                                isRegisterScreen = false
                            }
                        )
                    } else {
                        // Chưa đăng nhập -> Điều hướng giữa Đăng nhập & Đăng ký
                        if (isRegisterScreen) {
                            RegisterScreen(
                                authViewModel = authViewModel,
                                onNavigateToLogin = {
                                    isRegisterScreen = false
                                }
                            )
                        } else {
                            LoginScreen(
                                authViewModel = authViewModel,
                                onNavigateToRegister = {
                                    isRegisterScreen = true
                                },
                                onLoginSuccess = {
                                    // Crossfade sẽ tự động chuyển sang MainScreen nhờ currentUser != null
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
