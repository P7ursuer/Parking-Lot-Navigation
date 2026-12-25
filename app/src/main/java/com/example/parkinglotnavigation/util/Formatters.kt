package com.example.parkinglotnavigation.util

import com.example.parkinglotnavigation.data.DistanceUnit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatDistance(meters: Int, unit: DistanceUnit): String =
    formatDistance(meters.toFloat(), unit)

fun formatDistance(meters: Float, unit: DistanceUnit): String {
    val safe = meters.coerceAtLeast(0f)
    return if (unit == DistanceUnit.KILOMETER) {
        if (safe < 1000f) {
            "${safe.toInt()} 米"
        } else {
            String.format(Locale.CHINA, "%.1f 公里", safe / 1000f)
        }
    } else {
        "${safe.toInt()} 米"
    }
}

/** 将剩余秒数格式化为“约 X 分钟” */
fun formatEta(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    return when {
        safe < 60 -> "约 ${safe} 秒"
        else -> "约 ${(safe + 59) / 60} 分钟"
    }
}

/** 剩余保留时间，形如 29:35 */
fun formatCountdown(millis: Long): String {
    val totalSeconds = (millis.coerceAtLeast(0) / 1000)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.CHINA, "%02d:%02d", minutes, seconds)
}

fun formatDateTime(timestamp: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(timestamp))

/** 日期，形如 2026-01-28；时间戳为空或 0 时返回占位 */
fun formatDate(timestamp: Long?): String =
    if (timestamp == null || timestamp <= 0) "--" else
        SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(timestamp))

fun formatMoney(value: Double): String = String.format(Locale.CHINA, "%.2f", value)

fun maskPhone(phone: String): String =
    if (phone.length >= 11) "${phone.take(3)}****${phone.takeLast(4)}" else phone

fun reservationStatusText(status: com.example.parkinglotnavigation.data.ReservationStatus): String =
    when (status) {
        com.example.parkinglotnavigation.data.ReservationStatus.ACTIVE -> "保留中"
        com.example.parkinglotnavigation.data.ReservationStatus.CANCELLED -> "已取消"
        com.example.parkinglotnavigation.data.ReservationStatus.EXPIRED -> "已超时释放"
        com.example.parkinglotnavigation.data.ReservationStatus.ARRIVED -> "已入场"
    }
