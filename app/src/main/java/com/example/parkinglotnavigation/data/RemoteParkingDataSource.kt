package com.example.parkinglotnavigation.data

import android.content.Context
import android.util.Log
import com.example.parkinglotnavigation.data.local.CachedFloorEntity
import com.example.parkinglotnavigation.data.local.CachedLotEntity
import com.example.parkinglotnavigation.data.local.CachedSpotEntity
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
 * 后台数据源：登录、车位实时状态、预约全部走「停车场后台管理系统」的 /api/app 接口
 * （Spring Boot + MySQL，默认 8080 端口）。
 *
 * - 车场/楼层/车位状态由后台下发并写入 Room 缓存，断网时先展示上次快照；
 * - 室内几何（车道、路网、车位坐标）仍取自本地 [MockParkingData]，两边共用同一套车位主键；
 * - 每 5 秒轮询 /api/app/snapshot 获取最新状态与我的预约。
 */
class RemoteParkingDataSource(
    context: Context,
    private val preferences: UserPreferences,
    private val baseUrl: String
) : ParkingDataSource {

    override val kind: DataSourceType = DataSourceType.REMOTE

    private val client = ApiClient(baseUrl)
    private val store = ParkingLocalStore(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val localLots = MockParkingData.lots()
    private var token: String? = preferences.token()
    private var pollingJob: Job? = null

    private val _state = MutableStateFlow(
        ParkingState(
            lots = localLots,
            spotStatuses = emptyMap(),
            reservations = emptyList(),
            favorites = emptySet(),
            settings = preferences.settings(),
            user = preferences.user().takeIf { token != null }
        )
    )
    override val state: StateFlow<ParkingState> = _state.asStateFlow()

    private val _syncStatus = MutableStateFlow(if (token == null) SyncStatus.OFFLINE else SyncStatus.SYNCING)
    override val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    init {
        scope.launch { restoreCache() }
        if (token != null) startPolling()
    }

    // ---------------------------------------------------------------- 离线缓存

    /** 启动时先用 Room 里的上次快照与预约渲染，随后由轮询覆盖 */
    private suspend fun restoreCache() {
        val favorites = store.favorites()
        _state.update { it.copy(favorites = favorites) }

        if (_state.value.spotStatuses.isNotEmpty()) return
        val cachedLots = store.cachedLots()
        val cachedSpots = store.cachedSpots()
        val reservations = store.reservations(DataSourceType.REMOTE)
        if (cachedLots.isEmpty() && reservations.isEmpty()) return

        val geometry = localLots.associateBy { it.id }
        val restoredLots = cachedLots.mapNotNull { cached ->
            geometry[cached.id]?.let { local ->
                local.copy(
                    name = cached.name,
                    address = cached.address,
                    distanceMeters = cached.distanceMeters,
                    openHours = cached.openHours,
                    priceDescription = cached.priceDescription,
                    tags = cached.tags.split("|").filter { it.isNotBlank() }.ifEmpty { local.tags },
                    latitude = cached.latitude,
                    longitude = cached.longitude,
                    entranceName = cached.entranceName,
                    geoFenceMeters = cached.geoFenceMeters,
                    entryFloorId = cached.entryFloorId
                )
            }
        }
        val statuses = cachedSpots.associate { spot ->
            spot.id to runCatching { SpotStatus.valueOf(spot.status) }.getOrDefault(SpotStatus.FREE)
        }
        _state.update {
            it.copy(
                lots = restoredLots.ifEmpty { localLots },
                spotStatuses = statuses,
                reservations = reservations
            )
        }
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
            val json = withContext(Dispatchers.IO) { client.get("/api/app/snapshot", current) }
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

    private suspend fun applySnapshot(json: JSONObject) {
        val now = System.currentTimeMillis()
        val geometry = localLots.associateBy { it.id }
        val statuses = mutableMapOf<String, SpotStatus>()
        val parsedLots = mutableListOf<ParkingLot>()
        val cachedLots = mutableListOf<CachedLotEntity>()
        val cachedFloors = mutableListOf<CachedFloorEntity>()
        val cachedSpots = mutableListOf<CachedSpotEntity>()

        val lotsArray = json.optJSONArray("lots") ?: JSONArray()
        for (i in 0 until lotsArray.length()) {
            val lotJson = lotsArray.getJSONObject(i)
            val local = geometry[lotJson.optString("id")] ?: continue
            val lot = local.copy(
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
                geoFenceMeters = lotJson.optInt("geoFenceMeters", local.geoFenceMeters),
                entryFloorId = lotJson.optString("entryFloorId", local.entryFloorId)
            )
            parsedLots += lot
            cachedLots += CachedLotEntity(
                id = lot.id,
                name = lot.name,
                address = lot.address,
                openHours = lot.openHours,
                priceDescription = lot.priceDescription,
                tags = lot.tags.joinToString("|"),
                latitude = lot.latitude,
                longitude = lot.longitude,
                entranceName = lot.entranceName,
                geoFenceMeters = lot.geoFenceMeters,
                distanceMeters = lot.distanceMeters,
                entryFloorId = lot.entryFloorId,
                updatedAt = now
            )

            val floorsArray = lotJson.optJSONArray("floors") ?: JSONArray()
            for (f in 0 until floorsArray.length()) {
                val floorJson = floorsArray.getJSONObject(f)
                val floorId = floorJson.optString("id").takeIf { it.isNotBlank() } ?: continue
                val localFloor = local.floors.firstOrNull { it.id == floorId }
                val floorName = floorJson.optString("name", localFloor?.name ?: floorId)
                val spotsArray = floorJson.optJSONArray("spots") ?: JSONArray()
                var freeSpots = 0
                for (s in 0 until spotsArray.length()) {
                    val spotJson = spotsArray.getJSONObject(s)
                    val spotId = spotJson.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val status = parseSpotStatus(spotJson.optString("status"))
                    statuses[spotId] = status
                    if (status == SpotStatus.FREE) freeSpots++
                    cachedSpots += CachedSpotEntity(
                        id = spotId,
                        lotId = lot.id,
                        floorId = floorId,
                        code = spotJson.optString("code"),
                        status = status.name,
                        updatedAt = now
                    )
                }
                cachedFloors += CachedFloorEntity(
                    lotId = lot.id,
                    id = floorId,
                    name = floorName,
                    totalSpots = spotsArray.length(),
                    freeSpots = freeSpots,
                    sortOrder = f
                )
            }
        }

        val reservations = mutableListOf<Reservation>()
        val reservationsArray = json.optJSONArray("reservations") ?: JSONArray()
        for (i in 0 until reservationsArray.length()) {
            parseReservation(reservationsArray.getJSONObject(i))?.let { reservations += it }
        }

        _state.update { current ->
            current.copy(
                // 后台尚未配置对应车场时保留本地数据，避免把车位全部误判为空闲
                lots = parsedLots.ifEmpty { current.lots },
                spotStatuses = if (parsedLots.isEmpty()) current.spotStatuses else statuses,
                reservations = reservations
            )
        }

        if (parsedLots.isNotEmpty()) {
            store.saveSnapshot(cachedLots, cachedFloors, cachedSpots)
            store.replaceReservations(DataSourceType.REMOTE, reservations)
        }
    }

    // ---------------------------------------------------------------- 账号

    override suspend fun login(phone: String, code: String, method: LoginMethod): Result<UserSession> {
        return try {
            val body = JSONObject()
                .put("phone", phone)
                .put("code", code)
                .put("method", method.name)
            val json = withContext(Dispatchers.IO) { client.post("/api/app/auth/login", body) }
            val newToken = json.optString("token")
            if (newToken.isBlank()) throw ApiError(500, "登录响应缺少 token", null)
            token = newToken
            preferences.saveToken(newToken)
            val user = parseUser(json.getJSONObject("user"))
            preferences.saveUser(user)
            // 换账号登录时清掉上一个账号的预约缓存，避免离线首屏串号
            store.replaceReservations(DataSourceType.REMOTE, emptyList())
            _state.update { it.copy(user = user, reservations = emptyList()) }
            startPolling()
            Result.success(user)
        } catch (e: Exception) {
            Log.e(TAG, "登录失败", e)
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
        preferences.saveToken(null)
        preferences.saveUser(null)
        _syncStatus.value = SyncStatus.OFFLINE
        _state.update { it.copy(user = null, reservations = emptyList()) }
        scope.launch { store.replaceReservations(DataSourceType.REMOTE, emptyList()) }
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
            val json = withContext(Dispatchers.IO) { client.post("/api/app/reservations", body, current) }
            val reservation = parseReservation(json) ?: return ReserveResult.Failure("预约结果解析失败")
            _state.update { state ->
                state.copy(
                    reservations = listOf(reservation) + state.reservations.filter { it.id != reservation.id },
                    spotStatuses = state.spotStatuses + (reservation.spotId to SpotStatus.RESERVED_MINE)
                )
            }
            store.upsertReservation(DataSourceType.REMOTE, reservation)
            refreshOnce()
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
            withContext(Dispatchers.IO) { client.post("/api/app/reservations/$reservationId/arrive", null, current) }
            _state.update { state ->
                state.copy(
                    reservations = state.reservations.map {
                        if (it.id == reservationId) it.copy(status = ReservationStatus.ARRIVED) else it
                    },
                    spotStatuses = if (spotId == null) state.spotStatuses else state.spotStatuses + (spotId to SpotStatus.OCCUPIED)
                )
            }
            store.updateReservationStatus(reservationId, ReservationStatus.ARRIVED)
            refreshOnce()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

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
