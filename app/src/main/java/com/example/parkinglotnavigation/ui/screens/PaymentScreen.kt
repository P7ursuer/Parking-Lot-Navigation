@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.parkinglotnavigation.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.parkinglotnavigation.data.ParkingOrder
import com.example.parkinglotnavigation.ui.components.AppIcons
import com.example.parkinglotnavigation.ui.components.AppTopBar
import com.example.parkinglotnavigation.ui.components.EmptyPlaceholder
import com.example.parkinglotnavigation.ui.components.InfoChip
import com.example.parkinglotnavigation.ui.components.SectionCard
import com.example.parkinglotnavigation.ui.theme.Teal100
import com.example.parkinglotnavigation.ui.theme.Teal700
import com.example.parkinglotnavigation.util.formatDateTime
import java.util.Locale

/**
 * 停车缴费：输入车牌查询订单，已出场未支付的订单可在线支付。
 * 支付通道当前为服务端沙箱收款，接入真实网关后由渠道回调确认。
 */
@Composable
fun PaymentScreen(
    initialPlate: String,
    orders: List<ParkingOrder>,
    loading: Boolean,
    error: String?,
    payingOrderNo: String?,
    notice: String?,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onPay: (String) -> Unit,
    onClearNotice: () -> Unit
) {
    var plate by rememberSaveable { mutableStateOf(initialPlate) }
    var payTarget by remember { mutableStateOf<ParkingOrder?>(null) }

    Scaffold(
        topBar = {
            AppTopBar(
                title = "停车缴费",
                subtitle = "输入车牌查询临停订单，出场后在线支付",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SectionCard(modifier = Modifier.padding(16.dp)) {
                OutlinedTextField(
                    value = plate,
                    onValueChange = { plate = it.uppercase(Locale.CHINA) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("请输入车牌号，如 沪A12345") },
                    leadingIcon = { androidx.compose.material3.Icon(AppIcons.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        onClearNotice()
                        onSearch(plate)
                    },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !loading
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.height(18.dp).width(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (loading) "查询中…" else "查询订单")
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
                if (orders.isEmpty()) {
                    item {
                        EmptyPlaceholder(
                            title = if (loading) "正在查询订单" else "暂无停车订单",
                            description = "输入车牌后可查询进入本系统车场的临停订单"
                        )
                    }
                } else {
                    items(items = orders, key = { it.orderNo }) { order ->
                        OrderCard(
                            order = order,
                            paying = payingOrderNo == order.orderNo,
                            onPay = { payTarget = order }
                        )
                    }
                    item {
                        Text(
                            text = "在线支付当前使用沙箱收款通道，接入支付网关后由渠道回调确认。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }
    }

    payTarget?.let { order ->
        AlertDialog(
            onDismissRequest = { payTarget = null },
            title = { Text("确认支付") },
            text = {
                Text("${order.lotName} · ${order.plateNo}\n应付金额 ￥${money(order.payAmount)}")
            },
            confirmButton = {
                TextButton(onClick = {
                    onClearNotice()
                    onPay(order.orderNo)
                    payTarget = null
                }) { Text("立即支付") }
            },
            dismissButton = {
                TextButton(onClick = { payTarget = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun OrderCard(order: ParkingOrder, paying: Boolean, onPay: () -> Unit) {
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
                        text = order.lotName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = order.plateNo,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OrderStatusChip(order)
            }
            Spacer(Modifier.height(12.dp))
            Row {
                Column(Modifier.weight(1f)) {
                    Text("入场", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatDateTime(order.entranceTime), style = MaterialTheme.typography.bodySmall)
                }
                Column(Modifier.weight(1f)) {
                    Text("出场", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        order.exitTime?.let { formatDateTime(it) } ?: "未出场",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text("时长", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${order.parkingMinutes} 分钟", style = MaterialTheme.typography.bodySmall)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("应付金额", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "￥${money(order.payAmount)}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (order.payable) {
                    Button(
                        onClick = onPay,
                        enabled = !paying,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (paying) "支付中…" else "立即支付")
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderStatusChip(order: ParkingOrder) {
    val (text, container, content) = when {
        order.paid -> Triple("已支付", Teal100, Teal700)
        order.settled -> Triple("待支付", Color(0xFFFEF3C7), Color(0xFFB45309))
        else -> Triple("停车中", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
    }
    InfoChip(text = text, container = container, contentColor = content)
}

private fun money(value: Double): String = String.format(Locale.CHINA, "%.2f", value)
