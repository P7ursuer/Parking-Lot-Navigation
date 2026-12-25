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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.parkinglotnavigation.data.FeeQuote
import com.example.parkinglotnavigation.data.ParkingOrder
import com.example.parkinglotnavigation.ui.components.AppIcons
import com.example.parkinglotnavigation.ui.components.AppTopBar
import com.example.parkinglotnavigation.ui.components.EmptyPlaceholder
import com.example.parkinglotnavigation.ui.components.InfoChip
import com.example.parkinglotnavigation.ui.components.SectionCard
import com.example.parkinglotnavigation.ui.theme.Teal100
import com.example.parkinglotnavigation.ui.theme.Teal700
import com.example.parkinglotnavigation.util.formatDateTime
import com.example.parkinglotnavigation.util.formatMoney
import java.util.Locale

/**
 * 停车缴费：输入车牌查询订单。
 * - 场内订单可查看当前费用并预缴，缴费后限时离场；
 * - 已出场订单可在线支付、申请电子发票或发起退款。
 */
@Composable
fun PaymentScreen(
    initialPlate: String,
    orders: List<ParkingOrder>,
    loading: Boolean,
    error: String?,
    payingOrderNo: String?,
    notice: String?,
    quote: FeeQuote?,
    quoteLoading: Boolean,
    quoteError: String?,
    prepayingOrderNo: String?,
    prepayNotice: String?,
    invoiceNotice: String?,
    refundNotice: String?,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onPay: (String) -> Unit,
    onClearNotice: () -> Unit,
    onQuote: (String) -> Unit,
    onClearQuote: () -> Unit,
    onPrepay: (String) -> Unit,
    onApplyInvoice: (String, String, String, String, String) -> Unit,
    onClearInvoiceNotice: () -> Unit,
    onApplyRefund: (String, String) -> Unit,
    onClearRefundNotice: () -> Unit,
    onOpenInvoices: () -> Unit,
    onOpenRefunds: () -> Unit
) {
    var plate by rememberSaveable { mutableStateOf(initialPlate) }
    var payTarget by remember { mutableStateOf<ParkingOrder?>(null) }
    var quoteTarget by remember { mutableStateOf<ParkingOrder?>(null) }
    var invoiceTarget by remember { mutableStateOf<ParkingOrder?>(null) }
    var refundTarget by remember { mutableStateOf<ParkingOrder?>(null) }

    val tip = prepayNotice ?: notice

    Scaffold(
        topBar = {
            AppTopBar(
                title = "停车缴费",
                subtitle = "查询临停订单，出场前可预缴",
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
                        onClearQuote()
                        onClearInvoiceNotice()
                        onClearRefundNotice()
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
                if (tip != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(tip, style = MaterialTheme.typography.bodySmall, color = Teal700)
                }
                if (error != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onOpenInvoices) { Text("我的发票") }
                    TextButton(onClick = onOpenRefunds) { Text("我的退款") }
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
                            onPay = { payTarget = order },
                            onQuote = {
                                onClearQuote()
                                quoteTarget = order
                                onQuote(order.orderNo)
                            },
                            onInvoice = {
                                onClearInvoiceNotice()
                                invoiceTarget = order
                            },
                            onRefund = {
                                onClearRefundNotice()
                                refundTarget = order
                            }
                        )
                    }
                    item {
                        Text(
                            text = "在线支付当前使用沙箱收款通道，接入支付网关后由渠道回调确认。预缴后请在 15 分钟内离场。",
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
                Text("${order.lotName} · ${order.plateNo}\n应付金额 ￥${formatMoney(order.payAmount)}")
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

    quoteTarget?.let { order ->
        AlertDialog(
            onDismissRequest = {
                quoteTarget = null
                onClearQuote()
            },
            title = { Text("当前停车费用") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        quoteLoading -> Text("正在计算当前费用…")
                        quoteError != null -> Text(quoteError, color = MaterialTheme.colorScheme.error)
                        quote != null -> {
                            Text("车牌：${quote.plateNo}")
                            Text("已停：${quote.parkingMinutes} 分钟")
                            Text(
                                text = if (quote.monthlyCard) "月卡有效，出场自动放行"
                                else "当前费用：￥${formatMoney(quote.feeAmount)}",
                                fontWeight = FontWeight.SemiBold
                            )
                            if (quote.prepaid) {
                                Text("已预缴：￥${formatMoney(quote.paidAmount)}")
                            }
                            if (prepayNotice != null) {
                                Text(prepayNotice, color = Teal700, style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        else -> Text("正在准备费用信息…")
                    }
                }
            },
            confirmButton = {
                val current = quote
                if (current != null && !current.prepaid) {
                    TextButton(
                        onClick = { onPrepay(order.orderNo) },
                        enabled = prepayingOrderNo == null
                    ) {
                        Text(if (prepayingOrderNo == order.orderNo) "预缴中…" else "预缴 ￥${formatMoney(current.feeAmount)}")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    quoteTarget = null
                    onClearQuote()
                }) { Text("关闭") }
            }
        )
    }

    invoiceTarget?.let { order ->
        InvoiceDialog(
            order = order,
            notice = invoiceNotice,
            onDismiss = {
                invoiceTarget = null
                onClearInvoiceNotice()
            },
            onSubmit = { titleType, titleName, taxNo, email ->
                onApplyInvoice(order.orderNo, titleType, titleName, taxNo, email)
            }
        )
    }

    refundTarget?.let { order ->
        RefundDialog(
            order = order,
            notice = refundNotice,
            onDismiss = {
                refundTarget = null
                onClearRefundNotice()
            },
            onSubmit = { reason -> onApplyRefund(order.orderNo, reason) }
        )
    }
}

@Composable
private fun OrderCard(
    order: ParkingOrder,
    paying: Boolean,
    onPay: () -> Unit,
    onQuote: () -> Unit,
    onInvoice: () -> Unit,
    onRefund: () -> Unit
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
                        "￥${formatMoney(order.payAmount)}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (order.discountAmount > 0) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "原价 ￥${formatMoney(order.feeAmount)} · 已减免 ￥${formatMoney(order.discountAmount)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Teal700
                        )
                    }
                }
                if (order.payable) {
                    Button(
                        onClick = onPay,
                        enabled = !paying,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (paying) "支付中…" else "立即支付")
                    }
                } else if (order.running) {
                    Button(
                        onClick = onQuote,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("查看当前费用")
                    }
                }
            }
            if (order.paid) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onInvoice, shape = RoundedCornerShape(12.dp)) {
                        Text("申请开票")
                    }
                    OutlinedButton(onClick = onRefund, shape = RoundedCornerShape(12.dp)) {
                        Text("申请退款")
                    }
                }
            }
        }
    }
}

