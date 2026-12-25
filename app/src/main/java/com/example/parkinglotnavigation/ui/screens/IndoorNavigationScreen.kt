package com.example.parkinglotnavigation.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.parkinglotnavigation.data.DistanceUnit
import com.example.parkinglotnavigation.data.ParkingLot
import com.example.parkinglotnavigation.data.Reservation
import com.example.parkinglotnavigation.data.SpotStatus
import com.example.parkinglotnavigation.domain.IndoorRoute
import com.example.parkinglotnavigation.domain.IndoorRouter
import com.example.parkinglotnavigation.domain.TurnType
import com.example.parkinglotnavigation.ui.components.AppIcons
import com.example.parkinglotnavigation.ui.components.AppTopBar
import com.example.parkinglotnavigation.ui.components.FloorMap
import com.example.parkinglotnavigation.ui.components.InfoChip
import com.example.parkinglotnavigation.ui.theme.Teal100
import com.example.parkinglotnavigation.ui.theme.Teal700
import com.example.parkinglotnavigation.util.formatDistance
import com.example.parkinglotnavigation.util.formatEta
import com.example.parkinglotnavigation.util.rememberBeaconPositioningService
import com.example.parkinglotnavigation.util.rememberVoiceGuidance
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 室内导航（第二段导航）：入口 → 目标车位，含单行道约束的路线规划、转向语音、
 * 到达提醒、偏离重规划与信号丢失降级。
 */
