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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.parkinglotnavigation.data.InvoiceRecord
import com.example.parkinglotnavigation.data.RefundRecord
import com.example.parkinglotnavigation.ui.components.AppTopBar
import com.example.parkinglotnavigation.ui.components.EmptyPlaceholder
import com.example.parkinglotnavigation.ui.components.InfoChip
import com.example.parkinglotnavigation.util.formatDateTime
import com.example.parkinglotnavigation.util.formatMoney

/** 我的发票：申请记录与开票进度 */
@Composable
fun InvoicesScreen(
    invoices: List<InvoiceRecord>,
    loading: Boolean,
    error: String?,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            AppTopBar(
                title = "我的发票",
                subtitle = "在缴费页对已支付订单申请开票",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (invoices.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        title = if (loading) "正在加载发票" else "暂无开票记录",
                        description = error ?: "支付完成后可在订单上申请电子发票"
                    )
                }
            } else {
                items(items = invoices, key = { it.id }) { invoice ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = invoice.titleName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                InfoChip(text = invoiceStatusText(invoice.status))
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "订单 ${invoice.orderNo}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "金额 ￥${formatMoney(invoice.amount)} · " +
                                    if (invoice.titleType == "COMPANY") "单位抬头" else "个人抬头",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (!invoice.remark.isNullOrBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = invoice.remark,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "申请时间 ${formatDateTime(invoice.createTime)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 我的退款：申请记录与审批进度 */
@Composable
fun RefundsScreen(
    refunds: List<RefundRecord>,
    loading: Boolean,
    error: String?,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            AppTopBar(
                title = "我的退款",
                subtitle = "在缴费页对已支付订单申请退款",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (refunds.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        title = if (loading) "正在加载退款" else "暂无退款记录",
                        description = error ?: "支付完成后如有异常可在订单上发起退款申请"
                    )
                }
            } else {
                items(items = refunds, key = { it.refundNo }) { refund ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "￥${formatMoney(refund.amount)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                InfoChip(text = refundStatusText(refund.status))
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "订单 ${refund.orderNo} · ${refund.refundNo}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!refund.reason.isNullOrBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text("原因：${refund.reason}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (!refund.remark.isNullOrBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = refund.remark,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "申请时间 ${formatDateTime(refund.createTime)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun invoiceStatusText(status: String): String = when (status) {
    "ISSUED" -> "已开票"
    "REJECTED" -> "已驳回"
    else -> "待开票"
}

private fun refundStatusText(status: String): String = when (status) {
    "APPROVED" -> "已通过"
    "REFUNDED" -> "已退款"
    "REJECTED" -> "已驳回"
    else -> "待审批"
}
