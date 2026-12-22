package com.example.parkinglotnavigation.data

import android.content.Context
import com.example.parkinglotnavigation.data.local.ParkingLocalStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.random.Random

/**
 * 本地演示数据源：未启动后台管理系统时使用。
 *
 * 车位状态模拟刷新、预约生命周期仍在本地完成，但预约与收藏已经落到 Room 数据库
 * （[ParkingLocalStore]），不再把整份状态序列化成 JSON 塞进 SharedPreferences。
 */
class ParkingRepository(context: Context) : ParkingDataSource {

    override val kind: DataSourceType = DataSourceType.LOCAL

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val userPrefs = UserPreferences(context)
    private val store = ParkingLocalStore(context)
    private val lots: List<ParkingLot> = MockParkingData.lots()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow(
        ParkingState(
            lots = lots,
            spotStatuses = MockParkingData.initialStatuses(lots),
            reservations = emptyList(),
            favorites = emptySet(),
            settings = userPrefs.settings(),
            user = userPrefs.user()
        )
    )
    override val state: StateFlow<ParkingState> = _state.asStateFlow()

    private val _syncStatus = MutableStateFlow(SyncStatus.LOCAL)
    override val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    init {
        scope.launch { restoreLocalData() }
        // 车位状态实时刷新：每 5 秒同步一次，满足“刷新延迟 ≤ 5 秒”的要求
        scope.launch {
            while (isActive) {
                delay(5_000)
                simulateSpotChanges()
            }
        }
        // 预约超时自动释放
        scope.launch {
            while (isActive) {
                delay(1_000)
                releaseExpiredReservations()
            }
        }
    }

    /** 从 Room 读取收藏与历史预约，首次启动时写入两条演示记录 */
    private suspend fun restoreLocalData() {
        store.expireReservations(DataSourceType.LOCAL)
        if (store.reservationCount(DataSourceType.LOCAL) == 0 && !prefs.getBoolean(KEY_SEEDED, false)) {
            seedHistory().forEach { store.upsertReservation(DataSourceType.LOCAL, it) }
            prefs.edit().putBoolean(KEY_SEEDED, true).apply()
        }
        val reservations = store.reservations(DataSourceType.LOCAL)
        val favorites = store.favorites()
        val now = System.currentTimeMillis()
        _state.update { current ->
            val statuses = current.spotStatuses.toMutableMap()
            reservations
                .filter { it.status == ReservationStatus.ACTIVE && it.expiresAt > now }
                .forEach { statuses[it.spotId] = SpotStatus.RESERVED_MINE }
            current.copy(reservations = reservations, favorites = favorites, spotStatuses = statuses)
        }
    }

    // ---------------------------------------------------------------- 账号

    override suspend fun login(phone: String, code: String, method: LoginMethod): Result<UserSession> {
        val session = UserSession(
            phone = phone,
            nickname = if (method == LoginMethod.WECHAT) "微信用户" else "车主${phone.takeLast(4)}",
            method = method,
            loginAt = System.currentTimeMillis()
        )
        userPrefs.saveUser(session)
        _state.update { it.copy(user = session) }
        return Result.success(session)
    }

    override suspend fun logout() {
        userPrefs.saveUser(null)
        _state.update { it.copy(user = null) }
    }

    // ---------------------------------------------------------------- 收藏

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

    // ---------------------------------------------------------------- 设置

    override fun setVoiceGuidance(enabled: Boolean) = updateSettings { it.copy(voiceGuidance = enabled) }

    override fun setDistanceUnit(unit: DistanceUnit) = updateSettings { it.copy(distanceUnit = unit) }

