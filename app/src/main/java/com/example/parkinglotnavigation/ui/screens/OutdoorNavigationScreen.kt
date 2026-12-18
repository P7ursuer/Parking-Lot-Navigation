package com.example.parkinglotnavigation.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.amap.api.navi.AMapNaviViewListener
import com.amap.api.navi.model.NaviLatLng
import com.example.parkinglotnavigation.data.DistanceUnit
import com.example.parkinglotnavigation.data.ParkingLot
import com.example.parkinglotnavigation.data.Reservation
import com.example.parkinglotnavigation.domain.AmapNavigation
import com.example.parkinglotnavigation.domain.AmapNaviManager
import com.example.parkinglotnavigation.domain.NaviState
import com.example.parkinglotnavigation.ui.components.AmapNaviViewContainer
import com.example.parkinglotnavigation.ui.components.AppTopBar
import com.example.parkinglotnavigation.ui.theme.Teal700
import com.example.parkinglotnavigation.util.GpsFix
import com.example.parkinglotnavigation.util.distanceMeters
import com.example.parkinglotnavigation.util.formatDistance
import com.example.parkinglotnavigation.util.rememberLocationService
import com.example.parkinglotnavigation.util.rememberVoiceGuidance
import kotlinx.coroutines.delay

/**
 * 室外导航（第一段导航）：驾车前往停车场入口，接近入口时通过地理围栏触发室内导航切换。
 *
 * 已正式接入高德导航 SDK（AMapNavi）：使用 AMapNaviView 展示真实地图与实时路线诱导，
 * 语音播报由高德内置语音提供；定位仍复用高德定位 SDK 做距离与地理围栏判断。
 */
