package com.example.parkinglotnavigation.data

import kotlinx.coroutines.flow.StateFlow

/** 与后端的连接状态，本地演示数据源固定为 [SyncStatus.LOCAL] */
enum class SyncStatus { LOCAL, SYNCING, ONLINE, OFFLINE }

sealed interface ReserveResult {
    data class Success(val reservation: Reservation) : ReserveResult
    data class Failure(val message: String) : ReserveResult
}

/**
 * 停车场数据源抽象：本地演示数据（[ParkingRepository]）与后端接口（[RemoteParkingDataSource]）实现同一套行为，
 * UI 只依赖该接口，可在设置页运行时切换。
 */
interface ParkingDataSource {

    val kind: DataSourceType

    val state: StateFlow<ParkingState>

    val syncStatus: StateFlow<SyncStatus>

    suspend fun login(phone: String, code: String, method: LoginMethod): Result<UserSession>

    suspend fun logout()

    suspend fun reserve(lotId: String, floorId: String, spotId: String): ReserveResult

    suspend fun cancelReservation(reservationId: String): Result<Unit>

    suspend fun markArrived(reservationId: String): Result<Unit>

    fun toggleFavorite(lotId: String)

    fun setVoiceGuidance(enabled: Boolean)

    fun setDistanceUnit(unit: DistanceUnit)

    fun setNotifications(enabled: Boolean)

    fun close()
}
