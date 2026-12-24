package com.example.parkinglotnavigation.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.parkinglotnavigation.data.ParkingLot
import com.example.parkinglotnavigation.data.ParkingState
import com.example.parkinglotnavigation.data.Reservation
import com.example.parkinglotnavigation.data.ReserveResult
import com.example.parkinglotnavigation.data.Spot
import com.example.parkinglotnavigation.data.SpotStatus
import com.example.parkinglotnavigation.ui.components.AppTopBar
import com.example.parkinglotnavigation.ui.components.FloorMap
import com.example.parkinglotnavigation.ui.components.InfoChip
import com.example.parkinglotnavigation.ui.components.SpotLegend
import com.example.parkinglotnavigation.ui.components.spotStatusColor
import com.example.parkinglotnavigation.ui.components.spotStatusLabel
import com.example.parkinglotnavigation.ui.theme.Teal100
import com.example.parkinglotnavigation.ui.theme.Teal700
import com.example.parkinglotnavigation.util.formatCountdown
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpotMapScreen(
    lot: ParkingLot,
    state: ParkingState,
    now: Long,
    onBack: () -> Unit,
    onReserve: suspend (floorId: String, spotId: String) -> ReserveResult,
    onCancelReservation: (reservationId: String) -> Unit,
    onStartNavigation: (Reservation) -> Unit
) {
    var floorId by rememberSaveable { mutableStateOf(lot.entryFloorId) }
    var selectedSpotId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmSpot by remember { mutableStateOf<Spot?>(null) }
    var reservedResult by remember { mutableStateOf<Reservation?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val floor = lot.floors.firstOrNull { it.id == floorId } ?: lot.floors.firstOrNull()
    if (floor == null) {
        Scaffold(topBar = { AppTopBar(title = lot.name, onBack = onBack) }) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("该车场尚未配置车位地图", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                Text(
                    "请在管理端完成楼层、车位与室内地图发布后再试。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onBack) { Text("返回") }
            }
        }
        return
    }
    val selectedSpot = floor.spots.firstOrNull { it.id == selectedSpotId }
    val activeReservation = state.activeReservation(lot.id, now)

    LaunchedEffect(floorId) { selectedSpotId = null }

    Scaffold(
        topBar = {
            AppTopBar(
                title = lot.name,
                subtitle = "${floor.name} 实时车位分布",
                onBack = onBack
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                lot.floors.forEach { item ->
                    val free = item.spots.count { state.statusOf(it.id) == SpotStatus.FREE }
                    FilterChip(
                        selected = item.id == floor.id,
                        onClick = { floorId = item.id },
                        label = { Text("${item.name} · 空 $free") }
                    )
                }
            }

            if (activeReservation != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Teal100.copy(alpha = 0.6f))
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "我的预约：${activeReservation.floorName} ${activeReservation.spotCode}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            InfoChip(
                                text = formatCountdown(activeReservation.expiresAt - now),
                                container = Teal700,
                                contentColor = androidx.compose.ui.graphics.Color.White
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = { onStartNavigation(activeReservation) },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
                            ) { Text("去导航") }
                            TextButton(
                                onClick = { onCancelReservation(activeReservation.id) },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
                            ) { Text("取消预约") }
                        }
                    }
                }
            }

            SpotLegend(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                FloorMap(
                    floor = floor,
                    statuses = state.spotStatuses,
                    selectedSpotId = selectedSpotId,
                    targetSpotId = activeReservation?.spotId,
                    onSpotClick = { spot ->
                        selectedSpotId = if (selectedSpotId == spot.id) null else spot.id
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(floor.width / floor.height)
                )
            }

            SpotDetailPanel(
                lot = lot,
                floorName = floor.name,
                spot = selectedSpot,
                status = selectedSpot?.let { state.statusOf(it.id) },
                activeReservation = activeReservation,
                onReserve = { spot -> confirmSpot = spot },
                onCancel = { activeReservation?.let { onCancelReservation(it.id) } },
                onNavigate = { activeReservation?.let { onStartNavigation(it) } }
            )
        }
    }

    confirmSpot?.let { spot ->
        AlertDialog(
            onDismissRequest = { confirmSpot = null },
            title = { Text("确认预约") },
            text = {
                Text(
                    "车位 ${floor.name} ${spot.code}\n" +
                        "${spot.positionDesc}\n\n" +
                        "预约成功后为您保留 ${state.reservationHoldMinutes} 分钟，超时未入场将自动释放。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmSpot = null
                    scope.launch {
                        when (val result = onReserve(floor.id, spot.id)) {
                            is ReserveResult.Success -> reservedResult = result.reservation
                            is ReserveResult.Failure -> snackbarHostState.showSnackbar(result.message)
                        }
                    }
                }) { Text("立即预约") }
            },
            dismissButton = {
                TextButton(onClick = { confirmSpot = null }) { Text("再看看") }
            }
        )
    }

    reservedResult?.let { reservation ->
        AlertDialog(
            onDismissRequest = { reservedResult = null },
            title = { Text("预约成功") },
            text = {
                Text(
                    "已为您锁定 ${reservation.floorName} 车位 ${reservation.spotCode}。\n" +
                        "请于 ${state.reservationHoldMinutes} 分钟内入场，超时后车位自动释放。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    reservedResult = null
                    onStartNavigation(reservation)
                }) { Text("开始导航") }
            },
            dismissButton = {
                TextButton(onClick = { reservedResult = null }) { Text("稍后") }
            }
        )
    }
}

@Composable
private fun SpotDetailPanel(
    lot: ParkingLot,
    floorName: String,
    spot: Spot?,
    status: SpotStatus?,
    activeReservation: Reservation?,
    onReserve: (Spot) -> Unit,
    onCancel: () -> Unit,
    onNavigate: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            if (spot == null) {
                Text(
                    text = "点击平面图上的车位查看详情",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "共 ${lot.totalSpots} 个车位，绿色为空闲可预约；蓝色为他人预约，黄色为您的预约。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                return@Column
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "$floorName · ${spot.code}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = spot.positionDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (status != null) {
                    InfoChip(
                        text = spotStatusLabel(status),
                        container = spotStatusColor(status).copy(alpha = 0.14f),
                        contentColor = spotStatusColor(status)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            val sizeText = "尺寸 %.1f × %.1f m".format(spot.width, spot.height)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                InfoChip(text = if (spot.nearElevator) "靠近电梯厅" else "非电梯口车位")
                InfoChip(text = if (spot.charging) "支持充电" else "标准车位")
                InfoChip(text = sizeText)
            }
            Spacer(Modifier.height(14.dp))

            when (status) {
                SpotStatus.FREE -> {
                    Button(
                        onClick = { onReserve(spot) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("预约该车位") }
                }

                SpotStatus.RESERVED_MINE -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onNavigate,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("去导航") }
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("取消预约") }
                    }
                }

                else -> {
                    Button(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("该车位暂不可预约") }
                }
            }
            if (activeReservation != null && activeReservation.spotId != spot.id) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "您已预约 ${activeReservation.spotCode}，每个账号同时只能保留 1 个车位。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
