package com.example.parkinglotnavigation.util

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.amap.api.location.AMapLocation
import com.amap.api.location.AMapLocationClient
import com.amap.api.location.AMapLocationClientOption
import com.amap.api.location.AMapLocationListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** 一次 GPS 定位结果 */
data class GpsFix(
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val errorCode: Int = 0,
    val errorInfo: String? = null
) {
    val hasFix: Boolean get() = errorCode == 0
}

/**
 * 高德定位封装：负责隐私合规初始化、持续定位与结果分发。
 * 仅在用户授权定位权限后调用 [start]，并记得在页面销毁时调用 [stop]。
 */
class LocationService(context: Context) {

    private val appContext = context.applicationContext
    private var client: AMapLocationClient? = null

    private val _fix = MutableStateFlow<GpsFix?>(null)
    val fix: StateFlow<GpsFix?> = _fix.asStateFlow()

    private val listener = AMapLocationListener { location ->
        _fix.value = when {
            location == null -> GpsFix(0.0, 0.0, 0f, errorCode = -1, errorInfo = "定位返回为空")
            location.errorCode == 0 -> GpsFix(location.latitude, location.longitude, location.accuracy)
            else -> GpsFix(0.0, 0.0, 0f, errorCode = location.errorCode, errorInfo = location.errorInfo)
        }
    }

    fun start() {
        if (client != null) return
        // 隐私合规接口必须在实例化 AMapLocationClient 之前调用
        AMapLocationClient.updatePrivacyShow(appContext, true, true)
        AMapLocationClient.updatePrivacyAgree(appContext, true)

        val created = try {
            AMapLocationClient(appContext)
        } catch (e: Exception) {
            null
        }
        if (created == null) {
            _fix.value = GpsFix(0.0, 0.0, 0f, errorCode = -1, errorInfo = "定位服务初始化失败")
            return
        }
        created.setLocationListener(listener)
        val option = AMapLocationClientOption().apply {
            locationMode = AMapLocationClientOption.AMapLocationMode.Hight_Accuracy
            interval = 2000L
            isOnceLocation = false
        }
        created.setLocationOption(option)
        created.startLocation()
        client = created
    }

    fun stop() {
        client?.stopLocation()
        client?.onDestroy()
        client = null
    }
}

@Composable
fun rememberLocationService(): LocationService {
    val context = LocalContext.current
    val service = remember { LocationService(context) }
    DisposableEffect(service) {
        onDispose { service.stop() }
    }
    return service
}

/** 计算两个经纬度之间的球面距离（米），用于地理围栏与剩余距离判断 */
fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
    val earthRadius = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
        sin(dLon / 2) * sin(dLon / 2)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    return (earthRadius * c).toFloat()
}
