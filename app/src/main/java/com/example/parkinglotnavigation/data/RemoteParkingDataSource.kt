package com.example.parkinglotnavigation.data

import android.content.Context
import android.util.Log
import com.example.parkinglotnavigation.data.local.ParkingLocalStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 后台数据源：车场、楼层、车位几何、路网、设施与信标全部来自
 * /api/app/bootstrap 配置包，车位状态来自 /api/app/status 状态包。
 *
 * - 配置包按全局 rev 判断是否变化，变化时整体重建 Room 缓存；
 * - 状态包 5 秒轮询并携带 If-None-Match，服务端返回 304 时复用本地状态；
 * - 无网络时先展示 Room 中上次配置包与状态，客户端不内置任何车场数据。
 */
class RemoteParkingDataSource(
    context: Context,
    private val preferences: UserPreferences,
    private val baseUrl: String
) : ParkingDataSource {

    private val client = ApiClient(baseUrl)
    private val store = ParkingLocalStore(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var token: String? = preferences.token()
    private var pollingJob: Job? = null
    private var statusEtag: String? = null
    private var pollCount = 0

    private val _state = MutableStateFlow(
        ParkingState(
            lots = emptyList(),
            spotStatuses = emptyMap(),
            reservations = emptyList(),
            favorites = emptySet(),
            settings = preferences.settings(),
            user = preferences.user().takeIf { token != null },
            configRev = preferences.configRev()
        )
    )
    override val state: StateFlow<ParkingState> = _state.asStateFlow()

    private val _syncStatus = MutableStateFlow(if (token == null) SyncStatus.OFFLINE else SyncStatus.SYNCING)
    override val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    init {
        scope.launch {
            restoreCache()
            syncConfig()
            if (token != null) startPolling()
        }
    }

    // ---------------------------------------------------------------- 离线缓存

    private suspend fun restoreCache() {
        val favorites = store.favorites()
        val cachedLots = store.cachedLots()
        val statuses = store.cachedStatuses()
        val reservations = store.reservations()
        _state.update {
            it.copy(
                lots = cachedLots,
                spotStatuses = statuses,
                favorites = favorites,
                reservations = reservations
            )
        }
    }

    // ---------------------------------------------------------------- 配置包

    /** 拉取配置包；版本未变化时服务端返回 full=false，直接复用本地缓存 */
    private suspend fun syncConfig() {
        try {
            val rev = preferences.configRev()
            val path = if (rev == null) "/api/app/bootstrap" else "/api/app/bootstrap?rev=$rev"
            val json = withContext(Dispatchers.IO) { client.get(path, token) }
            val full = json.optBoolean("full", false)
            val serverRev = json.optLong("rev", -1L)
            if (full) {
                val lots = parseLots(json)
                val statuses = parseBootstrapStatuses(json)
                val holdMinutes = json.optInt("reservationHoldMinutes", _state.value.reservationHoldMinutes)
                    .takeIf { it > 0 } ?: _state.value.reservationHoldMinutes
                store.saveConfig(lots)
                if (statuses.isNotEmpty()) store.saveStatuses(statuses)
                if (serverRev >= 0) preferences.saveConfigRev(serverRev)
                statusEtag = null
                _state.update {
                    it.copy(
                        lots = lots,
                        spotStatuses = statuses,
                        configRev = if (serverRev >= 0) serverRev else it.configRev,
                        reservationHoldMinutes = holdMinutes
                    )
                }
            } else if (serverRev >= 0) {
                preferences.saveConfigRev(serverRev)
                _state.update { it.copy(configRev = serverRev) }
            }
            if (token != null) _syncStatus.value = SyncStatus.ONLINE
        } catch (e: ApiError) {
            if (e.status == 401) clearSession() else _syncStatus.value = SyncStatus.OFFLINE
        } catch (e: Exception) {
            Log.w(TAG, "配置包拉取失败：${e.javaClass.simpleName}")
            _syncStatus.value = SyncStatus.OFFLINE
        }
    }

    // ---------------------------------------------------------------- 轮询

    private fun startPolling() {
        if (pollingJob?.isActive == true) return
        pollingJob = scope.launch {
            while (isActive) {
                refreshStatus()
                pollCount++
                if (pollCount % RESERVATION_POLL_EVERY == 0) {
                    refreshReservations()
                }
                delay(POLL_INTERVAL_MILLIS)
            }
        }
    }

    private suspend fun refreshStatus() {
        val current = token ?: run {
            refreshReservations()
            return
        }
        try {
            val response = withContext(Dispatchers.IO) {
                client.getWithEtag("/api/app/status", current, statusEtag)
            }
            statusEtag = response.etag ?: statusEtag
            val body = response.body
            if (body != null) {
                // 状态包携带配置版本：配置变更时立即重建几何缓存，无需等待冷启动
                val serverRev = body.optLong("rev", -1L)
                if (serverRev >= 0 && preferences.configRev() != serverRev) {
                    syncConfig()
                }
                val statuses = parseStatuses(body)
                if (statuses.isNotEmpty()) {
                    _state.update { it.copy(spotStatuses = it.spotStatuses + statuses) }
                    store.saveStatuses(statuses)
                }
            }
            _syncStatus.value = SyncStatus.ONLINE
        } catch (e: ApiError) {
            if (e.status == 401) clearSession() else _syncStatus.value = SyncStatus.OFFLINE
        } catch (e: Exception) {
            _syncStatus.value = SyncStatus.OFFLINE
        }
    }

    private suspend fun refreshReservations() {
        val current = token ?: return
        try {
            val json = withContext(Dispatchers.IO) { client.get("/api/app/me", current) }
            val reservations = mutableListOf<Reservation>()
            val array = json.optJSONArray("reservations") ?: JSONArray()
            for (i in 0 until array.length()) {
                parseReservation(array.getJSONObject(i))?.let { reservations += it }
            }
            _state.update { it.copy(reservations = reservations) }
            store.replaceReservations(reservations)
            json.optJSONObject("user")?.let { preferences.saveUser(parseUser(it)) }
            val unread = json.optInt("unreadNotices", -1)
            if (unread >= 0) {
                _state.update { it.copy(unreadNotices = unread) }
            }
        } catch (e: ApiError) {
            if (e.status == 401) clearSession()
        } catch (e: Exception) {
            Log.w(TAG, "预约刷新失败：${e.javaClass.simpleName}")
        }
    }

    // ---------------------------------------------------------------- 账号

    override suspend fun login(phone: String, code: String, method: LoginMethod): Result<UserSession> =
        authenticate {
            client.post(
                "/api/app/auth/login",
                JSONObject()
                    .put("phone", phone)
                    .put("code", code)
                    .put("method", method.name)
            )
        }

    override suspend fun loginWithPassword(username: String, password: String): Result<UserSession> =
        authenticate {
            client.post(
                "/api/app/auth/login-password",
                JSONObject().put("username", username).put("password", password)
            )
        }

    override suspend fun register(
        username: String,
        password: String,
        captchaKey: String,
        captchaCode: String
    ): Result<UserSession> = authenticate {
        client.post(
            "/api/app/auth/register",
            JSONObject()
                .put("username", username)
                .put("password", password)
                .put("captchaKey", captchaKey)
                .put("captchaCode", captchaCode)
                .put("agreed", true)
        )
    }

    override suspend fun fetchCaptcha(): Result<CaptchaChallenge> {
        return try {
            val json = withContext(Dispatchers.IO) { client.get("/api/app/auth/captcha") }
            val key = json.optString("captchaKey")
            val image = json.optString("image")
            if (key.isBlank() || image.isBlank()) throw ApiError(500, "图形验证码响应异常", null)
            Result.success(CaptchaChallenge(key, image))
        } catch (e: Exception) {
            Log.e(TAG, "图形验证码获取失败", e)
            Result.failure(
                if (e is ApiError) e
                else ApiError(0, "无法连接后台管理系统（$baseUrl）：${e.javaClass.simpleName}", null)
            )
        }
    }

    /** 登录/注册共用流程：提交请求 → 保存令牌与用户 → 启动配置与状态同步 */
    private suspend fun authenticate(request: suspend () -> JSONObject): Result<UserSession> {
        return try {
            val json = withContext(Dispatchers.IO) { request() }
            val newToken = json.optString("token")
            if (newToken.isBlank()) throw ApiError(500, "登录响应缺少 token", null)
            token = newToken
            preferences.saveToken(newToken)
            val user = parseUser(json.getJSONObject("user"))
            preferences.saveUser(user)
            // 换账号登录时清掉上一个账号的预约缓存，避免离线首屏串号
            store.replaceReservations(emptyList())
            _state.update { it.copy(user = user, reservations = emptyList()) }
            syncConfig()
            refreshStatus()
            refreshReservations()
            startPolling()
            Result.success(user)
        } catch (e: Exception) {
            Log.e(TAG, "账号认证失败", e)
            Result.failure(
                if (e is ApiError) e
                else ApiError(0, "无法连接后台管理系统（$baseUrl）：${e.javaClass.simpleName}", null)
            )
        }
    }

    override suspend fun logout() {
        val current = token
        pollingJob?.cancel()
        pollingJob = null
        if (current != null) {
            runCatching { withContext(Dispatchers.IO) { client.post("/api/app/auth/logout", null, current) } }
        }
        clearSession()
    }

    private fun clearSession() {
        pollingJob?.cancel()
        pollingJob = null
        token = null
        statusEtag = null
        preferences.saveToken(null)
        preferences.saveUser(null)
        _syncStatus.value = SyncStatus.OFFLINE
        _state.update { it.copy(user = null, reservations = emptyList(), unreadNotices = 0) }
        scope.launch { store.replaceReservations(emptyList()) }
    }

    private fun parseUser(json: JSONObject) = UserSession(
        phone = json.optString("phone"),
        nickname = json.optString("nickname", "车主"),
        method = runCatching { LoginMethod.valueOf(json.optString("method")) }
            .getOrDefault(LoginMethod.PHONE),
        loginAt = json.optLong("loginAt", System.currentTimeMillis()),
        account = json.optString("username")
    )

    // ---------------------------------------------------------------- 预约

    override suspend fun reserve(lotId: String, floorId: String, spotId: String): ReserveResult {
        val current = token ?: return ReserveResult.Failure("登录已失效，请重新登录")
        return try {
            val body = JSONObject()
                .put("lotId", lotId)
                .put("floorId", floorId)
                .put("spotId", spotId)
            val json = withContext(Dispatchers.IO) { client.post("/api/app/reservations", body, current) }
            val reservation = parseReservation(json) ?: return ReserveResult.Failure("预约结果解析失败")
            _state.update { state ->
                state.copy(
                    reservations = listOf(reservation) + state.reservations.filter { it.id != reservation.id },
                    spotStatuses = state.spotStatuses + (reservation.spotId to SpotStatus.RESERVED_MINE)
                )
            }
            store.upsertReservation(reservation)
            refreshStatus()
            refreshReservations()
            ReserveResult.Success(reservation)
        } catch (e: ApiError) {
            ReserveResult.Failure(e.message ?: "预约失败")
        } catch (e: Exception) {
            ReserveResult.Failure("网络异常，请确认后台管理系统已启动（$baseUrl）")
        }
    }

    override suspend fun cancelReservation(reservationId: String): Result<Unit> {
        val current = token ?: return Result.failure(ApiError(401, "登录已失效", "UNAUTHORIZED"))
        val spotId = _state.value.reservations.firstOrNull { it.id == reservationId }?.spotId
        return try {
            withContext(Dispatchers.IO) { client.delete("/api/app/reservations/$reservationId", current) }
            _state.update { state ->
                state.copy(
                    reservations = state.reservations.map {
                        if (it.id == reservationId) it.copy(status = ReservationStatus.CANCELLED) else it
                    },
                    spotStatuses = if (spotId == null) state.spotStatuses else state.spotStatuses + (spotId to SpotStatus.FREE)
                )
            }
            store.updateReservationStatus(reservationId, ReservationStatus.CANCELLED)
            refreshStatus()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun enterParking(reservationId: String, plateNo: String): Result<Unit> {
        val current = token ?: return Result.failure(ApiError(401, "登录已失效", "UNAUTHORIZED"))
        val spotId = _state.value.reservations.firstOrNull { it.id == reservationId }?.spotId
        return try {
            val body = JSONObject().put("plateNo", plateNo.trim().uppercase())
            withContext(Dispatchers.IO) {
                client.post("/api/app/reservations/$reservationId/entry", body, current)
            }
            _state.update { state ->
                state.copy(
                    reservations = state.reservations.map {
                        if (it.id == reservationId) it.copy(status = ReservationStatus.ARRIVED) else it
                    },
                    spotStatuses = if (spotId == null) state.spotStatuses else state.spotStatuses + (spotId to SpotStatus.OCCUPIED)
                )
            }
            store.updateReservationStatus(reservationId, ReservationStatus.ARRIVED)
            refreshStatus()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ---------------------------------------------------------------- 订单与缴费

    override suspend fun loadOrders(plateNo: String): Result<List<ParkingOrder>> {
        return try {
            val path = "/api/app/orders?plateNo=" +
                java.net.URLEncoder.encode(plateNo.trim(), Charsets.UTF_8.name())
            val json = withContext(Dispatchers.IO) { client.get(path, token) }
            val array = json.optJSONArray("orders") ?: JSONArray()
            val orders = (0 until array.length()).map { parseOrder(array.getJSONObject(it)) }
            Result.success(orders)
        } catch (e: Exception) {
            Log.e(TAG, "订单查询失败", e)
            Result.failure(
                if (e is ApiError) e
                else ApiError(0, "无法连接后台管理系统（$baseUrl）：${e.javaClass.simpleName}", null)
            )
        }
    }

    override suspend fun payOrder(orderNo: String, channel: String): Result<ParkingOrder> {
        return try {
            val json = withContext(Dispatchers.IO) {
                client.post("/api/app/orders/$orderNo/pay", JSONObject().put("channel", channel), token)
            }
            Result.success(parseOrder(json))
        } catch (e: Exception) {
            Log.e(TAG, "订单支付失败", e)
            Result.failure(
                if (e is ApiError) e
                else ApiError(0, "支付失败：${e.javaClass.simpleName}", null)
            )
        }
    }

    private fun parseOrder(json: JSONObject): ParkingOrder = ParkingOrder(
        orderNo = json.optString("orderNo"),
        lotName = json.optString("lotName"),
        plateNo = json.optString("plateNo"),
        entranceTime = json.optLong("entranceTime"),
        exitTime = if (json.isNull("exitTime")) null else json.optLong("exitTime").takeIf { it > 0 },
        parkingMinutes = json.optInt("parkingMinutes"),
        feeAmount = json.optDouble("feeAmount", 0.0),
        discountAmount = json.optDouble("discountAmount", 0.0),
        payAmount = json.optDouble("payAmount", 0.0),
        payStatus = json.optString("payStatus"),
        payChannel = if (json.isNull("payChannel")) null else json.optString("payChannel").takeIf { it.isNotBlank() },
        payTime = if (json.isNull("payTime")) null else json.optLong("payTime").takeIf { it > 0 },
        settled = json.optBoolean("settled", true)
    )

    // ---------------------------------------------------------------- 预缴 / 车辆 / 月卡 / 消息 / 发票 / 退款

    /** 统一带上登录令牌执行请求，网络异常转成可展示的错误 */
    private suspend fun <T> withToken(block: suspend (String) -> T): Result<T> {
        val current = token
            ?: return Result.failure(ApiError(401, "登录已失效，请重新登录", "UNAUTHORIZED"))
        return try {
            Result.success(withContext(Dispatchers.IO) { block(current) })
        } catch (e: Exception) {
            Log.e(TAG, "请求失败", e)
            Result.failure(
                if (e is ApiError) e
                else ApiError(0, "无法连接后台管理系统（$baseUrl）：${e.javaClass.simpleName}", null)
            )
        }
    }

    override suspend fun quote(orderNo: String): Result<FeeQuote> = withToken { current ->
        val json = client.get("/api/app/orders/${encode(orderNo)}/quote", current)
        FeeQuote(
            orderNo = json.optString("orderNo"),
            plateNo = json.optString("plateNo"),
            lotName = json.optString("lotName").takeIf { it.isNotBlank() },
            entranceTime = json.optLong("entranceTime"),
            parkingMinutes = json.optInt("parkingMinutes"),
            feeAmount = json.optDouble("feeAmount", 0.0),
            monthlyCard = json.optBoolean("monthlyCard", false),
            prepaid = json.optBoolean("prepaid", false),
            paidAmount = json.optDouble("paidAmount", 0.0)
        )
    }

    override suspend fun prepay(orderNo: String, channel: String): Result<ParkingOrder> = withToken { current ->
        val json = client.post(
            "/api/app/orders/${encode(orderNo)}/prepay",
            JSONObject().put("channel", channel),
            current
        )
        parseOrder(json)
    }

    override suspend fun vehicles(): Result<List<Vehicle>> = withToken { current ->
        val array = client.getArray("/api/app/vehicles", current)
        (0 until array.length()).map { parseVehicle(array.getJSONObject(it)) }
    }

    override suspend fun bindVehicle(plateNo: String): Result<Vehicle> = withToken { current ->
        val json = client.post(
            "/api/app/vehicles",
            JSONObject().put("plateNo", plateNo.trim().uppercase()),
            current
        )
        parseVehicle(json)
    }

    override suspend fun unbindVehicle(vehicleId: Long): Result<Unit> = withToken { current ->
        client.delete("/api/app/vehicles/$vehicleId", current)
        Unit
    }

    override suspend fun loadMonthlyCards(): Result<MonthlyCardOverview> = withToken { current ->
        val json = client.get("/api/app/monthly-cards", current)
        val cards = mutableListOf<MonthlyCard>()
        val array = json.optJSONArray("cards") ?: JSONArray()
        for (i in 0 until array.length()) {
            cards += parseMonthlyCard(array.getJSONObject(i))
        }
        val prices = json.optJSONObject("prices")
        MonthlyCardOverview(
            cards = cards,
            prices = MonthlyCardPrices(
                monthPrice = prices?.optDouble("monthPrice", 200.0) ?: 200.0,
                yearPrice = prices?.optDouble("yearPrice", 2000.0) ?: 2000.0
            )
        )
    }

    override suspend fun openMonthlyCard(plateNo: String, cardType: String): Result<MonthlyCard> =
        withToken { current ->
            val json = client.post(
                "/api/app/monthly-cards",
                JSONObject().put("plateNo", plateNo.trim().uppercase()).put("cardType", cardType),
                current
            )
            parseMonthlyCard(json)
        }

    override suspend fun renewMonthlyCard(cardId: Long): Result<MonthlyCard> = withToken { current ->
        val json = client.post("/api/app/monthly-cards/$cardId/renew", null, current)
        parseMonthlyCard(json)
    }

    override suspend fun setMonthlyCardAutoRenew(cardId: Long, enabled: Boolean): Result<MonthlyCard> =
        withToken { current ->
            val json = client.post(
                "/api/app/monthly-cards/$cardId/auto-renew",
                JSONObject().put("enabled", enabled),
                current
            )
            parseMonthlyCard(json)
        }

    override suspend fun currentParking(plateNo: String): Result<CurrentParking> = withToken { current ->
        val json = client.get("/api/app/parking/current?plateNo=${encode(plateNo.trim())}", current)
        CurrentParking(
            parked = json.optBoolean("parked", false),
            orderNo = json.optString("orderNo").takeIf { it.isNotBlank() },
            plateNo = json.optString("plateNo"),
            lotId = json.optString("lotId").takeIf { it.isNotBlank() },
            lotName = json.optString("lotName").takeIf { it.isNotBlank() },
            floorId = json.optString("floorId").takeIf { it.isNotBlank() },
            floorName = json.optString("floorName").takeIf { it.isNotBlank() },
            spotId = json.optString("spotId").takeIf { it.isNotBlank() },
            spotNo = json.optString("spotNo").takeIf { it.isNotBlank() },
            entranceTime = if (json.isNull("entranceTime")) null else json.optLong("entranceTime").takeIf { it > 0 },
            parkingMinutes = json.optInt("parkingMinutes"),
            feeAmount = json.optDouble("feeAmount", 0.0),
            paidAmount = json.optDouble("paidAmount", 0.0),
            payStatus = json.optString("payStatus")
        )
    }

    override suspend fun loadNotices(): Result<NoticeOverview> = withToken { current ->
        val json = client.get("/api/app/notices", current)
        val notices = mutableListOf<AppNotice>()
        val array = json.optJSONArray("notices") ?: JSONArray()
        for (i in 0 until array.length()) {
            notices += parseNotice(array.getJSONObject(i))
        }
        val unread = json.optInt("unread", notices.count { !it.read })
        _state.update { it.copy(unreadNotices = unread) }
        NoticeOverview(unread, notices)
    }

    override suspend fun readNotice(noticeId: Long) {
        val current = token ?: return
        runCatching { withContext(Dispatchers.IO) { client.post("/api/app/notices/$noticeId/read", null, current) } }
        _state.update { state ->
            state.copy(unreadNotices = (state.unreadNotices - 1).coerceAtLeast(0))
        }
    }

    override suspend fun readAllNotices() {
        val current = token ?: return
        runCatching { withContext(Dispatchers.IO) { client.post("/api/app/notices/read-all", null, current) } }
        _state.update { it.copy(unreadNotices = 0) }
    }

    override suspend fun invoices(): Result<List<InvoiceRecord>> = withToken { current ->
        val array = client.getArray("/api/app/invoices", current)
        (0 until array.length()).map { parseInvoice(array.getJSONObject(it)) }
    }

    override suspend fun applyInvoice(
        orderNo: String,
        titleType: String,
        titleName: String,
        taxNo: String?,
        email: String?
    ): Result<InvoiceRecord> = withToken { current ->
        val body = JSONObject()
            .put("orderNo", orderNo)
            .put("titleType", titleType)
            .put("titleName", titleName)
        taxNo?.takeIf { it.isNotBlank() }?.let { body.put("taxNo", it.trim()) }
        email?.takeIf { it.isNotBlank() }?.let { body.put("email", it.trim()) }
        parseInvoice(client.post("/api/app/invoices", body, current))
    }

    override suspend fun refunds(): Result<List<RefundRecord>> = withToken { current ->
        val array = client.getArray("/api/app/refunds", current)
        (0 until array.length()).map { parseRefund(array.getJSONObject(it)) }
    }

    override suspend fun applyRefund(orderNo: String, reason: String?): Result<RefundRecord> =
        withToken { current ->
            val body = JSONObject().put("orderNo", orderNo)
            reason?.takeIf { it.isNotBlank() }?.let { body.put("reason", it.trim()) }
            parseRefund(client.post("/api/app/refunds", body, current))
        }

    private fun parseVehicle(json: JSONObject) = Vehicle(
        id = json.optLong("id"),
        plateNo = json.optString("plateNo"),
        isDefault = json.optBoolean("default", json.optBoolean("isDefault", false))
    )

    private fun parseMonthlyCard(json: JSONObject) = MonthlyCard(
        id = json.optLong("id"),
        plateNo = json.optString("plateNo"),
        cardType = json.optString("cardType", "MONTH"),
        startTime = if (json.isNull("startTime")) null else json.optLong("startTime").takeIf { it > 0 },
        endTime = if (json.isNull("endTime")) null else json.optLong("endTime").takeIf { it > 0 },
        price = json.optDouble("price", 0.0),
        status = json.optString("status", "ACTIVE"),
        autoRenew = json.optBoolean("autoRenew", false),
        daysLeft = if (json.isNull("daysLeft")) null else json.optInt("daysLeft")
    )

    private fun parseNotice(json: JSONObject) = AppNotice(
        id = json.optLong("id"),
        type = json.optString("type"),
        title = json.optString("title"),
        content = json.optString("content"),
        relatedNo = json.optString("relatedNo").takeIf { it.isNotBlank() },
        read = json.optBoolean("read", false),
        createTime = json.optLong("createTime")
    )

    private fun parseInvoice(json: JSONObject) = InvoiceRecord(
        id = json.optLong("id"),
        orderNo = json.optString("orderNo"),
        plateNo = json.optString("plateNo").takeIf { it.isNotBlank() },
        amount = json.optDouble("amount", 0.0),
        titleType = json.optString("titleType", "PERSONAL"),
        titleName = json.optString("titleName"),
        taxNo = json.optString("taxNo").takeIf { it.isNotBlank() },
        email = json.optString("email").takeIf { it.isNotBlank() },
        status = json.optString("status"),
        remark = json.optString("remark").takeIf { it.isNotBlank() },
        createTime = json.optLong("createTime")
    )

    private fun parseRefund(json: JSONObject) = RefundRecord(
        orderNo = json.optString("orderNo"),
        refundNo = json.optString("refundNo"),
        amount = json.optDouble("amount", 0.0),
        reason = json.optString("reason").takeIf { it.isNotBlank() },
        status = json.optString("status"),
        remark = json.optString("remark").takeIf { it.isNotBlank() },
        createTime = json.optLong("createTime")
    )

    private fun encode(value: String): String =
        java.net.URLEncoder.encode(value, Charsets.UTF_8.name())

    // ---------------------------------------------------------------- 偏好

    override fun toggleFavorite(lotId: String) {
        var favorite = false
        _state.update { current ->
            val favorites = current.favorites.toMutableSet()
            favorite = favorites.add(lotId)
            if (!favorite) favorites.remove(lotId)
            current.copy(favorites = favorites)
        }
        scope.launch { store.setFavorite(lotId, favorite) }
    }

    override fun setVoiceGuidance(enabled: Boolean) = updateSettings { it.copy(voiceGuidance = enabled) }

    override fun setDistanceUnit(unit: DistanceUnit) = updateSettings { it.copy(distanceUnit = unit) }

    override fun setNotifications(enabled: Boolean) = updateSettings { it.copy(notifications = enabled) }

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        _state.update { it.copy(settings = transform(it.settings)) }
        preferences.saveSettings(_state.value.settings)
    }

    override fun close() {
        pollingJob?.cancel()
        scope.cancel()
    }

    // ---------------------------------------------------------------- 配置包解析

    private fun parseLots(json: JSONObject): List<ParkingLot> {
        val array = json.optJSONArray("lots") ?: return emptyList()
        val lots = mutableListOf<ParkingLot>()
        for (i in 0 until array.length()) {
            val lotJson = array.optJSONObject(i) ?: continue
            val lotId = lotJson.optString("id").takeIf { it.isNotBlank() } ?: continue
            val floors = mutableListOf<IndoorFloor>()
            val floorsArray = lotJson.optJSONArray("floors") ?: JSONArray()
            for (f in 0 until floorsArray.length()) {
                val floorJson = floorsArray.optJSONObject(f) ?: continue
                if (floorJson.optString("navStatus") != "PUBLISHED") continue
                floors += parseFloor(floorJson, f)
            }
            lots += ParkingLot(
                id = lotId,
                name = lotJson.optString("name"),
                address = lotJson.optString("address"),
                distanceMeters = 0,
                openHours = lotJson.optString("openHours"),
                priceDescription = lotJson.optString("priceDescription"),
                tags = lotJson.optJSONArray("tags")?.let { tags ->
                    List(tags.length()) { tags.optString(it) }.filter { it.isNotBlank() }
                } ?: emptyList(),
                latitude = lotJson.optDouble("latitude", 0.0),
                longitude = lotJson.optDouble("longitude", 0.0),
                entranceName = lotJson.optString("entranceName"),
                geoFenceMeters = lotJson.optInt("geoFenceMeters", 50),
                floors = floors,
                entryFloorId = lotJson.optString("entryFloorId").ifBlank { floors.firstOrNull()?.id.orEmpty() },
                navEnabled = lotJson.optBoolean("navEnabled", false)
            )
        }
        return lots
    }

    private fun parseFloor(json: JSONObject, index: Int): IndoorFloor {
        val floorId = json.optString("id").ifBlank { "F$index" }
        val nodesArray = json.optJSONArray("nodes") ?: JSONArray()
        val nodes = mutableListOf<MapNode>()
        var entryCode = ""
        var exitCode = ""
        for (i in 0 until nodesArray.length()) {
            val node = nodesArray.optJSONObject(i) ?: continue
            val code = node.optString("code").takeIf { it.isNotBlank() } ?: continue
            when (node.optString("type")) {
                "ENTRANCE" -> entryCode = code
                "EXIT" -> exitCode = code
            }
            nodes += MapNode(code, node.optDouble("x", 0.0).toFloat(), node.optDouble("y", 0.0).toFloat())
        }
        val nodeIds = nodes.map { it.id }.toSet()

        val edges = mutableListOf<MapEdge>()
        val edgesArray = json.optJSONArray("edges") ?: JSONArray()
        for (i in 0 until edgesArray.length()) {
            val edge = edgesArray.optJSONObject(i) ?: continue
            val from = edge.optString("from")
            val to = edge.optString("to")
            if (from in nodeIds && to in nodeIds) edges += MapEdge(from, to)
        }
        val nodeById = nodes.associateBy { it.id }
        val lanes = edges.mapNotNull { edge ->
            val from = nodeById[edge.from] ?: return@mapNotNull null
            val to = nodeById[edge.to] ?: return@mapNotNull null
            Lane(MapPoint(from.x, from.y), MapPoint(to.x, to.y), true)
        }

        val landmarks = mutableListOf<Landmark>()
        val pillars = mutableListOf<Pillar>()
        var elevatorX: Float? = null
        val landmarksArray = json.optJSONArray("landmarks") ?: JSONArray()
        for (i in 0 until landmarksArray.length()) {
            val item = landmarksArray.optJSONObject(i) ?: continue
            val type = item.optString("type").uppercase()
            val x = item.optDouble("x", 0.0).toFloat()
            val y = item.optDouble("y", 0.0).toFloat()
            if (type == "PILLAR") {
                pillars += Pillar(
                    x,
                    y,
                    item.optDouble("width", 1.6).toFloat(),
                    item.optDouble("height", 1.6).toFloat()
                )
                continue
            }
            val landmarkType = runCatching { LandmarkType.valueOf(type) }.getOrNull() ?: continue
            if (landmarkType == LandmarkType.ELEVATOR) elevatorX = x
            landmarks += Landmark(
                landmarkType,
                x,
                y,
                item.optString("label").ifBlank {
                    when (landmarkType) {
                        LandmarkType.ENTRANCE -> "入口"
                        LandmarkType.EXIT -> "出口"
                        LandmarkType.ELEVATOR -> "电梯厅"
                        LandmarkType.STAIRS -> "楼梯"
                    }
                }
            )
        }

        val beaconsArray = json.optJSONArray("beacons") ?: JSONArray()
        val beacons = mutableListOf<Beacon>()
        for (i in 0 until beaconsArray.length()) {
            val beacon = beaconsArray.optJSONObject(i) ?: continue
            val uuid = beacon.optString("uuid")
            val major = beacon.optInt("major")
            val minor = beacon.optInt("minor")
            beacons += Beacon(
                id = "${uuid}_${major}_${minor}",
                floorId = floorId,
                uuid = uuid,
                major = major,
                minor = minor,
                x = beacon.optDouble("x", 0.0).toFloat(),
                y = beacon.optDouble("y", 0.0).toFloat()
            )
        }

        val plan = json.optJSONObject("plan")
        val metersPerPx = plan?.optDouble("metersPerPx", 0.0)?.takeIf { it > 0 }?.toFloat()
        val planWidthPx = plan?.optInt("widthPx", 0)?.takeIf { it > 0 }
        val planHeightPx = plan?.optInt("heightPx", 0)?.takeIf { it > 0 }

        val spotsArray = json.optJSONArray("spots") ?: JSONArray()
        val spots = mutableListOf<Spot>()
        for (i in 0 until spotsArray.length()) {
            val item = spotsArray.optJSONObject(i) ?: continue
            val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
            spots += Spot(
                id = id,
                code = item.optString("code"),
                floorId = floorId,
                x = item.optDouble("x", 0.0).toFloat(),
                y = item.optDouble("y", 0.0).toFloat(),
                width = item.optDouble("width", 4.6).toFloat(),
                height = item.optDouble("height", 7.0).toFloat(),
                accessNodeId = item.optString("nodeCode").ifBlank { nodes.firstOrNull()?.id.orEmpty() },
                charging = item.optString("type") == "CHARGING",
                nearElevator = item.optBoolean("nearElevator", false),
                positionDesc = item.optString("positionDesc")
            )
        }

        val maxX = maxOf(
            60f,
            spots.maxOfOrNull { it.x + it.width }?.plus(5f) ?: 0f,
            nodes.maxOfOrNull { it.x }?.plus(5f) ?: 0f
        )
        val maxY = maxOf(
            40f,
            spots.maxOfOrNull { it.y + it.height }?.plus(5f) ?: 0f,
            nodes.maxOfOrNull { it.y }?.plus(5f) ?: 0f
        )
        val width = if (metersPerPx != null && planWidthPx != null) maxOf(planWidthPx * metersPerPx, maxX) else maxX
        val height = if (metersPerPx != null && planHeightPx != null) maxOf(planHeightPx * metersPerPx, maxY) else maxY

        val entryNode = json.optString("entryNodeCode").ifBlank {
            entryCode.ifBlank { nodes.firstOrNull()?.id.orEmpty() }
        }
        val exitNode = json.optString("exitNodeCode").ifBlank {
            exitCode.ifBlank { nodes.lastOrNull()?.id.orEmpty() }
        }

        return IndoorFloor(
            id = floorId,
            name = json.optString("name", floorId),
            width = width,
            height = height,
            spots = spots,
            lanes = lanes,
            pillars = pillars,
            landmarks = landmarks,
            nodes = nodes,
            edges = edges,
            beacons = beacons,
            entryNodeId = entryNode,
            exitNodeId = exitNode,
            elevatorX = elevatorX ?: width * 0.4f,
            sortOrder = json.optInt("sort", index),
            planImageUrl = plan?.optString("imageUrl")?.takeIf { it.isNotBlank() },
            planWidthPx = planWidthPx,
            planHeightPx = planHeightPx,
            metersPerPx = metersPerPx
        )
    }

    private fun parseBootstrapStatuses(json: JSONObject): Map<String, SpotStatus> {
        val statuses = mutableMapOf<String, SpotStatus>()
        val lots = json.optJSONArray("lots") ?: return statuses
        for (i in 0 until lots.length()) {
            val floors = lots.optJSONObject(i)?.optJSONArray("floors") ?: continue
            for (f in 0 until floors.length()) {
                val spots = floors.optJSONObject(f)?.optJSONArray("spots") ?: continue
                for (s in 0 until spots.length()) {
                    val spot = spots.optJSONObject(s) ?: continue
                    val id = spot.optString("id").takeIf { it.isNotBlank() } ?: continue
                    statuses[id] = parseSpotStatus(spot.optString("status"))
                }
            }
        }
        return statuses
    }

    private fun parseStatuses(json: JSONObject): Map<String, SpotStatus> {
        val statuses = mutableMapOf<String, SpotStatus>()
        val spots = json.optJSONArray("spots") ?: return statuses
        for (i in 0 until spots.length()) {
            val item = spots.optJSONObject(i) ?: continue
            val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
            statuses[id] = parseSpotStatus(item.optString("status"))
        }
        return statuses
    }

    private fun parseSpotStatus(raw: String): SpotStatus = when (raw) {
        "OCCUPIED" -> SpotStatus.OCCUPIED
        "RESERVED_OTHER" -> SpotStatus.RESERVED_OTHER
        "RESERVED_MINE" -> SpotStatus.RESERVED_MINE
        else -> SpotStatus.FREE
    }

    private fun parseReservation(json: JSONObject): Reservation? {
        val id = json.optString("id").takeIf { it.isNotBlank() } ?: return null
        return Reservation(
            id = id,
            lotId = json.optString("lotId"),
            lotName = json.optString("lotName"),
            floorId = json.optString("floorId"),
            floorName = json.optString("floorName"),
            spotId = json.optString("spotId"),
            spotCode = json.optString("spotCode"),
            createdAt = json.optLong("createdAt"),
            expiresAt = json.optLong("expiresAt"),
            status = runCatching { ReservationStatus.valueOf(json.optString("status")) }
                .getOrDefault(ReservationStatus.ACTIVE)
        )
    }

    private companion object {
        const val TAG = "RemoteParking"
        const val POLL_INTERVAL_MILLIS = 5_000L
        const val RESERVATION_POLL_EVERY = 6
    }
}
