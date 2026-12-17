package com.example.parking.server

import kotlinx.serialization.Serializable

// ------------------------------------------------------------------ 请求 / 响应

@Serializable
data class SmsCodeRequest(val phone: String)

@Serializable
data class SmsCodeResponse(val code: String, val expiresInSeconds: Int)

@Serializable
data class LoginRequest(val phone: String, val code: String, val method: String = "PHONE")

@Serializable
data class UserDto(
    val phone: String,
    val nickname: String,
    val method: String,
    val loginAt: Long
)

@Serializable
data class LoginResponse(val token: String, val user: UserDto)

@Serializable
data class SpotDto(val id: String, val code: String, val status: String)

@Serializable
data class FloorDto(
    val id: String,
    val name: String,
    val totalSpots: Int,
    val freeSpots: Int,
    val spots: List<SpotDto>
)

@Serializable
data class LotDto(
    val id: String,
    val name: String,
    val address: String,
    val distanceMeters: Int,
    val openHours: String,
    val priceDescription: String,
    val tags: List<String>,
    val latitude: Double,
    val longitude: Double,
    val entranceName: String,
    val geoFenceMeters: Int,
    val entryFloorId: String,
    val totalSpots: Int,
    val freeSpots: Int,
    val floors: List<FloorDto>
)

@Serializable
data class ReservationDto(
    val id: String,
    val lotId: String,
    val lotName: String,
    val floorId: String,
    val floorName: String,
    val spotId: String,
    val spotCode: String,
    val createdAt: Long,
    val expiresAt: Long,
    val status: String
)

@Serializable
data class SnapshotResponse(
    val serverTime: Long,
    val lots: List<LotDto>,
    val reservations: List<ReservationDto>
)

@Serializable
data class ReserveRequest(val lotId: String, val floorId: String, val spotId: String)

@Serializable
data class ErrorResponse(val error: String, val code: String? = null)

@Serializable
data class HealthResponse(val status: String, val serverTime: Long, val version: String = "1.0.0")

// ------------------------------------------------------------------ 异常

/** 业务异常，由 StatusPages 统一转换为 JSON 错误响应 */
class ApiException(
    val status: Int,
    message: String,
    val code: String? = null
) : RuntimeException(message)

// ------------------------------------------------------------------ 常量

const val RESERVATION_HOLD_MILLIS: Long = 30 * 60 * 1000L
const val DEMO_SMS_CODE = "123456"
const val SESSION_TTL_MILLIS: Long = 30L * 24 * 60 * 60 * 1000L
