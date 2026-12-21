package com.example.parkinglotnavigation.domain

import android.content.Context
import com.amap.api.maps.MapsInitializer
import com.amap.api.navi.AMapNavi
import com.amap.api.navi.AMapNaviListener
import com.amap.api.navi.enums.NaviType
import com.amap.api.navi.enums.PathPlanningStrategy
import com.amap.api.navi.model.AMapCalcRouteResult
import com.amap.api.navi.model.AMapLaneInfo
import com.amap.api.navi.model.AMapModelCross
import com.amap.api.navi.model.AMapNaviCameraInfo
import com.amap.api.navi.model.AMapNaviCross
import com.amap.api.navi.model.AMapNaviLocation
import com.amap.api.navi.model.AMapNaviRouteNotifyData
import com.amap.api.navi.model.AMapNaviTrafficFacilityInfo
import com.amap.api.navi.model.AMapServiceAreaInfo
import com.amap.api.navi.model.AimLessModeCongestionInfo
import com.amap.api.navi.model.AimLessModeStat
import com.amap.api.navi.model.NaviInfo
import com.amap.api.navi.model.NaviLatLng
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 高德导航 SDK 的 UI 状态 */
data class NaviState(
    val initError: String? = null,
    val routeError: String? = null,
    val started: Boolean = false,
    val arrived: Boolean = false,
    val naviInfo: NaviInfo? = null
)

/**
 * 高德导航 SDK（AMapNavi）封装：负责隐私合规初始化、驾车算路、开始导航与资源释放。
 * 语音播报使用高德内置语音（setUseInnerVoice）。
 */
@Suppress("DEPRECATION")
class AmapNaviManager(private val context: Context) : AMapNaviListener {

    private val appContext = context.applicationContext

    private val _state = MutableStateFlow(NaviState())
    val state: StateFlow<NaviState> = _state.asStateFlow()

    var navi: AMapNavi? = null
        private set

    /** 初始化单例；重复调用幂等。返回是否初始化成功。 */
    fun init(voiceEnabled: Boolean): Boolean {
        if (navi != null) return true
        return try {
            // 隐私合规接口必须在 getInstance 之前调用
            MapsInitializer.updatePrivacyShow(appContext, true, true)
            MapsInitializer.updatePrivacyAgree(appContext, true)
            val instance = AMapNavi.getInstance(appContext)
            instance.addAMapNaviListener(this)
            instance.setUseInnerVoice(voiceEnabled)
            navi = instance
            _state.value = _state.value.copy(initError = null)
            true
        } catch (e: Exception) {
            _state.value = _state.value.copy(initError = "高德导航初始化失败：${e.message}")
            false
        }
    }

    fun setVoiceEnabled(enabled: Boolean) {
        navi?.setUseInnerVoice(enabled)
    }

    /** 以当前 GPS 为起点、停车场入口为终点发起驾车算路，算路成功后自动开始导航。 */
    fun startNavigate(start: NaviLatLng, end: NaviLatLng) {
        val n = navi ?: return
        _state.value = _state.value.copy(routeError = null, arrived = false)
        val ok = n.calculateDriveRoute(
            listOf(start),
            listOf(end),
            emptyList(),
            PathPlanningStrategy.DRIVING_DEFAULT
        )
        if (!ok) {
            _state.value = _state.value.copy(routeError = "算路请求失败")
        }
    }

    fun stop() {
        navi?.stopNavi()
        _state.value = _state.value.copy(started = false)
    }

    fun release() {
        navi?.let {
            it.removeAMapNaviListener(this)
            it.stopNavi()
        }
        navi = null
        try {
            AMapNavi.destroy()
        } catch (_: Exception) {
        }
    }

    // ---------------------------------------------------------------------
    // AMapNaviListener
    // ---------------------------------------------------------------------
    override fun onInitNaviSuccess() {}
    override fun onInitNaviFailure() {
        _state.value = _state.value.copy(initError = "导航初始化失败")
    }

    override fun onCalculateRouteSuccess(result: AMapCalcRouteResult) {
        val n = navi ?: return
        val started = n.startNavi(NaviType.GPS)
        _state.value = _state.value.copy(started = started, routeError = if (started) null else "导航启动失败")
    }

    override fun onCalculateRouteFailure(result: AMapCalcRouteResult) {
        val desc = result.errorDescription ?: result.errorDetail ?: "错误码 ${result.errorCode}"
        _state.value = _state.value.copy(routeError = "算路失败：$desc")
    }

    // 旧版回调（保留兼容）
    override fun onCalculateRouteSuccess(routeIds: IntArray) {}
    override fun onCalculateRouteFailure(errorCode: Int) {
        _state.value = _state.value.copy(routeError = "算路失败：错误码 $errorCode")
    }

    override fun onArriveDestination() {
        _state.value = _state.value.copy(arrived = true)
    }

    override fun onLocationChange(location: AMapNaviLocation?) {}

    override fun onNaviInfoUpdate(naviInfo: NaviInfo?) {
        _state.value = _state.value.copy(naviInfo = naviInfo)
    }

    override fun onStartNavi(type: Int) {}
    override fun onTrafficStatusUpdate() {}
    override fun onGetNavigationText(type: Int, text: String?) {}
    override fun onGetNavigationText(text: String?) {}
    override fun onEndEmulatorNavi() {}
    override fun onReCalculateRouteForYaw() {}
    override fun onReCalculateRouteForTrafficJam() {}
    override fun onArrivedWayPoint(wayID: Int) {}
    override fun onGpsOpenStatus(enabled: Boolean) {}
    override fun updateCameraInfo(cameraInfos: Array<AMapNaviCameraInfo>?) {}
    override fun updateIntervalCameraInfo(
        first: AMapNaviCameraInfo?,
        second: AMapNaviCameraInfo?,
        interval: Int
    ) {}
    override fun onServiceAreaUpdate(serviceAreaInfos: Array<AMapServiceAreaInfo>?) {}
    override fun showCross(cross: AMapNaviCross?) {}
    override fun hideCross() {}
    override fun showModeCross(cross: AMapModelCross?) {}
    override fun hideModeCross() {}
    override fun showLaneInfo(laneInfos: Array<AMapLaneInfo>?, data: ByteArray?, lane: ByteArray?) {}
    override fun showLaneInfo(laneInfo: AMapLaneInfo?) {}
    override fun hideLaneInfo() {}
    override fun notifyParallelRoad(status: Int) {}
    override fun OnUpdateTrafficFacility(facilities: Array<AMapNaviTrafficFacilityInfo>?) {}
    override fun OnUpdateTrafficFacility(facility: AMapNaviTrafficFacilityInfo?) {}
    override fun updateAimlessModeStatistics(stat: AimLessModeStat?) {}
    override fun updateAimlessModeCongestionInfo(info: AimLessModeCongestionInfo?) {}
    override fun onPlayRing(type: Int) {}
    override fun onNaviRouteNotify(notifyData: AMapNaviRouteNotifyData?) {}
    override fun onGpsSignalWeak(weak: Boolean) {}
}
