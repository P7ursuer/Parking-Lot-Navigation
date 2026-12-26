package com.example.parkinglotnavigation.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.parkinglotnavigation.BuildConfig
import com.example.parkinglotnavigation.data.ApiClient
import com.example.parkinglotnavigation.data.ApiError
import com.example.parkinglotnavigation.data.AppNotice
import com.example.parkinglotnavigation.data.AppSettings
import com.example.parkinglotnavigation.data.CaptchaChallenge
import com.example.parkinglotnavigation.data.CurrentParking
import com.example.parkinglotnavigation.data.DistanceUnit
import com.example.parkinglotnavigation.data.FeeQuote
import com.example.parkinglotnavigation.data.InvoiceRecord
import com.example.parkinglotnavigation.data.LoginMethod
import com.example.parkinglotnavigation.data.MonthlyCard
import com.example.parkinglotnavigation.data.MonthlyCardPrices
import com.example.parkinglotnavigation.data.ParkingState
import com.example.parkinglotnavigation.data.ParkingOrder
import com.example.parkinglotnavigation.data.RefundRecord
import com.example.parkinglotnavigation.data.RemoteParkingDataSource
import com.example.parkinglotnavigation.data.ReserveResult
import com.example.parkinglotnavigation.data.SyncStatus
import com.example.parkinglotnavigation.data.UserPreferences
import com.example.parkinglotnavigation.data.Vehicle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

sealed interface AppScreen {
    data object Login : AppScreen
    data object Register : AppScreen
    data object Main : AppScreen
    data class ParkingDetail(val lotId: String) : AppScreen
    data class SpotMap(val lotId: String) : AppScreen
    data class OutdoorNavigation(val lotId: String, val reservationId: String) : AppScreen
    data class IndoorNavigation(val lotId: String, val reservationId: String) : AppScreen
    data object History : AppScreen
    data object Settings : AppScreen
    data object Payment : AppScreen
    data object Vehicles : AppScreen
    data object MonthlyCards : AppScreen
    data object FindCar : AppScreen
    data object Notices : AppScreen
    data object Invoices : AppScreen
    data object Refunds : AppScreen
    /** 反向寻车：直接导航到车辆所在车位 */
    data class FindCarRoute(
        val lotId: String,
        val floorId: String,
        val spotId: String,
        val spotNo: String
    ) : AppScreen
}

