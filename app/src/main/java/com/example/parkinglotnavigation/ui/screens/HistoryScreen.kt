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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.parkinglotnavigation.data.ParkingState
import com.example.parkinglotnavigation.data.Reservation
import com.example.parkinglotnavigation.data.ReservationStatus
import com.example.parkinglotnavigation.ui.components.AppTopBar
import com.example.parkinglotnavigation.ui.components.EmptyPlaceholder
import com.example.parkinglotnavigation.ui.components.ReservationStatusChip
import com.example.parkinglotnavigation.util.formatCountdown
import com.example.parkinglotnavigation.util.formatDateTime

@Composable
fun HistoryScreen(
    state: ParkingState,
    now: Long,
    onBack: () -> Unit,
    onNavigateReservation: (Reservation) -> Unit,
    onCancelReservation: (String) -> Unit
) {
    val reservations = state.reservations.sortedWith(
        compareByDescending<Reservation> { it.status == ReservationStatus.ACTIVE && it.expiresAt > now }
            .thenByDescending { it.createdAt }
    )

    Scaffold(
        topBar = {
            AppTopBar(
                title = "我的预约记录",
                subtitle = "共 ${reservations.size} 条",
                onBack = onBack
            )
        }
    ) { padding ->
        if (reservations.isEmpty()) {
            Column(Modifier.padding(padding)) {
                EmptyPlaceholder(
                    title = "暂无预约记录",
                    description = "在停车场车位图中选择空闲车位即可预约，车位将为您保留 ${state.reservationHoldMinutes} 分钟"
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items = reservations, key = { it.id }) { reservation ->
                    ReservationRecordCard(
                        reservation = reservation,
                        now = now,
                        onNavigate = { onNavigateReservation(reservation) },
                        onCancel = { onCancelReservation(reservation.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReservationRecordCard(
    reservation: Reservation,
    now: Long,
    onNavigate: () -> Unit,
    onCancel: () -> Unit
) {
    val active = reservation.status == ReservationStatus.ACTIVE && reservation.expiresAt > now
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    text = reservation.lotName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                ReservationStatusChip(reservation.status)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "${reservation.floorName} · 车位 ${reservation.spotCode}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "预约时间 ${formatDateTime(reservation.createdAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (active) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "剩余保留 ${formatCountdown(reservation.expiresAt - now)} · 超时后自动释放",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onNavigate,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("去导航") }
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("取消预约") }
                }
            }
        }
    }
}
