@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.parkinglotnavigation.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.parkinglotnavigation.BuildConfig
import com.example.parkinglotnavigation.data.LoginMethod
import com.example.parkinglotnavigation.data.ParkingState
import com.example.parkinglotnavigation.data.Reservation
import com.example.parkinglotnavigation.data.ReservationStatus
import com.example.parkinglotnavigation.ui.components.AppIcons
import com.example.parkinglotnavigation.ui.components.InfoChip
import com.example.parkinglotnavigation.ui.components.SectionCard
import com.example.parkinglotnavigation.ui.theme.Teal100
import com.example.parkinglotnavigation.ui.theme.Teal700
import com.example.parkinglotnavigation.util.formatCountdown
import com.example.parkinglotnavigation.util.maskPhone

@Composable
fun ProfileContent(
    state: ParkingState,
    now: Long,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenPayment: () -> Unit,
    onOpenVehicles: () -> Unit,
    onOpenMonthlyCards: () -> Unit,
    onOpenFindCar: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenInvoices: () -> Unit,
    onOpenRefunds: () -> Unit,
    onNavigateReservation: (Reservation) -> Unit,
    onCancelReservation: (String) -> Unit,
    onLogout: () -> Unit
) {
    val user = state.user
    val activeReservations = state.reservations.filter {
        it.status == ReservationStatus.ACTIVE && it.expiresAt > now
    }
    var cancelTarget by remember { mutableStateOf<Reservation?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 账号信息
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.Transparent
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(listOf(Color(0xFF0F766E), Color(0xFF0E7490))),
                        RoundedCornerShape(24.dp)
                    )
                    .padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .background(Color.White.copy(alpha = 0.2f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = user?.nickname?.take(1) ?: "车",
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = user?.nickname ?: "未登录",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = user?.let {
                                if (it.account.isNotBlank()) it.account else maskPhone(it.phone)
                            } ?: "",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = when (user?.method) {
                                LoginMethod.WECHAT -> "微信账号"
                                LoginMethod.ACCOUNT -> "账号登录"
                                else -> "手机号登录"
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }

        // 当前有效预约
        if (activeReservations.isNotEmpty()) {
            val reservation = activeReservations.first()
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "当前预约",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.weight(1f))
                    InfoChip(
                        text = "剩余 ${formatCountdown(reservation.expiresAt - now)}",
                        container = Teal100,
                        contentColor = Teal700
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = reservation.lotName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${reservation.floorName} · 车位 ${reservation.spotCode} · 超时未入场自动释放",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onNavigateReservation(reservation) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("去导航")
                    }
                    OutlinedButton(
                        onClick = { cancelTarget = reservation },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("取消预约")
                    }
                }
            }
        }

        // 使用统计
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(
                label = "预约总数",
                value = state.reservations.size.toString(),
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "收藏",
                value = state.favorites.size.toString(),
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "已入场",
                value = state.reservations.count { it.status == ReservationStatus.ARRIVED }.toString(),
                modifier = Modifier.weight(1f)
            )
        }

        SectionCard {
            MenuRow(
                title = "停车缴费",
                subtitle = "按车牌查询临停订单并在线支付",
                icon = { Icon(AppIcons.Payment, contentDescription = null, tint = Teal700) },
                onClick = onOpenPayment
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            MenuRow(
                title = "我的车辆",
                subtitle = "绑定/解绑车牌，默认车牌自动带出",
                icon = { Icon(AppIcons.Person, contentDescription = null, tint = Teal700) },
                onClick = onOpenVehicles
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            MenuRow(
                title = "我的月卡",
                subtitle = "自助开卡、续费与自动续费",
                icon = { Icon(AppIcons.Payment, contentDescription = null, tint = Teal700) },
                onClick = onOpenMonthlyCards
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            MenuRow(
                title = "反向寻车",
                subtitle = "查看我的车位并导航过去",
                icon = { Icon(AppIcons.LocationOn, contentDescription = null, tint = Teal700) },
                onClick = onOpenFindCar
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            MenuRow(
                title = "消息中心",
                subtitle = if (state.unreadNotices > 0) "${state.unreadNotices} 条未读消息" else "支付、预约与月卡提醒",
                icon = { Icon(AppIcons.Info, contentDescription = null, tint = Teal700) },
                onClick = onOpenNotices
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            MenuRow(
                title = "我的发票",
                subtitle = "查看开票申请与进度",
                icon = { Icon(AppIcons.DateRange, contentDescription = null, tint = Teal700) },
                onClick = onOpenInvoices
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            MenuRow(
                title = "我的退款",
                subtitle = "查看退款申请与审批进度",
                icon = { Icon(AppIcons.Warning, contentDescription = null, tint = Teal700) },
                onClick = onOpenRefunds
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            MenuRow(
                title = "我的预约记录",
                subtitle = "查看有效预约与历史记录",
                icon = { Icon(AppIcons.DateRange, contentDescription = null, tint = Teal700) },
                onClick = onOpenHistory
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            MenuRow(
                title = "我的收藏",
                subtitle = "共 ${state.favorites.size} 个常用停车场",
                icon = { Icon(AppIcons.FavoriteBorder, contentDescription = null, tint = Teal700) },
                onClick = onOpenFavorites
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            MenuRow(
                title = "设置",
                subtitle = "导航语音、距离单位、消息通知",
                icon = { Icon(AppIcons.Settings, contentDescription = null, tint = Teal700) },
                onClick = onOpenSettings
            )
        }

        OutlinedButton(
            onClick = onLogout,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(AppIcons.ExitToApp, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(8.dp))
            Text("退出登录", color = MaterialTheme.colorScheme.error)
        }

        Text(
            text = "泊车通 v${BuildConfig.VERSION_NAME} · 室内导航停车",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    cancelTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { cancelTarget = null },
            title = { Text("取消预约") },
            text = { Text("确定取消 ${target.lotName} ${target.floorName} ${target.spotCode} 的预约吗？车位将立即释放。") },
            confirmButton = {
                TextButton(onClick = {
                    onCancelReservation(target.id)
                    cancelTarget = null
                }) { Text("确定取消") }
            },
            dismissButton = {
                TextButton(onClick = { cancelTarget = null }) { Text("保留预约") }
            }
        )
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MenuRow(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(Teal100, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            AppIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline
        )
    }
}
