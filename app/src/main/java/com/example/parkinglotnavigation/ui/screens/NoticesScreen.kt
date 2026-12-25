@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.parkinglotnavigation.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.parkinglotnavigation.data.AppNotice
import com.example.parkinglotnavigation.ui.components.AppTopBar
import com.example.parkinglotnavigation.ui.components.EmptyPlaceholder
import com.example.parkinglotnavigation.ui.components.InfoChip
import com.example.parkinglotnavigation.ui.theme.Teal100
import com.example.parkinglotnavigation.ui.theme.Teal700
import com.example.parkinglotnavigation.util.formatDateTime

/**
 * 消息中心：预约到期、支付成功、月卡到期、开票与退款进度等站内消息。
 */
@Composable
fun NoticesScreen(
    notices: List<AppNotice>,
    unread: Int,
    loading: Boolean,
    error: String?,
    onBack: () -> Unit,
    onRead: (Long) -> Unit,
    onReadAll: () -> Unit
) {
    Scaffold(
        topBar = {
            AppTopBar(
                title = "消息中心",
                subtitle = if (unread > 0) "$unread 条未读" else "全部已读",
                onBack = onBack,
                actions = {
                    if (unread > 0) {
                        TextButton(onClick = onReadAll) { Text("全部已读") }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (notices.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        title = if (loading) "正在加载消息" else "暂无消息",
                        description = error ?: "支付、预约到期与月卡提醒会在这里展示"
                    )
                }
            } else {
                items(items = notices, key = { it.id }) { notice ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { if (!notice.read) onRead(notice.id) },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = notice.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (notice.read) FontWeight.Normal else FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                if (!notice.read) {
                                    InfoChip(text = "未读", container = Teal100, contentColor = Teal700)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = notice.content,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = formatDateTime(notice.createTime) + " · " + noticeTypeText(notice.type),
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

private fun noticeTypeText(type: String): String = when (type) {
    "PAY_SUCCESS" -> "支付"
    "RESERVATION_EXPIRED" -> "预约"
    "MONTHLY_CARD" -> "月卡"
    "MONTHLY_EXPIRING" -> "月卡到期"
    "INVOICE" -> "发票"
    "REFUND" -> "退款"
    else -> "系统"
}
