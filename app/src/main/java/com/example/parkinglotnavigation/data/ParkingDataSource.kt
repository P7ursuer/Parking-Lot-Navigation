package com.example.parkinglotnavigation.data

import kotlinx.coroutines.flow.StateFlow

/** 与后台的连接状态 */
enum class SyncStatus { SYNCING, ONLINE, OFFLINE }

sealed interface ReserveResult {
    data class Success(val reservation: Reservation) : ReserveResult
    data class Failure(val message: String) : ReserveResult
}

/**
 * 停车场数据源抽象：所有车场、楼层、车位几何与状态均来自后台配置包与状态包，
 * 客户端不内置任何车场数据。
 */
interface ParkingDataSource {

    val state: StateFlow<ParkingState>

    val syncStatus: StateFlow<SyncStatus>

    suspend fun login(phone: String, code: String, method: LoginMethod): Result<UserSession>

    suspend fun loginWithPassword(username: String, password: String): Result<UserSession>

    suspend fun register(
        username: String,
        password: String,
        captchaKey: String,
        captchaCode: String
    ): Result<UserSession>

    suspend fun fetchCaptcha(): Result<CaptchaChallenge>

    suspend fun logout()

    suspend fun reserve(lotId: String, floorId: String, spotId: String): ReserveResult

    suspend fun cancelReservation(reservationId: String): Result<Unit>

    /** 确认入场：到达车位后提交车牌，后台写入场记录并生成停车订单 */
    suspend fun enterParking(reservationId: String, plateNo: String): Result<Unit>

    /** 按车牌查询停车订单（缴费页） */
    suspend fun loadOrders(plateNo: String): Result<List<ParkingOrder>>

    /** 在线支付已结算订单 */
    suspend fun payOrder(orderNo: String, channel: String): Result<ParkingOrder>

    fun toggleFavorite(lotId: String)

    fun setVoiceGuidance(enabled: Boolean)

    fun setDistanceUnit(unit: DistanceUnit)

    fun setNotifications(enabled: Boolean)

    fun close()
}
