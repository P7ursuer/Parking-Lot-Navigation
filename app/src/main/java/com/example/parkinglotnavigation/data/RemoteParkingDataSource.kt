package com.example.parkinglotnavigation.data

import android.util.Log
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
 * 后端数据源：登录、车位实时状态、预约全部走 server/ 里的 Ktor 接口。
 *
 * - 停车场元数据与车位编号由服务端下发，室内几何（车道/路网/车位坐标）仍取自本地，
 *   服务端只负责真实状态，UI 用同一套 [ParkingLot] 模型渲染。
 * - 每 5 秒轮询 /api/snapshot 获取最新车位状态与我的预约（替代 WebSocket）。
 */
class RemoteParkingDataSource(
    private val preferences: UserPreferences,
    private val baseUrl: String
) : ParkingDataSource {

    override val kind: DataSourceType = DataSourceType.REMOTE

    private val client = ApiClient(baseUrl)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val localLots = MockParkingData.lots()
    private var token: String? = preferences.token()
    private var pollingJob: Job? = null

    private val _state = MutableStateFlow(
        ParkingState(
            lots = localLots,
            spotStatuses = emptyMap(),
            reservations = emptyList(),
            favorites = preferences.favorites(),
            settings = preferences.settings(),
            user = preferences.user().takeIf { token != null }
        )
    )
    override val state: StateFlow<ParkingState> = _state.asStateFlow()

    private val _syncStatus = MutableStateFlow(if (token == null) SyncStatus.OFFLINE else SyncStatus.SYNCING)
    override val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    init {
        if (token != null) startPolling()
    }

    // ---------------------------------------------------------------- 轮询

    private fun startPolling() {
        if (pollingJob?.isActive == true) return
        pollingJob = scope.launch {
            while (isActive) {
                refreshOnce()
                delay(POLL_INTERVAL_MILLIS)
            }
        }
    }

    private suspend fun refreshOnce() {
        val current = token ?: return
        _syncStatus.value = SyncStatus.SYNCING
        try {
            val json = withContext(Dispatchers.IO) { client.get("/api/snapshot", current) }
            applySnapshot(json)
            _syncStatus.value = SyncStatus.ONLINE
        } catch (e: ApiError) {
            if (e.status == 401) {
                clearSession()
            } else {
                _syncStatus.value = SyncStatus.OFFLINE
            }
        } catch (e: Exception) {
            _syncStatus.value = SyncStatus.OFFLINE
        }
    }

    private fun applySnapshot(json: JSONObject) {
        val statuses = mutableMapOf<String, SpotStatus>()
        val geometry = localLots.associateBy { it.id }
        val parsedLots = mutableListOf<ParkingLot>()

        val lotsArray = json.optJSONArray("lots") ?: JSONArray()
        for (i in 0 until lotsArray.length()) {
            val lotJson = lotsArray.getJSONObject(i)
            val local = geometry[lotJson.optString("id")] ?: continue
            parsedLots += local.copy(
                name = lotJson.optString("name", local.name),
                address = lotJson.optString("address", local.address),
                distanceMeters = lotJson.optInt("distanceMeters", local.distanceMeters),
                openHours = lotJson.optString("openHours", local.openHours),
                priceDescription = lotJson.optString("priceDescription", local.priceDescription),
                tags = lotJson.optJSONArray("tags")?.let { array -> List(array.length()) { array.getString(it) } }
                    ?: local.tags,
                latitude = lotJson.optDouble("latitude", local.latitude),
                longitude = lotJson.optDouble("longitude", local.longitude),
                entranceName = lotJson.optString("entranceName", local.entranceName),
                geoFenceMeters = lotJson.optInt("geoFenceMeters", local.geoFenceMeters)
            )

            val floors = lotJson.optJSONArray("floors") ?: JSONArray()
            for (f in 0 until floors.length()) {
                val spots = floors.getJSONObject(f).optJSONArray("spots") ?: JSONArray()
                for (s in 0 until spots.length()) {
                    val spotJson = spots.getJSONObject(s)
                    val spotId = spotJson.optString("id")
                    if (spotId.isNotBlank()) {
                        statuses[spotId] = parseSpotStatus(spotJson.optString("status"))
                    }
                }
            }
        }

        val reservations = mutableListOf<Reservation>()
        val reservationsArray = json.optJSONArray("reservations") ?: JSONArray()
        for (i in 0 until reservationsArray.length()) {
            parseReservation(reservationsArray.getJSONObject(i))?.let { reservations += it }
        }

        _state.update { current ->
            current.copy(
                lots = parsedLots.ifEmpty { localLots },
                spotStatuses = statuses,
                reservations = reservations
            )
        }
    }

    // ---------------------------------------------------------------- 账号

    override suspend fun login(phone: String, code: String, method: LoginMethod): Result<UserSession> {
        return try {
            val body = JSONObject()
                .put("phone", phone)
                .put("code", code)
                .put("method", method.name)
            val json = withContext(Dispatchers.IO) { client.post("/api/auth/login", body) }
            val newToken = json.optString("token")
            if (newToken.isBlank()) throw ApiError(500, "登录响应缺少 token", null)
            token = newToken
            preferences.saveToken(newToken)
            val user = parseUser(json.getJSONObject("user"))
            preferences.saveUser(user)
            _state.update { it.copy(user = user) }
            startPolling()
            Result.success(user)
        } catch (e: Exception) {
            Log.e(TAG, "登录失败", e)
            Result.failure(
                if (e is ApiError) e
                else ApiError(0, "无法连接后端服务（$baseUrl）：${e.javaClass.simpleName}", null)
            )
        }
    }

    override suspend fun logout() {
        val current = token
        pollingJob?.cancel()
        pollingJob = null
        if (current != null) {
            runCatching { withContext(Dispatchers.IO) { client.post("/api/auth/logout", null, current) } }
        }
        clearSession()
    }

    private fun clearSession() {
        pollingJob?.cancel()
        pollingJob = null
        token = null
        preferences.saveToken(null)
        preferences.saveUser(null)
        _syncStatus.value = SyncStatus.OFFLINE
        _state.update { it.copy(user = null, reservations = emptyList()) }
    }

    private fun parseUser(json: JSONObject) = UserSession(
        phone = json.optString("phone"),
        nickname = json.optString("nickname", "车主"),
        method = runCatching { LoginMethod.valueOf(json.optString("method")) }
            .getOrDefault(LoginMethod.PHONE),
        loginAt = json.optLong("loginAt", System.currentTimeMillis())
    )

    // ---------------------------------------------------------------- 预约

    override suspend fun reserve(lotId: String, floorId: String, spotId: String): ReserveResult {
        val current = token ?: return ReserveResult.Failure("登录已失效，请重新登录")
        return try {
            val body = JSONObject()
                .put("lotId", lotId)
                .put("floorId", floorId)
                .put("spotId", spotId)
            val json = withContext(Dispatchers.IO) { client.post("/api/reservations", body, current) }
            val reservation = parseReservation(json) ?: return ReserveResult.Failure("预约结果解析失败")
            _state.update { state ->
                state.copy(
                    reservations = listOf(reservation) + state.reservations.filter { it.id != reservation.id },
                    spotStatuses = state.spotStatuses + (reservation.spotId to SpotStatus.RESERVED_MINE)
                )
            }
            refreshOnce()
            ReserveResult.Success(reservation)
        } catch (e: ApiError) {
            ReserveResult.Failure(e.message ?: "预约失败")
        } catch (e: Exception) {
            ReserveResult.Failure("网络异常，请确认后端服务已启动（$baseUrl）")
        }
    }

    override suspend fun cancelReservation(reservationId: String): Result<Unit> {
        val current = token ?: return Result.failure(ApiError(401, "登录已失效", "UNAUTHORIZED"))
        val spotId = _state.value.reservations.firstOrNull { it.id == reservationId }?.spotId
        return try {
            withContext(Dispatchers.IO) { client.delete("/api/reservations/$reservationId", current) }
            _state.update { state ->
                state.copy(
                    reservations = state.reservations.map {
                        if (it.id == reservationId) it.copy(status = ReservationStatus.CANCELLED) else it
                    },
                    spotStatuses = if (spotId == null) state.spotStatuses else state.spotStatuses + (spotId to SpotStatus.FREE)
                )
            }
            refreshOnce()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markArrived(reservationId: String): Result<Unit> {
        val current = token ?: return Result.failure(ApiError(401, "登录已失效", "UNAUTHORIZED"))
        val spotId = _state.value.reservations.firstOrNull { it.id == reservationId }?.spotId
        return try {
            withContext(Dispatchers.IO) { client.post("/api/reservations/$reservationId/arrive", null, current) }
            _state.update { state ->
                state.copy(
                    reservations = state.reservations.map {
                        if (it.id == reservationId) it.copy(status = ReservationStatus.ARRIVED) else it
                    },
                    spotStatuses = if (spotId == null) state.spotStatuses else state.spotStatuses + (spotId to SpotStatus.OCCUPIED)
                )
            }
            refreshOnce()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ---------------------------------------------------------------- 偏好（本地保存）

    override fun toggleFavorite(lotId: String) {
        _state.update { current ->
            val favorites = current.favorites.toMutableSet()
            if (!favorites.add(lotId)) favorites.remove(lotId)
            current.copy(favorites = favorites)
        }
        preferences.saveFavorites(_state.value.favorites)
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

    // ---------------------------------------------------------------- 解析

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
    }
}
