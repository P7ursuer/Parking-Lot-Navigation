package com.example.parkinglotnavigation.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.parkinglotnavigation.data.ParkingLot
import com.example.parkinglotnavigation.data.ParkingState
import com.example.parkinglotnavigation.data.Reservation
import com.example.parkinglotnavigation.ui.components.AppIcons
import com.example.parkinglotnavigation.ui.components.AppTopBar
import com.example.parkinglotnavigation.ui.components.InfoChip
import com.example.parkinglotnavigation.ui.components.SectionCard
import com.example.parkinglotnavigation.ui.theme.Teal100
import com.example.parkinglotnavigation.ui.theme.Teal700
import com.example.parkinglotnavigation.util.formatCountdown
import com.example.parkinglotnavigation.util.formatDistance

@Composable
fun ParkingDetailScreen(
    lot: ParkingLot,
    state: ParkingState,
    now: Long,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenSpotMap: () -> Unit,
    onNavigateReservation: (Reservation) -> Unit
) {
    val freeCount = state.freeCount(lot)
    val activeReservation = state.activeReservation(lot.id, now)
    val favorite = lot.id in state.favorites

    Scaffold(
        topBar = {
            AppTopBar(
                title = lot.name,
                subtitle = lot.address,
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Teal700)
            ) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            AppIcons.LocationOn,
                            contentDescription = null,
                            tint = androidx.compose.ui.graphics.Color.White
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (lot.distanceMeters > 0) {
                                formatDistance(lot.distanceMeters, state.settings.distanceUnit)
                            } else {
                                "距离未知"
                            },
                            color = androidx.compose.ui.graphics.Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.weight(1f))
                        InfoChip(
                            text = "${lot.floors.size} 个楼层已测绘",
                            container = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.18f),
                            contentColor = androidx.compose.ui.graphics.Color.White
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "$freeCount",
                            color = androidx.compose.ui.graphics.Color.White,
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "/ ${lot.totalSpots} 个车位空闲",
                            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "可预约车位 $freeCount 个 · 车位状态每 5 秒刷新",
                        color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            if (activeReservation != null) {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "已预约 ${activeReservation.floorName} ${activeReservation.spotCode}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        InfoChip(
                            text = "剩余 ${formatCountdown(activeReservation.expiresAt - now)}",
                            container = Teal100,
                            contentColor = Teal700
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onNavigateReservation(activeReservation) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("去导航") }
                        OutlinedButton(
                            onClick = onOpenSpotMap,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("查看车位图") }
                    }
                }
            }

            SectionCard {
                Text("停车场信息", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                DetailRow("营业时间", lot.openHours)
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                DetailRow("收费标准", lot.priceDescription)
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                DetailRow("导航入口", lot.entranceName)
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                DetailRow("楼层", lot.floors.joinToString(" / ") { it.name })
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                val beaconCount = lot.floors.sumOf { it.beacons.size }
                DetailRow(
                    "室内定位",
                    if (beaconCount > 0) "蓝牙信标 $beaconCount 个 · 坐标由管理端登记" else "该车场暂未登记信标"
                )
            }

            SectionCard {
                Text("室内导航能力", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "入口坡道 → 场内单行车道 → 目标车位，全程提供语音提示与路线引导；室内信号弱时可切换静态平面图与指示牌辅助。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    lot.tags.forEach { tag -> InfoChip(text = tag) }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onOpenSpotMap,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("查看实时车位") }
                OutlinedButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = if (favorite) AppIcons.Favorite else AppIcons.FavoriteBorder,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (favorite) "已收藏" else "收藏")
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.32f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.68f)
        )
    }
}
