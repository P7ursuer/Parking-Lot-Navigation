package com.example.parkinglotnavigation.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.parkinglotnavigation.data.DistanceUnit
import com.example.parkinglotnavigation.data.ParkingLot
import com.example.parkinglotnavigation.data.Reservation
import com.example.parkinglotnavigation.domain.AmapNavigation
import com.example.parkinglotnavigation.ui.components.AppTopBar
import com.example.parkinglotnavigation.ui.components.OutdoorRouteMap
import com.example.parkinglotnavigation.ui.theme.Teal100
import com.example.parkinglotnavigation.ui.theme.Teal700
import com.example.parkinglotnavigation.util.formatDistance
import com.example.parkinglotnavigation.util.formatEta
import com.example.parkinglotnavigation.util.rememberVoiceGuidance
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val OUTDOOR_TOTAL_DISTANCE = 1800f

/**
 * 室外导航（第一段导航）：驾车前往停车场入口，接近入口时通过地理围栏触发室内导航切换。
 * 演示环境使用模拟轨迹；正式环境接入高德 SDK / 系统定位。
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

    var remaining by rememberSaveable { mutableStateOf(OUTDOOR_TOTAL_DISTANCE) }
    var fenceNotified by rememberSaveable { mutableStateOf(false) }
    var showPermissionDialog by rememberSaveable { mutableStateOf(true) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { /* 演示环境即使拒绝授权也继续使用模拟轨迹 */ }

    LaunchedEffect(Unit) {
        while (remaining > 0f) {
            delay(400)
            remaining = (remaining - 45f).coerceAtLeast(0f)
        }
    }

    val inGeofence = remaining <= lot.geoFenceMeters
    val atEntrance = remaining <= 10f

    LaunchedEffect(inGeofence) {
        if (inGeofence && !fenceNotified) {
            fenceNotified = true
            if (voiceEnabled) voice.speak("您即将到达停车场入口，即将切换至室内导航")
        }
    }

    LaunchedEffect(atEntrance) {
        if (atEntrance) {
            delay(1_200)
            if (voiceEnabled) voice.speak("已进入停车场，为您切换至室内导航")
            onEnterIndoor()
        }
    }

    val progress = (1f - remaining / OUTDOOR_TOTAL_DISTANCE).coerceIn(0f, 1f)
    val etaSeconds = (remaining / 8f).roundToInt()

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
                    .padding(12.dp)
            ) {
                OutdoorRouteMap(
                    progress = progress,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(20.dp))
                )

                Card(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(
                            text = formatDistance(remaining, distanceUnit),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "预计 ${formatEta(etaSeconds)} · 目的地 ${lot.entranceName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (reservation != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "目标车位 ${reservation.floorName} ${reservation.spotCode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Teal700
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(10.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                ) {
                    Text(
                        text = "演示模式：使用模拟行驶轨迹，接近入口 ${lot.geoFenceMeters} 米内自动切换室内导航。",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (fenceNotified) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = androidx.compose.ui.graphics.Color(0xFFFFF7E6)
                ) {
                    Text(
                        text = "您即将到达停车场入口，即将切换至室内导航。",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = androidx.compose.ui.graphics.Color(0xFF92400E)
                    )
                }
                Spacer(Modifier.height(10.dp))
            }

            Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    color = Teal700,
                    trackColor = Teal100
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "室外定位：GPS · 地理围栏 ${lot.geoFenceMeters} 米 · 切换响应 ≤ 3 秒",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { AmapNavigation.openOutdoorNavigation(context, lot) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("高德地图导航")
                }
                Button(
                    onClick = onEnterIndoor,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("进入停车场")
                }
            }
            Text(
                text = "点击“高德地图导航”将调起高德 App 并定位到停车场入口；接入高德 SDK 后可替换为内嵌实时导航。",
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
