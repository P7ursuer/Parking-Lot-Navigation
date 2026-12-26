package com.example.parkinglotnavigation.ui

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.parkinglotnavigation.data.Reservation
import com.example.parkinglotnavigation.data.ReservationStatus
import com.example.parkinglotnavigation.ui.screens.FindCarScreen
import com.example.parkinglotnavigation.ui.screens.HistoryScreen
import com.example.parkinglotnavigation.ui.screens.IndoorNavigationScreen
import com.example.parkinglotnavigation.ui.screens.InvoicesScreen
import com.example.parkinglotnavigation.ui.screens.LoginScreen
import com.example.parkinglotnavigation.ui.screens.MainScreen
import com.example.parkinglotnavigation.ui.screens.MonthlyCardScreen
import com.example.parkinglotnavigation.ui.screens.NoticesScreen
import com.example.parkinglotnavigation.ui.screens.OutdoorNavigationScreen
import com.example.parkinglotnavigation.ui.screens.ParkingDetailScreen
import com.example.parkinglotnavigation.ui.screens.PaymentScreen
import com.example.parkinglotnavigation.ui.screens.RefundsScreen
import com.example.parkinglotnavigation.ui.screens.RegisterScreen
import com.example.parkinglotnavigation.ui.screens.SettingsScreen
import com.example.parkinglotnavigation.ui.screens.SpotMapScreen
import com.example.parkinglotnavigation.ui.screens.VehiclesScreen
import com.example.parkinglotnavigation.util.distanceMeters
import com.example.parkinglotnavigation.util.rememberLocationService
import kotlinx.coroutines.delay

