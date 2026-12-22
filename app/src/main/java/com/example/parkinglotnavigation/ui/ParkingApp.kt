package com.example.parkinglotnavigation.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.parkinglotnavigation.ui.screens.HistoryScreen
import com.example.parkinglotnavigation.ui.screens.IndoorNavigationScreen
import com.example.parkinglotnavigation.ui.screens.LoginScreen
import com.example.parkinglotnavigation.ui.screens.MainScreen
import com.example.parkinglotnavigation.ui.screens.OutdoorNavigationScreen
import com.example.parkinglotnavigation.ui.screens.ParkingDetailScreen
import com.example.parkinglotnavigation.ui.screens.SettingsScreen
import com.example.parkinglotnavigation.ui.screens.SpotMapScreen
import kotlinx.coroutines.delay

@Composable
fun ParkingApp(viewModel: AppViewModel) {
    val state by viewModel.state.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }

    BackHandler(enabled = viewModel.canGoBack) { viewModel.back() }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        when (val screen = viewModel.currentScreen) {
            AppScreen.Login -> LoginScreen(
                dataSource = viewModel.dataSourceType,
                onPhoneLogin = viewModel::loginWithPhone,
                onWechatLogin = viewModel::loginWithWechat,
                onRequestCode = { viewModel.requestSmsCode(it) },
                onSwitchDataSource = viewModel::switchDataSource,
                loginBusy = viewModel.loginBusy,
                loginError = viewModel.loginError
            )

            AppScreen.Main -> MainScreen(
                state = state,
                now = now,
                activeTab = viewModel.activeTab,
                onTabChange = viewModel::switchTab,
                onOpenLot = { viewModel.navigate(AppScreen.ParkingDetail(it)) },
                onToggleFavorite = viewModel::toggleFavorite,
                onOpenHistory = { viewModel.navigate(AppScreen.History) },
                onOpenSettings = { viewModel.navigate(AppScreen.Settings) },
                onOpenFavorites = { viewModel.switchTab(MainTab.FAVORITES) },
                onNavigateReservation = {
                    viewModel.navigate(AppScreen.OutdoorNavigation(it.lotId, it.id))
                },
                onCancelReservation = viewModel::cancelReservation,
                onLogout = viewModel::logout
            )

            is AppScreen.ParkingDetail -> {
                val lot = state.lots.firstOrNull { it.id == screen.lotId }
                if (lot == null) {
                    MissingScreen(onBack = viewModel::back)
                } else {
                    ParkingDetailScreen(
                        lot = lot,
                        state = state,
                        now = now,
                        onBack = viewModel::back,
                        onToggleFavorite = { viewModel.toggleFavorite(lot.id) },
                        onOpenSpotMap = { viewModel.navigate(AppScreen.SpotMap(lot.id)) },
                        onNavigateReservation = {
                            viewModel.navigate(AppScreen.OutdoorNavigation(it.lotId, it.id))
                        }
                    )
                }
            }

            is AppScreen.SpotMap -> {
                val lot = state.lots.firstOrNull { it.id == screen.lotId }
                if (lot == null) {
                    MissingScreen(onBack = viewModel::back)
                } else {
                    SpotMapScreen(
                        lot = lot,
                        state = state,
                        now = now,
                        onBack = viewModel::back,
                        onReserve = { floorId, spotId ->
                            viewModel.reserve(lot.id, floorId, spotId)
                        },
                        onCancelReservation = viewModel::cancelReservation,
                        onStartNavigation = {
                            viewModel.navigate(AppScreen.OutdoorNavigation(it.lotId, it.id))
                        }
                    )
                }
            }

            is AppScreen.OutdoorNavigation -> {
                val lot = state.lots.firstOrNull { it.id == screen.lotId }
                val reservation = state.reservations.firstOrNull { it.id == screen.reservationId }
                if (lot == null || reservation == null) {
                    MissingScreen(onBack = viewModel::back)
                } else {
                    OutdoorNavigationScreen(
                        lot = lot,
                        reservation = reservation,
                        voiceEnabled = state.settings.voiceGuidance,
                        distanceUnit = state.settings.distanceUnit,
                        onExit = viewModel::back,
                        onEnterIndoor = {
                            viewModel.replaceTop(
                                AppScreen.IndoorNavigation(lot.id, reservation.id)
                            )
                        }
                    )
                }
            }

            is AppScreen.IndoorNavigation -> {
                val lot = state.lots.firstOrNull { it.id == screen.lotId }
                val reservation = state.reservations.firstOrNull { it.id == screen.reservationId }
                if (lot == null || reservation == null) {
                    MissingScreen(onBack = viewModel::back)
                } else {
                    IndoorNavigationScreen(
                        lot = lot,
                        reservation = reservation,
                        spotStatuses = state.spotStatuses,
                        voiceEnabled = state.settings.voiceGuidance,
                        distanceUnit = state.settings.distanceUnit,
                        onExit = { viewModel.switchTab(MainTab.PROFILE) },
                        onArrived = { viewModel.markArrived(reservation.id) },
                        onVoiceToggle = viewModel::setVoiceGuidance
                    )
                }
            }

            AppScreen.History -> HistoryScreen(
                state = state,
                now = now,
                onBack = viewModel::back,
                onNavigateReservation = {
                    viewModel.navigate(AppScreen.OutdoorNavigation(it.lotId, it.id))
                },
                onCancelReservation = viewModel::cancelReservation
            )

            AppScreen.Settings -> SettingsScreen(
                settings = state.settings,
                lotCount = state.lots.size,
                dataSource = viewModel.dataSourceType,
                syncStatus = syncStatus,
                serverUrl = viewModel.serverUrl,
                onBack = viewModel::back,
                onVoiceGuidanceChange = viewModel::setVoiceGuidance,
                onDistanceUnitChange = viewModel::setDistanceUnit,
                onNotificationsChange = viewModel::setNotifications,
                onDataSourceChange = viewModel::switchDataSource
            )
        }
    }
}

@Composable
private fun MissingScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("页面数据已失效", style = MaterialTheme.typography.titleMedium)
        Button(onClick = onBack, modifier = Modifier.padding(top = 12.dp)) {
            Text("返回")
        }
    }
}
