package com.example.gpstracker.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.example.gpstracker.data.model.GpsUiState
import com.example.gpstracker.ui.AlertViewModel
import com.example.gpstracker.ui.AuthViewModel
import com.example.gpstracker.ui.GpsScreen
import com.example.gpstracker.ui.GpsViewModel
import com.example.gpstracker.ui.MapScreen
import com.example.gpstracker.ui.components.GpsBottomNavigation
import com.example.gpstracker.ui.theme.SurfaceCanvas
import kotlinx.coroutines.launch

val NAV_TABS = listOf(
    "tong-quan", // 0
    "ban-do",    // 1
    "lich-su",   // 2
    "canh-bao",  // 3
    "cai-dat"    // 4
)

@Composable
fun MainScreen(
    viewModel: GpsViewModel,
    authViewModel: AuthViewModel? = null,
    alertViewModel: AlertViewModel? = null,
    onLogoutClick: () -> Unit = {}
) {
    val pagerState = rememberPagerState(initialPage = 0) { NAV_TABS.size }
    val coroutineScope = rememberCoroutineScope()

    // Tự động phân tích cảnh báo theo luật khi có bản ghi GPS mới
    val gpsUiState by viewModel.uiState.collectAsState()
    LaunchedEffect(gpsUiState) {
        if (gpsUiState is GpsUiState.Success) {
            val data = (gpsUiState as GpsUiState.Success).data
            alertViewModel?.evaluateGps(data)
        }
    }

    Scaffold(
        bottomBar = {
            // Thanh điều hướng cố định ở đáy màn hình
            GpsBottomNavigation(
                currentTab = NAV_TABS.getOrElse(pagerState.currentPage) { "tong-quan" },
                onTabSelected = { tabId ->
                    val targetPage = NAV_TABS.indexOf(tabId)
                    if (targetPage in 0 until NAV_TABS.size) {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(targetPage)
                        }
                    }
                }
            )
        },
        containerColor = SurfaceCanvas
    ) { innerPadding ->
        // Vô hiệu hóa cử chỉ vuốt ngang để đổi tab (userScrollEnabled = false),
        // chỉ đổi tab khi người dùng bấm vào các mục điều hướng
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            userScrollEnabled = false
        ) { pageIndex ->
            when (pageIndex) {
                0 -> {
                    GpsScreen(
                        viewModel = viewModel,
                        onNavigateToMap = {
                            coroutineScope.launch { pagerState.animateScrollToPage(1) }
                        },
                        onNavigateToHistory = {
                            coroutineScope.launch { pagerState.animateScrollToPage(2) }
                        },
                        onNavigateToAlerts = {
                            coroutineScope.launch { pagerState.animateScrollToPage(3) }
                        }
                    )
                }

                1 -> {
                    MapScreen(
                        viewModel = viewModel,
                        onBackClick = null // Nằm trong bottom navigation nên không cần nút back
                    )
                }

                2 -> {
                    HistoryScreen(
                        viewModel = viewModel,
                        onNavigateToMap = {
                            coroutineScope.launch { pagerState.animateScrollToPage(1) }
                        }
                    )
                }

                3 -> {
                    if (alertViewModel != null) {
                        AlertsScreen(
                            gpsViewModel = viewModel,
                            alertViewModel = alertViewModel
                        )
                    }
                }

                4 -> {
                    SettingsScreen(
                        viewModel = viewModel,
                        authViewModel = authViewModel,
                        onLogoutClick = onLogoutClick
                    )
                }
            }
        }
    }
}