@Composable
fun ParkingApp(viewModel: AppViewModel) {
    val state by viewModel.state.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }

    val context = LocalContext.current
    val locationService = rememberLocationService()
    val fix by locationService.fix.collectAsState()
    val locationGranted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    LaunchedEffect(locationGranted) {
        if (locationGranted) locationService.start()
    }

    // 列表与详情展示的实时距离：由本机定位与车场坐标计算，不使用后台下发值
    val displayState = if (fix?.hasFix == true) {
        val current = fix!!
        state.copy(
            lots = state.lots.map { lot ->
                lot.copy(
                    distanceMeters = distanceMeters(
                        current.latitude,
                        current.longitude,
                        lot.latitude,
                        lot.longitude
                    ).toInt()
                )
            }
        )
    } else {
        state
    }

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
                onPhoneLogin = viewModel::loginWithPhone,
                onAccountLogin = viewModel::loginWithAccount,
                onRequestCode = { viewModel.requestSmsCode(it) },
                onOpenRegister = viewModel::openRegister,
                loginBusy = viewModel.loginBusy,
                loginError = viewModel.loginError,
                smsHint = viewModel.smsHint,
                smsSending = viewModel.smsSending
            )

            AppScreen.Register -> RegisterScreen(
                captcha = viewModel.captcha,
                captchaLoading = viewModel.captchaLoading,
                registerBusy = viewModel.registerBusy,
                registerError = viewModel.registerError,
                onRefreshCaptcha = viewModel::refreshCaptcha,
                onBack = viewModel::back,
                onRegister = viewModel::register
            )

            AppScreen.Main -> MainScreen(
                state = displayState,
                now = now,
                activeTab = viewModel.activeTab,
                onTabChange = viewModel::switchTab,
                onOpenLot = { viewModel.navigate(AppScreen.ParkingDetail(it)) },
                onToggleFavorite = viewModel::toggleFavorite,
                onOpenHistory = { viewModel.navigate(AppScreen.History) },
                onOpenSettings = { viewModel.navigate(AppScreen.Settings) },
                onOpenFavorites = { viewModel.switchTab(MainTab.FAVORITES) },
                onOpenPayment = viewModel::openPayment,
                onOpenVehicles = viewModel::openVehicles,
                onOpenMonthlyCards = viewModel::openMonthlyCards,
                onOpenFindCar = viewModel::openFindCar,
                onOpenNotices = viewModel::openNotices,
                onOpenInvoices = viewModel::openInvoices,
                onOpenRefunds = viewModel::openRefunds,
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
                        state = displayState,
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
                        initialPlate = viewModel.orderPlate,
                        entryLoading = viewModel.entryLoading,
                        entryError = viewModel.entryError,
                        onExit = { viewModel.switchTab(MainTab.PROFILE) },
                        onArrived = { plate -> viewModel.confirmEntry(reservation.id, plate) },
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
                syncStatus = syncStatus,
                serverUrl = viewModel.serverUrl,
                configRev = state.configRev,
                holdMinutes = state.reservationHoldMinutes,
                onBack = viewModel::back,
                onVoiceGuidanceChange = viewModel::setVoiceGuidance,
                onDistanceUnitChange = viewModel::setDistanceUnit,
                onNotificationsChange = viewModel::setNotifications
            )

            AppScreen.Payment -> PaymentScreen(
                initialPlate = viewModel.orderPlate,
                orders = viewModel.orders,
                loading = viewModel.ordersLoading,
                error = viewModel.ordersError,
                payingOrderNo = viewModel.payingOrderNo,
                notice = viewModel.paymentNotice,
                quote = viewModel.quote,
                quoteLoading = viewModel.quoteLoading,
                quoteError = viewModel.quoteError,
                prepayingOrderNo = viewModel.prepayingOrderNo,
                prepayNotice = viewModel.prepayNotice,
                invoiceNotice = viewModel.invoiceNotice,
                refundNotice = viewModel.refundNotice,
                onBack = viewModel::back,
                onSearch = viewModel::searchOrders,
                onPay = viewModel::payOrder,
                onClearNotice = viewModel::clearPaymentNotice,
                onQuote = viewModel::loadQuote,
                onClearQuote = viewModel::clearQuote,
                onPrepay = viewModel::prepay,
                onApplyInvoice = viewModel::applyInvoice,
                onClearInvoiceNotice = viewModel::clearInvoiceNotice,
                onApplyRefund = viewModel::applyRefund,
                onClearRefundNotice = viewModel::clearRefundNotice,
                onOpenInvoices = viewModel::openInvoices,
                onOpenRefunds = viewModel::openRefunds
            )

            AppScreen.Vehicles -> VehiclesScreen(
                vehicles = viewModel.vehicles,
                loading = viewModel.vehiclesLoading,
                error = viewModel.vehiclesError,
                busy = viewModel.vehicleBusy,
                onBack = viewModel::back,
                onBind = viewModel::bindVehicle,
                onUnbind = viewModel::unbindVehicle
            )

            AppScreen.MonthlyCards -> MonthlyCardScreen(
                cards = viewModel.monthlyCards,
                prices = viewModel.monthlyCardPrices,
                vehicles = viewModel.vehicles,
                loading = viewModel.cardsLoading,
                error = viewModel.cardsError,
                busy = viewModel.cardBusy,
                notice = viewModel.cardNotice,
                onBack = viewModel::back,
                onAddVehicle = viewModel::openVehicles,
                onOpen = viewModel::openMonthlyCard,
                onRenew = viewModel::renewMonthlyCard,
                onAutoRenew = viewModel::toggleMonthlyCardAutoRenew
            )

            AppScreen.FindCar -> FindCarScreen(
                initialPlate = viewModel.findCarPlate,
                current = viewModel.currentParking,
                loading = viewModel.findCarLoading,
                error = viewModel.findCarError,
                onBack = viewModel::back,
                onSearch = viewModel::searchParking,
                onNavigate = viewModel::navigateToParkedSpot
            )

            is AppScreen.FindCarRoute -> {
                val lot = state.lots.firstOrNull { it.id == screen.lotId }
                val floor = lot?.floors?.firstOrNull { it.id == screen.floorId }
                if (lot == null || floor == null) {
                    MissingScreen(onBack = viewModel::back)
                } else {
                    val parkedReservation = Reservation(
                        id = "find-car",
                        lotId = screen.lotId,
                        lotName = lot.name,
                        floorId = screen.floorId,
                        floorName = floor.name,
                        spotId = screen.spotId,
                        spotCode = screen.spotNo,
                        createdAt = now,
                        expiresAt = now,
                        status = ReservationStatus.ARRIVED
                    )
                    IndoorNavigationScreen(
                        lot = lot,
                        reservation = parkedReservation,
                        spotStatuses = state.spotStatuses,
                        voiceEnabled = state.settings.voiceGuidance,
                        distanceUnit = state.settings.distanceUnit,
                        initialPlate = "",
                        entryLoading = false,
                        entryError = null,
                        onExit = viewModel::back,
                        onArrived = {},
                        onVoiceToggle = viewModel::setVoiceGuidance,
                        confirmEntryEnabled = false
                    )
                }
            }

            AppScreen.Notices -> NoticesScreen(
                notices = viewModel.notices,
                unread = state.unreadNotices,
                loading = viewModel.noticesLoading,
                error = viewModel.noticesError,
                onBack = viewModel::back,
                onRead = viewModel::readNotice,
                onReadAll = viewModel::readAllNotices
            )

            AppScreen.Invoices -> InvoicesScreen(
                invoices = viewModel.invoices,
                loading = viewModel.invoicesLoading,
                error = viewModel.invoicesError,
                onBack = viewModel::back
            )

            AppScreen.Refunds -> RefundsScreen(
                refunds = viewModel.refunds,
                loading = viewModel.refundsLoading,
                error = viewModel.refundsError,
                onBack = viewModel::back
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