@Composable
fun IndoorNavigationScreen(
    lot: ParkingLot,
    reservation: Reservation,
    spotStatuses: Map<String, SpotStatus>,
    voiceEnabled: Boolean,
    distanceUnit: DistanceUnit,
    initialPlate: String,
    entryLoading: Boolean,
    entryError: String?,
    onExit: () -> Unit,
    onArrived: (String) -> Unit,
    onVoiceToggle: (Boolean) -> Unit,
    /** 反向寻车复用室内导航时关闭「确认入场」弹窗 */
    confirmEntryEnabled: Boolean = true
) {
    val floor = lot.floors.firstOrNull { it.id == reservation.floorId } ?: lot.floors.firstOrNull()
    val targetSpot = floor?.spots?.firstOrNull { it.id == reservation.spotId }

    if (floor == null || targetSpot == null) {
        Scaffold(
            topBar = { AppTopBar(title = "室内导航", onBack = onExit) }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    if (floor == null) "该车场室内导航尚未配置，请联系停车场运营方" else "未找到预约车位",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "车位数据可能已更新，请重新选择车位预约。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onExit) { Text("返回") }
            }
        }
        return
    }

    val context = LocalContext.current
    val initialRoute = remember(floor.id, targetSpot.id) {
        IndoorRouter.plan(floor, floor.entryNodeId, targetSpot)
    }
    var route by remember { mutableStateOf<IndoorRoute?>(initialRoute) }
    var arrived by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    val voice = rememberVoiceGuidance()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val announcedSteps = remember { mutableSetOf<Int>() }

    // 室内定位只信真实信标信号：无信号时保持等待状态，不做轨迹推演
    val beaconService = rememberBeaconPositioningService()
    val beaconPosition by beaconService.position.collectAsState()
    val beaconSignal by beaconService.hasSignal.collectAsState()
    var bleGranted by remember { mutableStateOf(hasBlePermission(context)) }
    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        bleGranted = result.values.all { it }
    }

    LaunchedEffect(Unit) {
        if (!bleGranted) blePermissionLauncher.launch(blePermissions())
    }

    LaunchedEffect(bleGranted, floor.id) {
        if (bleGranted) beaconService.start(floor.beacons) else beaconService.stop()
    }

    val signalLost = !beaconSignal
    val beaconPos = beaconPosition
    val traveled = if (beaconSignal && beaconPos != null) {
        route?.projectedTraveled(beaconPos.x, beaconPos.y) ?: 0f
    } else {
        0f
    }

    val position = route?.positionAt(traveled)
    val remaining = route?.remainingDistance(traveled) ?: 0f
    val currentStep = route?.nextStep(traveled)
    val stepIndex = currentStep?.pointIndex ?: -1
    val distanceToStep = currentStep?.let { (it.distanceFromStart - traveled).coerceAtLeast(0f) } ?: 0f

    val instruction = when {
        currentStep == null -> "正在规划路线…"
        currentStep.turn == TurnType.ARRIVE ->
            if (distanceToStep < 5f) "即将到达车位" else "直行 ${distanceToStep.toInt()} 米到达车位"

        currentStep.turn == TurnType.STRAIGHT -> "直行 ${distanceToStep.toInt()} 米"
        else -> "前方 ${distanceToStep.toInt()} 米${IndoorRouter.maneuverLabel(currentStep.turn)}"
    }

    LaunchedEffect(Unit) {
        if (voiceEnabled) {
            val total = route?.totalDistance?.toInt() ?: 0
            voice.speak("开始室内导航，全程约 $total 米")
        }
    }

    LaunchedEffect(stepIndex, voiceEnabled, traveled) {
        val step = currentStep ?: return@LaunchedEffect
        if (!voiceEnabled || signalLost) return@LaunchedEffect
        val distance = step.distanceFromStart - traveled
        if (distance in 0f..28f && announcedSteps.add(step.pointIndex)) {
            val text = if (step.turn == TurnType.ARRIVE) {
                "即将到达车位，车位编号 ${targetSpot.code}"
            } else {
                "前方 ${distance.toInt()} 米${IndoorRouter.maneuverLabel(step.turn)}"
            }
            voice.speak(text)
        }
    }

    val arrivalReached = route != null && beaconSignal && remaining <= 5f
    LaunchedEffect(arrivalReached) {
        if (arrivalReached && !arrived) {
            arrived = true
            if (voiceEnabled) {
                voice.speak("您已到达预约车位，车位编号 ${targetSpot.code}")
            }
        }
    }

    fun replanFromCurrent() {
        val current = position
        if (current == null) {
            scope.launch { snackbarHostState.showSnackbar("暂无室内定位信号，无法重新规划") }
            return
        }
        val replanned = IndoorRouter.planFromPosition(
            floor = floor,
            x = current.x + 16f,
            y = current.y + 12f,
            target = targetSpot
        )
        if (replanned != null) {
            route = replanned
            announcedSteps.clear()
            scope.launch { snackbarHostState.showSnackbar("已根据当前位置重新规划路线") }
            if (voiceEnabled) voice.speak("已根据当前位置重新规划路线")
        }
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = "室内导航",
                subtitle = "${floor.name} · 目标车位 ${targetSpot.code}",
                onBack = onExit,
                actions = {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(AppIcons.MoreVert, contentDescription = "更多")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("手动确认已到达") },
                            onClick = {
                                menuExpanded = false
                                arrived = true
                            }
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            InstructionCard(
                instruction = instruction,
                turn = currentStep?.turn ?: TurnType.STRAIGHT,
                remaining = remaining,
                distanceUnit = distanceUnit,
                spotCode = targetSpot.code
            )

            if (signalLost) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFF7E6)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            AppIcons.Warning,
                            contentDescription = null,
                            tint = Color(0xFFB45309),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "室内信号较弱，请根据车位编号和场内指示牌行驶",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF92400E)
                        )
                    }
                }
            } else if (route == null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFF7E6)
                ) {
                    Text(
                        text = "无法生成行驶路线，请根据车位编号 ${targetSpot.code} 和场内指示牌行驶",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF92400E)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                FloorMap(
                    floor = floor,
                    statuses = spotStatuses,
                    targetSpotId = targetSpot.id,
                    route = route,
                    userPosition = if (signalLost) null else position,                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(floor.width / floor.height)
                )
            }

            Column(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LinearProgressIndicator(
                    progress = {
                        val total = route?.totalDistance ?: 1f
                        if (total <= 0f) 0f else (traveled / total).coerceIn(0f, 1f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    color = Teal700,
                    trackColor = Teal100
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InfoChip(
                        text = when {
                            signalLost -> "定位：等待信标信号"
                            else -> "定位：蓝牙信标"
                        },
                        container = if (signalLost) Color(0xFFFEF3C7) else Teal100,
                        contentColor = if (signalLost) Color(0xFFB45309) else Teal700
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "剩余 ${formatDistance(remaining, distanceUnit)} · ${formatEta((remaining / 4f).roundToInt())}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onVoiceToggle(!voiceEnabled) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (voiceEnabled) "语音已开启" else "语音已关闭")
                }
                OutlinedButton(
                    onClick = { replanFromCurrent() },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("重新规划")
                }
                Button(
                    onClick = onExit,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("结束导航")
                }
            }
        }
    }

    if (arrived && confirmEntryEnabled) {
        var entryPlate by rememberSaveable { mutableStateOf(initialPlate) }
        AlertDialog(
            onDismissRequest = {},
            title = { Text("确认车辆入场") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "已到达车位 ${targetSpot.code}，确认入场后将写入场记录并生成停车订单，" +
                            "出场时按实际时长结算。"
                    )
                    OutlinedTextField(
                        value = entryPlate,
                        onValueChange = { entryPlate = it.uppercase(Locale.CHINA).replace(" ", "") },
                        singleLine = true,
                        label = { Text("车牌号") },
                        placeholder = { Text("如：沪A12345") },
                        isError = entryError != null,
                        supportingText = { if (entryError != null) Text(entryError) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { onArrived(entryPlate) },
                    enabled = entryPlate.isNotBlank() && !entryLoading
                ) {
                    Text(if (entryLoading) "提交中…" else "确认入场")
                }
            }
        )
    }
}

@Composable
private fun InstructionCard(
    instruction: String,
    turn: TurnType,
    remaining: Float,
    distanceUnit: DistanceUnit,
    spotCode: String
) {
    val icon = when (turn) {
        TurnType.LEFT -> "←"
        TurnType.RIGHT -> "→"
        TurnType.UTURN -> "↺"
        TurnType.ARRIVE -> "◉"
        TurnType.STRAIGHT -> "↑"
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(Teal700, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = icon,
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = instruction,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "目标车位 $spotCode · 全程剩余 ${formatDistance(remaining, distanceUnit)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun blePermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

private fun hasBlePermission(context: Context): Boolean =
    blePermissions().all { perm ->
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }
