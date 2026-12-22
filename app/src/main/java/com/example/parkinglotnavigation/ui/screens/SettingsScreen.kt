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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.parkinglotnavigation.data.AppSettings
import com.example.parkinglotnavigation.data.DataSourceType
import com.example.parkinglotnavigation.data.DistanceUnit
import com.example.parkinglotnavigation.data.SyncStatus
import com.example.parkinglotnavigation.ui.components.AppTopBar
import com.example.parkinglotnavigation.ui.components.InfoChip
import com.example.parkinglotnavigation.ui.components.SectionCard
import com.example.parkinglotnavigation.ui.theme.Teal100
import com.example.parkinglotnavigation.ui.theme.Teal700

@Composable
fun SettingsScreen(
    settings: AppSettings,
    lotCount: Int,
    dataSource: DataSourceType,
    syncStatus: SyncStatus,
    serverUrl: String,
    onBack: () -> Unit,
    onVoiceGuidanceChange: (Boolean) -> Unit,
    onDistanceUnitChange: (DistanceUnit) -> Unit,
    onNotificationsChange: (Boolean) -> Unit,
    onDataSourceChange: (DataSourceType) -> Unit
) {
    Scaffold(
        topBar = { AppTopBar(title = "设置", onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionCard {
                Text("导航设置", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                SettingSwitchRow(
                    title = "导航语音",
                    description = "室内导航转弯、到达车位时进行语音播报",
                    checked = settings.voiceGuidance,
                    onCheckedChange = onVoiceGuidanceChange
                )
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Text(
                    text = "距离单位",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(4.dp))
                Column(Modifier.selectableGroup()) {
                    OptionRow(
                        label = "米（850 米）",
                        selected = settings.distanceUnit == DistanceUnit.METER,
                        onClick = { onDistanceUnitChange(DistanceUnit.METER) }
                    )
                    OptionRow(
                        label = "公里（0.9 公里）",
                        selected = settings.distanceUnit == DistanceUnit.KILOMETER,
                        onClick = { onDistanceUnitChange(DistanceUnit.KILOMETER) }
                    )
                }
            }

            SectionCard {
                Text("数据源", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "车位状态与预约由停车场后台管理系统统一管理；室内地图（车道、路网、车位坐标）仍使用本地数据。切换后需重新登录。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Column(Modifier.selectableGroup()) {
                    OptionRow(
                        label = "本地演示数据（内置模拟，离线可用）",
                        selected = dataSource == DataSourceType.LOCAL,
                        onClick = { onDataSourceChange(DataSourceType.LOCAL) }
                    )
                    OptionRow(
                        label = "后台管理系统（Spring Boot + MySQL）",
                        selected = dataSource == DataSourceType.REMOTE,
                        onClick = { onDataSourceChange(DataSourceType.REMOTE) }
                    )
                }
                Spacer(Modifier.height(6.dp))
                InfoLine("服务地址", serverUrl)
                InfoLine("连接状态", syncStatusLabel(syncStatus))
            }

            SectionCard {
                Text("消息通知", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                SettingSwitchRow(
                    title = "预约与入场提醒",
                    description = "预约即将超时释放、到达停车场入口时提醒",
                    checked = settings.notifications,
                    onCheckedChange = onNotificationsChange
                )
            }

            SectionCard {
                Text("关于", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                InfoLine("应用版本", "v1.0.0（MVP）")
                InfoLine("已接入停车场", "$lotCount 个")
                InfoLine("室外导航", "调起高德地图，终点为停车场入口坐标")
                InfoLine("室内导航", "自研室内路网 + 有向图最优路径规划")
                InfoLine("室内定位", "演示环境模拟蓝牙信标定位，精度约 2 米")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoChip(text = "支持 Android 8.0+", container = Teal100, contentColor = Teal700)
                    InfoChip(text = "位置信息加密传输")
                }
            }

            Text(
                text = "车位状态每 5 秒刷新一次；预约保留 30 分钟，超时未入场自动释放。后台模式下预约与车位状态由服务端统一管理，断网时展示本地缓存。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun OptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun syncStatusLabel(status: SyncStatus): String = when (status) {
    SyncStatus.LOCAL -> "本地数据（无需网络）"
    SyncStatus.SYNCING -> "同步中…"
    SyncStatus.ONLINE -> "已连接后端"
    SyncStatus.OFFLINE -> "未连接，请检查后端服务"
}