@Composable
private fun InvoiceDialog(
    order: ParkingOrder,
    notice: String?,
    onDismiss: () -> Unit,
    onSubmit: (String, String, String, String) -> Unit
) {
    var titleType by rememberSaveable { mutableStateOf("PERSONAL") }
    var titleName by rememberSaveable { mutableStateOf("") }
    var taxNo by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("申请电子发票") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "订单 ${order.orderNo} · 金额 ￥${formatMoney(order.payAmount)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = titleType == "PERSONAL",
                        onClick = { titleType = "PERSONAL" },
                        label = { Text("个人") }
                    )
                    FilterChip(
                        selected = titleType == "COMPANY",
                        onClick = { titleType = "COMPANY" },
                        label = { Text("单位") }
                    )
                }
                OutlinedTextField(
                    value = titleName,
                    onValueChange = { titleName = it },
                    label = { Text("发票抬头") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (titleType == "COMPANY") {
                    OutlinedTextField(
                        value = taxNo,
                        onValueChange = { taxNo = it },
                        label = { Text("纳税人识别号") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("接收邮箱（选填）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (notice != null) {
                    Text(
                        notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (notice.contains("已提交")) Teal700 else MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(titleType, titleName, taxNo, email) },
                enabled = titleName.isNotBlank()
            ) { Text("提交申请") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

@Composable
private fun RefundDialog(
    order: ParkingOrder,
    notice: String?,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var reason by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("申请退款") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "订单 ${order.orderNo} · 可退 ￥${formatMoney(order.payAmount)}，提交后由运营方审核。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("退款原因") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (notice != null) {
                    Text(
                        notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (notice.contains("已提交")) Teal700 else MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(reason) }) { Text("提交申请") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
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