    override fun setNotifications(enabled: Boolean) = updateSettings { it.copy(notifications = enabled) }

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        _state.update { it.copy(settings = transform(it.settings)) }
        userPrefs.saveSettings(_state.value.settings)
    }

    // ---------------------------------------------------------------- 预约

    override suspend fun reserve(lotId: String, floorId: String, spotId: String): ReserveResult {
        val snapshot = _state.value
        val lot = snapshot.lots.firstOrNull { it.id == lotId }
            ?: return ReserveResult.Failure("停车场不存在")
        val floor = lot.floors.firstOrNull { it.id == floorId }
            ?: return ReserveResult.Failure("楼层不存在")
        val spot = floor.spots.firstOrNull { it.id == spotId }
            ?: return ReserveResult.Failure("车位不存在")

        val existing = snapshot.activeReservation(lotId)
        if (existing != null) {
            return if (existing.spotId == spotId) {
                ReserveResult.Success(existing)
            } else {
                ReserveResult.Failure("您已预约了 ${existing.spotCode}，请先取消原预约")
            }
        }
        if (snapshot.statusOf(spotId) != SpotStatus.FREE) {
            return ReserveResult.Failure("车位 ${spot.code} 刚刚被占用，请选择其他车位")
        }

        val now = System.currentTimeMillis()
        val reservation = Reservation(
            id = UUID.randomUUID().toString(),
            lotId = lot.id,
            lotName = lot.name,
            floorId = floor.id,
            floorName = floor.name,
            spotId = spot.id,
            spotCode = spot.code,
            createdAt = now,
            expiresAt = now + RESERVATION_HOLD_MILLIS,
            status = ReservationStatus.ACTIVE
        )
        _state.update {
            it.copy(
                reservations = listOf(reservation) + it.reservations,
                spotStatuses = it.spotStatuses + (spot.id to SpotStatus.RESERVED_MINE)
            )
        }
        store.upsertReservation(DataSourceType.LOCAL, reservation)
        return ReserveResult.Success(reservation)
    }

    override suspend fun cancelReservation(reservationId: String): Result<Unit> {
        var cancelled: Reservation? = null
        _state.update { current ->
            val target = current.reservations.firstOrNull { it.id == reservationId } ?: return@update current
            if (target.status != ReservationStatus.ACTIVE) return@update current
            cancelled = target
            current.copy(
                reservations = current.reservations.map {
                    if (it.id == reservationId) it.copy(status = ReservationStatus.CANCELLED) else it
                },
                spotStatuses = current.spotStatuses + (target.spotId to SpotStatus.FREE)
            )
        }
        cancelled?.let { store.updateReservationStatus(it.id, ReservationStatus.CANCELLED) }
        return Result.success(Unit)
    }

    /** 到达车位后视为已入场使用 */
    override suspend fun markArrived(reservationId: String): Result<Unit> {
        var arrived: Reservation? = null
        _state.update { current ->
            val target = current.reservations.firstOrNull { it.id == reservationId } ?: return@update current
            arrived = target
            current.copy(
                reservations = current.reservations.map {
                    if (it.id == reservationId) it.copy(status = ReservationStatus.ARRIVED) else it
                },
                spotStatuses = current.spotStatuses + (target.spotId to SpotStatus.OCCUPIED)
            )
        }
        arrived?.let { store.updateReservationStatus(it.id, ReservationStatus.ARRIVED) }
        return Result.success(Unit)
    }

    override fun close() {
        scope.cancel()
    }

    // ---------------------------------------------------------------- 模拟数据变化

    private fun simulateSpotChanges() {
        val now = System.currentTimeMillis()
        _state.update { current ->
            val protectedSpots = current.reservations
                .filter { it.status == ReservationStatus.ACTIVE && it.expiresAt > now }
                .map { it.spotId }
                .toSet()
            val statuses = current.spotStatuses.toMutableMap()
            val freePerFloor = mutableMapOf<String, Int>()
            current.lots.forEach { lot ->
                lot.floors.forEach { floor ->
                    freePerFloor[floor.id] = floor.spots.count { statuses[it.id] == SpotStatus.FREE }
                }
            }
            val flippable = statuses.filter { (id, status) ->
                id !in protectedSpots && (status == SpotStatus.FREE || status == SpotStatus.OCCUPIED)
            }.keys.toList()
            val floorOfSpot = mutableMapOf<String, String>()
            current.lots.forEach { lot ->
                lot.floors.forEach { floor -> floor.spots.forEach { floorOfSpot[it.id] = floor.id } }
            }

            repeat(3) {
                val spotId = flippable.randomOrNull(Random.Default) ?: return@repeat
                val status = statuses[spotId] ?: return@repeat
                val floorId = floorOfSpot[spotId] ?: return@repeat
                if (status == SpotStatus.FREE) {
                    if ((freePerFloor[floorId] ?: 0) > 5) {
                        statuses[spotId] = SpotStatus.OCCUPIED
                        freePerFloor[floorId] = (freePerFloor[floorId] ?: 0) - 1
                    }
                } else {
                    statuses[spotId] = SpotStatus.FREE
                    freePerFloor[floorId] = (freePerFloor[floorId] ?: 0) + 1
                }
            }
            current.copy(spotStatuses = statuses)
        }
    }

    private fun releaseExpiredReservations() {
        val now = System.currentTimeMillis()
        val expired = _state.value.reservations.filter {
            it.status == ReservationStatus.ACTIVE && it.expiresAt <= now
        }
        if (expired.isEmpty()) return
        val expiredIds = expired.map { it.id }.toSet()
        _state.update { current ->
            val statuses = current.spotStatuses.toMutableMap()
            expired.forEach { reservation ->
                if (statuses[reservation.spotId] == SpotStatus.RESERVED_MINE) {
                    statuses[reservation.spotId] = SpotStatus.FREE
                }
            }
            current.copy(
                reservations = current.reservations.map {
                    if (it.id in expiredIds) it.copy(status = ReservationStatus.EXPIRED) else it
                },
                spotStatuses = statuses
            )
        }
        scope.launch { store.expireReservations(DataSourceType.LOCAL) }
    }

    /** 首次启动时写入两条历史记录，便于演示“预约记录” */
    private fun seedHistory(): List<Reservation> {
        val lot = lots.firstOrNull() ?: return emptyList()
        val floor = lot.floors.firstOrNull() ?: return emptyList()
        val now = System.currentTimeMillis()
        val first = floor.spots.getOrNull(4) ?: return emptyList()
        val second = floor.spots.getOrNull(9) ?: return emptyList()
        return listOf(
            Reservation(
                id = "seed-1",
                lotId = lot.id,
                lotName = lot.name,
                floorId = floor.id,
                floorName = floor.name,
                spotId = first.id,
                spotCode = first.code,
                createdAt = now - 26 * 60 * 60 * 1000L,
                expiresAt = now - 26 * 60 * 60 * 1000L + RESERVATION_HOLD_MILLIS,
                status = ReservationStatus.ARRIVED
            ),
            Reservation(
                id = "seed-2",
                lotId = lot.id,
                lotName = lot.name,
                floorId = floor.id,
                floorName = floor.name,
                spotId = second.id,
                spotCode = second.code,
                createdAt = now - 50 * 60 * 60 * 1000L,
                expiresAt = now - 50 * 60 * 60 * 1000L + RESERVATION_HOLD_MILLIS,
                status = ReservationStatus.EXPIRED
            )
        )
    }

    private companion object {
        const val PREFS = "parking_lot_navigation"
        const val KEY_SEEDED = "demo_history_seeded"
    }
}