@Composable
fun OutdoorNavigationScreen(
    lot: ParkingLot,
    reservation: Reservation?,
    voiceEnabled: Boolean,
    distanceUnit: DistanceUnit,
    onExit: () -> Unit,
    onEnterIndoor: () -> Unit
) {
    val context = LocalContext.current
    val voice = rememberVoiceGuidance()
    val locationService = rememberLocationService()
    val manager = remember { AmapNaviManager(context) }

    val fix by locationService.fix.collectAsState()
    val naviState by manager.state.collectAsState()

    var locationGranted by remember { mutableStateOf(hasLocationPermission(context)) }
    var showPermissionDialog by rememberSaveable { mutableStateOf(!locationGranted) }
    var fenceNotified by rememberSaveable { mutableStateOf(false) }
    var initialDistance by remember { mutableStateOf<Float?>(null) }
    var naviReady by remember { mutableStateOf(false) }
    var routeRequested by remember { mutableStateOf(false) }

    val currentOnExit = rememberUpdatedState(onExit)
    val naviViewListener = remember {
        object : AMapNaviViewListener {
            override fun onNaviSetting() {}
            override fun onNaviCancel() { currentOnExit.value() }
            override fun onNaviBackClick(): Boolean { currentOnExit.value(); return true }
            override fun onNaviMapMode(mode: Int) {}
            override fun onNaviTurnClick() {}
            override fun onNextRoadClick() {}
            override fun onScanViewButtonClick() {}
            override fun onLockMap(lock: Boolean) {}
            override fun onNaviViewLoaded() {}
            override fun onMapTypeChanged(type: Int) {}
            override fun onNaviViewShowMode(mode: Int) {}
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        locationGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }

    DisposableEffect(manager) {
        onDispose { manager.release() }
    }

    LaunchedEffect(locationGranted) {
        if (locationGranted) locationService.start() else locationService.stop()
    }

    // 初始化导航 SDK；权限授予后再初始化，语音开关随设置实时同步
    LaunchedEffect(locationGranted, voiceEnabled) {
        if (!locationGranted) {
            manager.stop()
            naviReady = false
        } else if (manager.navi == null) {
            naviReady = manager.init(voiceEnabled)
        } else {
            manager.setVoiceEnabled(voiceEnabled)
        }
    }

    // 到停车场入口的真实直线距离；定位失败或未定位时为 null
    val remaining: Float? = fix?.takeIf { it.hasFix }?.let {
        distanceMeters(it.latitude, it.longitude, lot.latitude, lot.longitude)
    }

    // 首次拿到定位时记录起点距离
    LaunchedEffect(remaining) {
        if (remaining != null && initialDistance == null) initialDistance = remaining
    }

    // 拿到首个 GPS 定位后，发起驾车算路（成功回调里自动开始导航）
    LaunchedEffect(fix, naviReady) {
        val f = fix?.takeIf { it.hasFix } ?: return@LaunchedEffect
        if (naviReady && !routeRequested) {
            routeRequested = true
            manager.startNavigate(
                NaviLatLng(f.latitude, f.longitude),
                NaviLatLng(lot.latitude, lot.longitude)
            )
        }
    }

    val inGeofence = remaining != null && remaining <= lot.geoFenceMeters
    val atEntrance = remaining != null && remaining <= 10f

    LaunchedEffect(inGeofence) {
        if (inGeofence && !fenceNotified) {
            fenceNotified = true
            if (voiceEnabled) voice.speak("您即将到达停车场入口，即将切换至室内导航")
        }
    }

    LaunchedEffect(atEntrance) {
        if (atEntrance) {
            manager.stop()
            delay(1_200)
            if (voiceEnabled) voice.speak("已进入停车场，为您切换至室内导航")
            onEnterIndoor()
        }
    }

    val enterIndoor = {
        manager.stop()
        onEnterIndoor()
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = "室外导航",
                subtitle = "前往 ${lot.entranceName}",
                onBack = onExit
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AmapNaviViewContainer(
                    viewListener = naviViewListener,
                    modifier = Modifier.fillMaxSize()
                )

                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(10.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = naviStatusText(fix, remaining, lot, naviState),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (reservation != null) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "目标车位 ${reservation.floorName} ${reservation.spotCode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Teal700
                            )
                        }
                    }
                }
            }

            if (fenceNotified) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFFF7E6)
                ) {
                    Text(
                        text = "您即将到达停车场入口，即将切换至室内导航。",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF92400E)
                    )
                }
                Spacer(Modifier.height(10.dp))
            }

            if (!locationGranted && !showPermissionDialog) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFEF3C7)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "定位权限未授权，无法获取实时位置。",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF92400E)
                        )
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }) { Text("去授权") }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            val naviError = naviState.initError ?: naviState.routeError
            if (naviError != null && locationGranted) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFEE2E2)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = naviError,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF991B1B)
                        )
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { AmapNavigation.openOutdoorNavigation(context, lot) }) {
                            Text("改用高德 App")
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = enterIndoor,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("进入停车场")
                }
            }
            Text(
                text = "已接入高德导航 SDK：实时路线诱导与语音播报；进入入口 ${lot.geoFenceMeters} 米范围后自动切换室内导航。",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDialog = false },
            title = { Text("位置信息使用说明") },
            text = {
                Text(
                    "室外导航与停车场入口地理围栏判断需要使用您的位置信息（GPS），位置数据仅用于本次导航，传输与存储均加密。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showPermissionDialog = false
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }) { Text("允许并继续") }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionDialog = false }) { Text("暂不授权") }
            }
        )
    }
}

private fun hasLocationPermission(context: android.content.Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

private fun naviStatusText(
    fix: GpsFix?,
    remaining: Float?,
    lot: ParkingLot,
    naviState: NaviState
): String {
    naviState.initError?.let { return it }
    naviState.routeError?.let { return it }
    return when {
        fix == null -> "正在初始化定位与导航…"
        !fix.hasFix -> "定位失败：${fix.errorInfo ?: "未知错误"}（错误码 ${fix.errorCode}）"
        remaining == null -> "已获取定位，正在规划路线…"
        remaining <= lot.geoFenceMeters -> "已进入入口 ${lot.geoFenceMeters} 米地理围栏，准备切换室内导航"
        else -> "距入口约 ${remaining.toInt()} 米 · 精度 ±${fix.accuracy.toInt()} 米"
    }
}