enum class MainTab { HOME, FAVORITES, PROFILE }

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = UserPreferences(application)

    /** 唯一数据源：所有车场与室内几何均由后台配置包下发 */
    private val source = RemoteParkingDataSource(application, preferences, BuildConfig.API_BASE_URL)

    val state: StateFlow<ParkingState> = source.state
    val syncStatus: StateFlow<SyncStatus> = source.syncStatus

    var loginBusy by mutableStateOf(false)
        private set

    var loginError by mutableStateOf<String?>(null)
        private set

    /** 短信接口返回的开发环境提示码（生产环境为空） */
    var smsHint by mutableStateOf<String?>(null)
        private set

    var smsSending by mutableStateOf(false)
        private set

    var registerBusy by mutableStateOf(false)
        private set

    var registerError by mutableStateOf<String?>(null)
        private set

    var captchaLoading by mutableStateOf(false)
        private set

    /** 当前图形验证码（一次性） */
    var captcha by mutableStateOf<CaptchaChallenge?>(null)
        private set

    /** 后端地址（来自 BuildConfig.API_BASE_URL，可在 gradle 用 -PAPI_BASE_URL 覆盖） */
    val serverUrl: String get() = BuildConfig.API_BASE_URL

    // ---------------------------------------------------------------- 确认入场

    var entryLoading by mutableStateOf(false)
        private set

    var entryError by mutableStateOf<String?>(null)
        private set

    // ---------------------------------------------------------------- 缴费

    /** 缴费页车牌，默认带出上次查询的车牌 */
    var orderPlate by mutableStateOf(preferences.lastPlate())
        private set

    var orders by mutableStateOf<List<ParkingOrder>>(emptyList())
        private set

    var ordersLoading by mutableStateOf(false)
        private set

    var ordersError by mutableStateOf<String?>(null)
        private set

    var payingOrderNo by mutableStateOf<String?>(null)
        private set

    var paymentNotice by mutableStateOf<String?>(null)
        private set

    private val stack = mutableStateListOf<AppScreen>()

    var activeTab by mutableStateOf(MainTab.HOME)
        private set

    init {
        stack += if (source.state.value.user == null) AppScreen.Login else AppScreen.Main
        // 后端返回 401（令牌失效）时自动回到登录页
        viewModelScope.launch {
            state.collect { snapshot ->
                if (snapshot.user == null && currentScreen != AppScreen.Login &&
                    currentScreen != AppScreen.Register
                ) {
                    stack.clear()
                    stack += AppScreen.Login
                }
            }
        }
    }

    val currentScreen: AppScreen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun navigate(screen: AppScreen) {
        when (screen) {
            AppScreen.Main, AppScreen.Login -> {
                stack.clear()
                stack += screen
            }

            else -> stack += screen
        }
    }

    fun back() {
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
        }
    }

    fun replaceTop(screen: AppScreen) {
        if (stack.isEmpty()) {
            stack += screen
        } else {
            stack[stack.lastIndex] = screen
        }
    }

    fun switchTab(tab: MainTab) {
        activeTab = tab
        if (currentScreen != AppScreen.Main) {
            stack.clear()
            stack += AppScreen.Main
        }
    }

    // ---------------------------------------------------------------- 账号

    fun loginWithPhone(phone: String, code: String) = login(phone, code, LoginMethod.PHONE)

    private fun login(phone: String, code: String, method: LoginMethod) {
        if (loginBusy) return
        viewModelScope.launch {
            loginBusy = true
            loginError = null
            val result = source.login(phone, code, method)
            loginBusy = false
            result.onSuccess { enterHome() }
            result.onFailure { loginError = it.message ?: "登录失败，请稍后重试" }
        }
    }

    fun loginWithAccount(username: String, password: String) {
        if (loginBusy) return
        viewModelScope.launch {
            loginBusy = true
            loginError = null
            val result = source.loginWithPassword(username, password)
            loginBusy = false
            result.onSuccess { enterHome() }
            result.onFailure { loginError = it.message ?: "登录失败，请稍后重试" }
        }
    }

    // ---------------------------------------------------------------- 注册

    fun openRegister() {
        loginError = null
        registerError = null
        navigate(AppScreen.Register)
        refreshCaptcha()
    }

    fun refreshCaptcha() {
        if (captchaLoading) return
        viewModelScope.launch {
            captchaLoading = true
            source.fetchCaptcha()
                .onSuccess { captcha = it }
                .onFailure {
                    captcha = null
                    registerError = it.message ?: "图形验证码加载失败"
                }
            captchaLoading = false
        }
    }

    /** 注册成功后直接建立会话并进入首页；失败时刷新图形验证码（一次有效） */
    fun register(username: String, password: String, captchaCode: String, agreed: Boolean) {
        if (registerBusy) return
        val challenge = captcha
        if (challenge == null) {
            registerError = "图形验证码已失效，请点击刷新"
            refreshCaptcha()
            return
        }
        if (!agreed) {
            registerError = "请先阅读并同意《用户协议》与《隐私政策》"
            return
        }
        viewModelScope.launch {
            registerBusy = true
            registerError = null
            val result = source.register(username, password, challenge.key, captchaCode)
            registerBusy = false
            result.onSuccess {
                captcha = null
                enterHome()
            }
            result.onFailure {
                registerError = it.message ?: "注册失败，请稍后重试"
                refreshCaptcha()
            }
        }
    }

    /** 请求短信验证码；接口在开发环境会返回提示码，生产环境不返回 */
    fun requestSmsCode(phone: String) {
        if (smsSending) return
        viewModelScope.launch {
            smsSending = true
            loginError = null
            runCatching {
                withContext(Dispatchers.IO) {
                    ApiClient(serverUrl).post("/api/app/auth/sms-code", JSONObject().put("phone", phone))
                }
            }.onSuccess { json ->
                smsHint = json.optString("code").takeIf { it.isNotBlank() && it != "null" }
            }.onFailure { e ->
                loginError = e.message ?: "验证码发送失败"
            }
            smsSending = false
        }
    }

    private fun enterHome() {
        activeTab = MainTab.HOME
        stack.clear()
        stack += AppScreen.Main
    }

    fun logout() {
        viewModelScope.launch {
            source.logout()
            loginError = null
            smsHint = null
            registerError = null
            captcha = null
            stack.clear()
            stack += AppScreen.Login
        }
    }

    // ---------------------------------------------------------------- 预约

    suspend fun reserve(lotId: String, floorId: String, spotId: String): ReserveResult =
        source.reserve(lotId, floorId, spotId)

    fun cancelReservation(reservationId: String) {
        viewModelScope.launch { source.cancelReservation(reservationId) }
    }

    /** 到达车位后确认入场：写入场记录并生成停车订单 */
    fun confirmEntry(reservationId: String, plateNo: String) {
        val plate = plateNo.trim().replace(" ", "").uppercase()
        if (plate.isBlank() || entryLoading) return
        viewModelScope.launch {
            entryLoading = true
            entryError = null
            val result = source.enterParking(reservationId, plate)
            entryLoading = false
            result.onSuccess {
                orderPlate = plate
                preferences.saveLastPlate(plate)
                activeTab = MainTab.PROFILE
                stack.clear()
                stack += AppScreen.Main
            }.onFailure { error ->
                entryError = if (error is ApiError) error.message else "确认入场失败，请检查车牌后重试"
            }
        }
    }

    // ---------------------------------------------------------------- 缴费

    fun openPayment() {
        ordersError = null
        paymentNotice = null
        navigate(AppScreen.Payment)
    }

    /** 按车牌查询停车订单，成功时记住车牌 */
    fun searchOrders(plateNo: String) {
        val plate = plateNo.trim().replace(" ", "")
        if (plate.isBlank()) {
            ordersError = "请输入车牌号"
            return
        }
        if (ordersLoading) return
        viewModelScope.launch {
            ordersLoading = true
            ordersError = null
            paymentNotice = null
            val result = source.loadOrders(plate)
            ordersLoading = false
            result.onSuccess { list ->
                orders = list
                orderPlate = plate.uppercase()
                preferences.saveLastPlate(orderPlate)
                if (list.isEmpty()) {
                    ordersError = "未查询到该车牌的停车订单"
                }
            }.onFailure { ordersError = it.message ?: "订单查询失败，请稍后重试" }
        }
    }

    /** 在线支付订单（当前接入服务端沙箱通道，接入支付网关后由渠道回调确认） */
    fun payOrder(orderNo: String) {
        if (payingOrderNo != null) return
        viewModelScope.launch {
            payingOrderNo = orderNo
            ordersError = null
            paymentNotice = null
            source.payOrder(orderNo, "WECHAT")
                .onSuccess { updated ->
                    orders = orders.map { if (it.orderNo == updated.orderNo) updated else it }
                    paymentNotice = "支付成功，实付 ￥" + String.format(java.util.Locale.CHINA, "%.2f", updated.payAmount)
                }
                .onFailure { ordersError = it.message ?: "支付失败，请稍后重试" }
            payingOrderNo = null
        }
    }

    fun clearPaymentNotice() {
        paymentNotice = null
    }

    // ---------------------------------------------------------------- 我的车辆

    var vehicles by mutableStateOf<List<Vehicle>>(emptyList())
        private set

    var vehiclesLoading by mutableStateOf(false)
        private set

    var vehiclesError by mutableStateOf<String?>(null)
        private set

    var vehicleBusy by mutableStateOf(false)
        private set

    fun openVehicles() {
        navigate(AppScreen.Vehicles)
        loadVehicles()
    }

    fun loadVehicles() {
        if (vehiclesLoading) return
        viewModelScope.launch {
            vehiclesLoading = true
            vehiclesError = null
            source.vehicles()
                .onSuccess { list ->
                    vehicles = list
                    // 缴费页默认带出默认车牌
                    list.firstOrNull { it.isDefault }?.plateNo?.let { plate ->
                        if (orderPlate.isBlank()) {
                            orderPlate = plate
                            preferences.saveLastPlate(plate)
                        }
                    }
                }
                .onFailure { vehiclesError = it.message ?: "车牌加载失败" }
            vehiclesLoading = false
        }
    }

    fun bindVehicle(plateNo: String) {
        val plate = plateNo.trim().replace(" ", "")
        if (plate.isBlank() || vehicleBusy) return
        viewModelScope.launch {
            vehicleBusy = true
            vehiclesError = null
            source.bindVehicle(plate)
                .onSuccess { loadVehicles() }
                .onFailure { vehiclesError = it.message ?: "绑定失败" }
            vehicleBusy = false
        }
    }

    fun unbindVehicle(vehicleId: Long) {
        if (vehicleBusy) return
        viewModelScope.launch {
            vehicleBusy = true
            vehiclesError = null
            source.unbindVehicle(vehicleId)
                .onSuccess { loadVehicles() }
                .onFailure { vehiclesError = it.message ?: "解绑失败" }
            vehicleBusy = false
        }
    }

    // ---------------------------------------------------------------- 我的月卡

    var monthlyCards by mutableStateOf<List<MonthlyCard>>(emptyList())
        private set

    var monthlyCardPrices by mutableStateOf(MonthlyCardPrices(200.0, 2000.0))
        private set

    var cardsLoading by mutableStateOf(false)
        private set

    var cardsError by mutableStateOf<String?>(null)
        private set

    var cardBusy by mutableStateOf<Long?>(null)
        private set

    var cardNotice by mutableStateOf<String?>(null)

    fun openMonthlyCards() {
        navigate(AppScreen.MonthlyCards)
        loadMonthlyCards()
        loadVehicles()
    }

    fun loadMonthlyCards() {
        if (cardsLoading) return
        viewModelScope.launch {
            cardsLoading = true
            cardsError = null
            source.loadMonthlyCards()
                .onSuccess {
                    monthlyCards = it.cards
                    monthlyCardPrices = it.prices
                }
                .onFailure { cardsError = it.message ?: "月卡加载失败" }
            cardsLoading = false
        }
    }

    fun openMonthlyCard(plateNo: String, cardType: String) {
        val plate = plateNo.trim().replace(" ", "")
        if (plate.isBlank()) {
            cardsError = "请输入车牌号"
            return
        }
        if (cardBusy != null) return
        viewModelScope.launch {
            cardBusy = -1L
            cardsError = null
            cardNotice = null
            source.openMonthlyCard(plate, cardType)
                .onSuccess {
                    cardNotice = "开卡成功，已生效至 ${com.example.parkinglotnavigation.util.formatDate(it.endTime)}"
                    loadMonthlyCards()
                }
                .onFailure { cardsError = it.message ?: "开卡失败" }
            cardBusy = null
        }
    }

    fun renewMonthlyCard(cardId: Long) {
        if (cardBusy != null) return
        viewModelScope.launch {
            cardBusy = cardId
            cardsError = null
            cardNotice = null
            source.renewMonthlyCard(cardId)
                .onSuccess {
                    cardNotice = "续费成功，新的到期时间 ${com.example.parkinglotnavigation.util.formatDate(it.endTime)}"
                    loadMonthlyCards()
                }
                .onFailure { cardsError = it.message ?: "续费失败" }
            cardBusy = null
        }
    }

    fun toggleMonthlyCardAutoRenew(cardId: Long, enabled: Boolean) {
        if (cardBusy != null) return
        viewModelScope.launch {
            cardBusy = cardId
            cardsError = null
            source.setMonthlyCardAutoRenew(cardId, enabled)
                .onSuccess { loadMonthlyCards() }
                .onFailure { cardsError = it.message ?: "设置失败" }
            cardBusy = null
        }
    }

    // ---------------------------------------------------------------- 反向寻车

    var currentParking by mutableStateOf<CurrentParking?>(null)
        private set

    var findCarLoading by mutableStateOf(false)
        private set

    var findCarError by mutableStateOf<String?>(null)
        private set

    var findCarPlate by mutableStateOf(preferences.lastPlate())
        private set

    fun openFindCar() {
        navigate(AppScreen.FindCar)
        if (findCarPlate.isNotBlank()) searchParking(findCarPlate)
    }

    /** 找车结果 → 室内导航到车位（不弹确认入场） */
    fun navigateToParkedSpot(parking: CurrentParking) {
        val lotId = parking.lotId ?: return
        if (parking.spotId.isNullOrBlank()) return
        navigate(
            AppScreen.FindCarRoute(
                lotId = lotId,
                floorId = parking.floorId.orEmpty(),
                spotId = parking.spotId,
                spotNo = parking.spotNo.orEmpty()
            )
        )
    }

    fun searchParking(plateNo: String) {
        val plate = plateNo.trim().replace(" ", "")
        if (plate.isBlank()) {
            findCarError = "请输入车牌号"
            return
        }
        if (findCarLoading) return
        findCarPlate = plate.uppercase()
        viewModelScope.launch {
            findCarLoading = true
            findCarError = null
            source.currentParking(plate)
                .onSuccess {
                    currentParking = it
                    if (!it.parked) findCarError = "该车牌当前不在场内"
                }
                .onFailure { findCarError = it.message ?: "查询失败" }
            findCarLoading = false
        }
    }

    // ---------------------------------------------------------------- 站内消息

    var notices by mutableStateOf<List<AppNotice>>(emptyList())
        private set

    var noticesLoading by mutableStateOf(false)
        private set

    var noticesError by mutableStateOf<String?>(null)
        private set

    fun openNotices() {
        navigate(AppScreen.Notices)
        loadNotices()
    }

    fun loadNotices() {
        if (noticesLoading) return
        viewModelScope.launch {
            noticesLoading = true
            noticesError = null
            source.loadNotices()
                .onSuccess { notices = it.notices }
                .onFailure { noticesError = it.message ?: "消息加载失败" }
            noticesLoading = false
        }
    }

    fun readNotice(noticeId: Long) {
        viewModelScope.launch {
            source.readNotice(noticeId)
            notices = notices.map { if (it.id == noticeId) it.copy(read = true) else it }
        }
    }

    fun readAllNotices() {
        viewModelScope.launch {
            source.readAllNotices()
            notices = notices.map { it.copy(read = true) }
        }
    }

    // ---------------------------------------------------------------- 发票与退款

    var invoices by mutableStateOf<List<InvoiceRecord>>(emptyList())
        private set

    var invoicesLoading by mutableStateOf(false)
        private set

    var invoicesError by mutableStateOf<String?>(null)
        private set

    var invoiceNotice by mutableStateOf<String?>(null)

    var refunds by mutableStateOf<List<RefundRecord>>(emptyList())
        private set

    var refundsLoading by mutableStateOf(false)
        private set

    var refundsError by mutableStateOf<String?>(null)
        private set

    var refundNotice by mutableStateOf<String?>(null)

    fun openInvoices() {
        navigate(AppScreen.Invoices)
        loadInvoices()
    }

    fun openRefunds() {
        navigate(AppScreen.Refunds)
        loadRefunds()
    }

    fun loadInvoices() {
        if (invoicesLoading) return
        viewModelScope.launch {
            invoicesLoading = true
            invoicesError = null
            source.invoices()
                .onSuccess { invoices = it }
                .onFailure { invoicesError = it.message ?: "发票记录加载失败" }
            invoicesLoading = false
        }
    }

    fun loadRefunds() {
        if (refundsLoading) return
        viewModelScope.launch {
            refundsLoading = true
            refundsError = null
            source.refunds()
                .onSuccess { refunds = it }
                .onFailure { refundsError = it.message ?: "退款记录加载失败" }
            refundsLoading = false
        }
    }

    /** 申请开票：成功后在发票页可见 */
    fun applyInvoice(orderNo: String, titleType: String, titleName: String, taxNo: String, email: String) {
        if (titleName.isBlank()) {
            invoiceNotice = "请填写发票抬头"
            return
        }
        viewModelScope.launch {
            invoiceNotice = null
            source.applyInvoice(orderNo, titleType, titleName, taxNo, email)
                .onSuccess {
                    invoiceNotice = "开票申请已提交，可在「我的发票」查看进度"
                    loadInvoices()
                }
                .onFailure { invoiceNotice = it.message ?: "开票申请失败" }
        }
    }

    /** 申请退款：提交后进入后台审批 */
    fun applyRefund(orderNo: String, reason: String) {
        viewModelScope.launch {
            refundNotice = null
            source.applyRefund(orderNo, reason)
                .onSuccess {
                    refundNotice = "退款申请已提交，等待运营方审核"
                    loadRefunds()
                }
                .onFailure { refundNotice = it.message ?: "退款申请失败" }
        }
    }

    fun clearInvoiceNotice() {
        invoiceNotice = null
    }

    fun clearRefundNotice() {
        refundNotice = null
    }

    // ---------------------------------------------------------------- 出场前预缴

    var quote by mutableStateOf<FeeQuote?>(null)
        private set

    var quoteLoading by mutableStateOf(false)
        private set

    var quoteError by mutableStateOf<String?>(null)
        private set

    var prepayingOrderNo by mutableStateOf<String?>(null)
        private set

    var prepayNotice by mutableStateOf<String?>(null)

    /** 查询当前费用（出场前） */
    fun loadQuote(orderNo: String) {
        if (quoteLoading) return
        viewModelScope.launch {
            quoteLoading = true
            quoteError = null
            quote = null
            source.quote(orderNo)
                .onSuccess { quote = it }
                .onFailure { quoteError = it.message ?: "费用查询失败" }
            quoteLoading = false
        }
    }

    fun clearQuote() {
        quote = null
        quoteError = null
        prepayNotice = null
    }

    /** 出场前预缴 */
    fun prepay(orderNo: String) {
        if (prepayingOrderNo != null) return
        viewModelScope.launch {
            prepayingOrderNo = orderNo
            prepayNotice = null
            source.prepay(orderNo, "WECHAT")
                .onSuccess { updated ->
                    orders = orders.map { if (it.orderNo == updated.orderNo) updated else it }
                    prepayNotice = "预缴成功 ￥" + String.format(java.util.Locale.CHINA, "%.2f", updated.payAmount) +
                        "，请在 15 分钟内离场"
                    quote = null
                }
                .onFailure { prepayNotice = it.message ?: "预缴失败" }
            prepayingOrderNo = null
        }
    }

    // ---------------------------------------------------------------- 偏好

    fun toggleFavorite(lotId: String) = source.toggleFavorite(lotId)

    fun setVoiceGuidance(enabled: Boolean) = source.setVoiceGuidance(enabled)

    fun setDistanceUnit(unit: DistanceUnit) = source.setDistanceUnit(unit)

    fun setNotifications(enabled: Boolean) = source.setNotifications(enabled)

    fun settings(): AppSettings = state.value.settings

    override fun onCleared() {
        source.close()
        super.onCleared()
    }
}
