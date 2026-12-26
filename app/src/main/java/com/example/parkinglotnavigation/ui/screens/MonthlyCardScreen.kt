@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.example.parkinglotnavigation.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.parkinglotnavigation.data.MonthlyCard
import com.example.parkinglotnavigation.data.MonthlyCardPrices
import com.example.parkinglotnavigation.data.Vehicle
import com.example.parkinglotnavigation.ui.components.AppTopBar
import com.example.parkinglotnavigation.ui.components.EmptyPlaceholder
import com.example.parkinglotnavigation.ui.components.InfoChip
import com.example.parkinglotnavigation.ui.components.SectionCard
import com.example.parkinglotnavigation.ui.theme.Teal100
import com.example.parkinglotnavigation.ui.theme.Teal700
import com.example.parkinglotnavigation.util.formatDate
import com.example.parkinglotnavigation.util.formatMoney

/**
 * 我的月卡：车主自助开卡、续费与自动续费开关。
 */
@Composable
fun MonthlyCardScreen(
    cards: List<MonthlyCard>,
    prices: MonthlyCardPrices,
    vehicles: List<Vehicle>,
    loading: Boolean,
    error: String?,
    busy: Long?,
    notice: String?,
    onBack: () -> Unit,
    onAddVehicle: () -> Unit,
    onOpen: (String, String) -> Unit,
    onRenew: (Long) -> Unit,
    onAutoRenew: (Long, Boolean) -> Unit
) {
    var selectedPlate by rememberSaveable { mutableStateOf<String?>(null) }
    var cardType by rememberSaveable { mutableStateOf("MONTH") }

    // 车辆列表变化时保证选中项有效：优先默认车牌，否则第一台
    LaunchedEffect(vehicles) {
        if (vehicles.none { it.plateNo == selectedPlate }) {
            selectedPlate = vehicles.firstOrNull { it.isDefault }?.plateNo
                ?: vehicles.firstOrNull()?.plateNo
        }
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = "我的月卡",
                subtitle = "自助开卡与续费，到期前可开启自动续费",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SectionCard(modifier = Modifier.padding(16.dp)) {
                Text("开通月卡", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                if (vehicles.isEmpty()) {
                    Text(
                        text = "暂无已绑定车辆，请先在“我的车辆”添加后再开卡",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = onAddVehicle) { Text("去添加车辆") }
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        vehicles.forEach { vehicle ->
                            FilterChip(
                                selected = selectedPlate == vehicle.plateNo,
                                onClick = { selectedPlate = vehicle.plateNo },
                                label = {
                                    Text(
                                        if (vehicle.isDefault) "${vehicle.plateNo} · 默认"
                                        else vehicle.plateNo
                                    )
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = cardType == "MONTH",
                        onClick = { cardType = "MONTH" },
                        label = { Text("月卡 ￥${formatMoney(prices.monthPrice)}") }
                    )
                    FilterChip(
                        selected = cardType == "YEAR",
                        onClick = { cardType = "YEAR" },
                        label = { Text("年卡 ￥${formatMoney(prices.yearPrice)}") }
                    )
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { selectedPlate?.let { onOpen(it, cardType) } },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    enabled = busy == null && selectedPlate != null
                ) {
                    if (busy != null) {
                        CircularProgressIndicator(
                            modifier = Modifier.height(18.dp).width(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (busy != null) "处理中…" else "立即开卡")
                }
                if (notice != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(notice, style = MaterialTheme.typography.bodySmall, color = Teal700)
                }
                if (error != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (cards.isEmpty()) {
                    item {
                        EmptyPlaceholder(
                            title = if (loading) "正在加载月卡" else "暂无月卡",
                            description = "先在“我的车辆”绑定车牌，即可在此自助开通月卡，出场自动放行"
                        )
                    }
                } else {
                    items(items = cards, key = { it.id }) { card ->
                        MonthlyCardItem(
                            card = card,
                            busy = busy == card.id,
                            onRenew = { onRenew(card.id) },
                            onAutoRenew = { onAutoRenew(card.id, it) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyCardItem(
    card: MonthlyCard,
    busy: Boolean,
    onRenew: () -> Unit,
    onAutoRenew: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = card.plateNo,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (card.yearCard) "年卡" else "月卡",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                when {
                    card.status == "CANCELLED" -> InfoChip(text = "已退订")
                    card.active -> InfoChip(text = "生效中", container = Teal100, contentColor = Teal700)
                    else -> InfoChip(text = "已过期")
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "有效期：${formatDate(card.startTime)} 至 ${formatDate(card.endTime)}",
                style = MaterialTheme.typography.bodySmall
            )
            card.daysLeft?.let {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (it >= 0) "剩余 $it 天" else "已过期 ${-it} 天",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (it in 0..7) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("自动续费", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "到期前自动扣费一个周期",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = card.autoRenew,
                    onCheckedChange = onAutoRenew,
                    enabled = !busy && card.status != "CANCELLED"
                )
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onRenew,
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(12.dp),
                enabled = !busy && card.status != "CANCELLED"
            ) {
                Text(if (busy) "处理中…" else "续费 ￥${formatMoney(card.price)}")
            }
        }
    }
}
