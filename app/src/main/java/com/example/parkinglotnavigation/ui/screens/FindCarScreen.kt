@file:OptIn(ExperimentalMaterial3Api::class)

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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.parkinglotnavigation.data.CurrentParking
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
 * 反向寻车：按车牌找回车辆所在车场、楼层与车位，并可直接室内导航。
 */
@Composable
fun FindCarScreen(
    initialPlate: String,
    current: CurrentParking?,
    loading: Boolean,
    error: String?,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onNavigate: (CurrentParking) -> Unit
) {
    var plate by rememberSaveable { mutableStateOf(initialPlate) }

    Scaffold(
        topBar = {
            AppTopBar(
                title = "反向寻车",
                subtitle = "查询车辆当前停放车位并导航过去",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionCard {
                OutlinedTextField(
                    value = plate,
                    onValueChange = { plate = it.uppercase(Locale.CHINA) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("请输入车牌号") },
                    leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { onSearch(plate) },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !loading && plate.isNotBlank()
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.height(18.dp).width(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (loading) "查询中…" else "查询我的车位")
                }
                if (error != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }

            val parking = current
            if (parking != null && parking.parked) {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "我的车位",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.weight(1f))
                        InfoChip(text = parking.plateNo, container = Teal100, contentColor = Teal700)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "${parking.spotNo ?: "--"}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Teal700
                    )
                    Text(
                        text = listOfNotNull(parking.lotName, parking.floorName).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    Row {
                        Column(Modifier.weight(1f)) {
                            Text("入场时间", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                parking.entranceTime?.let { formatDateTime(it) } ?: "--",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text("已停时长", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${parking.parkingMinutes} 分钟", style = MaterialTheme.typography.bodySmall)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("待缴费用", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("￥${formatMoney(parking.feeAmount)}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { onNavigate(parking) },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        enabled = !parking.spotId.isNullOrBlank()
                    ) {
                        Icon(AppIcons.LocationOn, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("室内导航到车位")
                    }
                }
            } else if (current != null && !current.parked) {
                EmptyPlaceholder(
                    title = "车辆当前不在场内",
                    description = "确认入场或道闸识别后，可在此查看车位并导航"
                )
            } else {
                EmptyPlaceholder(
                    title = "输入车牌查找车辆",
                    description = "支持已绑定车牌与当前在场车辆"
                )
            }
        }
    }
}
