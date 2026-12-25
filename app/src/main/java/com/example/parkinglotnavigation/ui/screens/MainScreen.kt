@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.parkinglotnavigation.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.parkinglotnavigation.data.DistanceUnit
import com.example.parkinglotnavigation.data.ParkingLot
import com.example.parkinglotnavigation.data.ParkingState
import com.example.parkinglotnavigation.data.Reservation
import com.example.parkinglotnavigation.ui.MainTab
import com.example.parkinglotnavigation.ui.components.AppIcons
import com.example.parkinglotnavigation.ui.components.AppTopBar
import com.example.parkinglotnavigation.ui.components.EmptyPlaceholder
import com.example.parkinglotnavigation.ui.components.InfoChip
import com.example.parkinglotnavigation.ui.theme.SpotFree
import com.example.parkinglotnavigation.ui.theme.SpotMine
import com.example.parkinglotnavigation.ui.theme.Teal100
import com.example.parkinglotnavigation.ui.theme.Teal700
import com.example.parkinglotnavigation.util.formatDistance

@Composable
fun MainScreen(
    state: ParkingState,
    now: Long,
    activeTab: MainTab,
    onTabChange: (MainTab) -> Unit,
    onOpenLot: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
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
    Scaffold(
        topBar = {
            when (activeTab) {
                MainTab.HOME -> AppTopBar(
                    title = "附近停车场",
                    subtitle = "共 ${state.lots.size} 个停车场 · 室内导航 ${state.lots.count { it.navEnabled && it.floors.isNotEmpty() }} 个 · 每 5 秒刷新"
                )

                MainTab.FAVORITES -> AppTopBar(
                    title = "我的收藏",
                    subtitle = "常用停车场快速入口"
                )

                MainTab.PROFILE -> AppTopBar(title = "我的")
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = activeTab == MainTab.HOME,
                    onClick = { onTabChange(MainTab.HOME) },
                    icon = { Icon(AppIcons.Home, contentDescription = "首页") },
                    label = { Text("首页") }
                )
                NavigationBarItem(
                    selected = activeTab == MainTab.FAVORITES,
                    onClick = { onTabChange(MainTab.FAVORITES) },
                    icon = { Icon(AppIcons.Favorite, contentDescription = "收藏") },
                    label = { Text("收藏") }
                )
                NavigationBarItem(
                    selected = activeTab == MainTab.PROFILE,
                    onClick = { onTabChange(MainTab.PROFILE) },
                    icon = { Icon(AppIcons.Person, contentDescription = "我的") },
                    label = { Text("我的") }
                )
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (activeTab) {
                MainTab.HOME -> HomeContent(
                    state = state,
                    onOpenLot = onOpenLot,
                    onToggleFavorite = onToggleFavorite
                )

                MainTab.FAVORITES -> FavoritesContent(
                    state = state,
                    onOpenLot = onOpenLot,
                    onToggleFavorite = onToggleFavorite
                )

                MainTab.PROFILE -> ProfileContent(
                    state = state,
                    now = now,
                    onOpenHistory = onOpenHistory,
                    onOpenSettings = onOpenSettings,
                    onOpenFavorites = onOpenFavorites,
                    onOpenPayment = onOpenPayment,
                    onOpenVehicles = onOpenVehicles,
                    onOpenMonthlyCards = onOpenMonthlyCards,
                    onOpenFindCar = onOpenFindCar,
                    onOpenNotices = onOpenNotices,
                    onOpenInvoices = onOpenInvoices,
                    onOpenRefunds = onOpenRefunds,
                    onNavigateReservation = onNavigateReservation,
                    onCancelReservation = onCancelReservation,
                    onLogout = onLogout
                )
            }
        }
    }
}

private enum class SortMode(val label: String) {
    DISTANCE("距离优先"),
    AVAILABILITY("空位优先")
}

@Composable
private fun HomeContent(
    state: ParkingState,
    onOpenLot: (String) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var sortName by rememberSaveable { mutableStateOf(SortMode.DISTANCE.name) }
    val sortMode = runCatching { SortMode.valueOf(sortName) }.getOrDefault(SortMode.DISTANCE)

    val lots = state.lots
        .filter { lot ->
            query.isBlank() ||
                lot.name.contains(query.trim(), ignoreCase = true) ||
                lot.address.contains(query.trim(), ignoreCase = true)
        }
        .sortedWith(
            when (sortMode) {
                SortMode.DISTANCE -> compareBy { it.distanceMeters }
                SortMode.AVAILABILITY -> compareByDescending { state.freeCount(it) }
            }
        )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("搜索停车场名称或地址") },
                leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(AppIcons.Clear, contentDescription = "清空")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )
        }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SortMode.entries.forEach { mode ->
                    FilterChip(
                        selected = sortMode == mode,
                        onClick = { sortName = mode.name },
                        label = { Text(mode.label) }
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "共 ${lots.size} 个",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (lots.isEmpty()) {
            item {
                EmptyPlaceholder(
                    title = "没有找到相关停车场",
                    description = if (state.lots.isEmpty()) {
                        "管理端尚未配置车场，或与后台服务的连接尚未建立"
                    } else {
                        "试试其他关键词"
                    }
                )
            }
        } else {
            items(items = lots, key = { it.id }) { lot ->
                ParkingLotCard(
                    lot = lot,
                    freeCount = state.freeCount(lot),
                    favorite = lot.id in state.favorites,
                    distanceUnit = state.settings.distanceUnit,
                    onClick = { onOpenLot(lot.id) },
                    onToggleFavorite = { onToggleFavorite(lot.id) }
                )
            }
        }
        item {
            Text(
                text = "车位状态由停车场硬件实时同步，室内地图与路网由管理端统一配置下发。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun FavoritesContent(
    state: ParkingState,
    onOpenLot: (String) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    val favorites = state.lots.filter { it.id in state.favorites }
    if (favorites.isEmpty()) {
        EmptyPlaceholder(
            title = "还没有收藏停车场",
            description = "在停车场卡片右上角点击爱心即可收藏常用停车场"
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(items = favorites, key = { it.id }) { lot ->
            ParkingLotCard(
                lot = lot,
                freeCount = state.freeCount(lot),
                favorite = true,
                distanceUnit = state.settings.distanceUnit,
                onClick = { onOpenLot(lot.id) },
                onToggleFavorite = { onToggleFavorite(lot.id) }
            )
        }
    }
}

@Composable
private fun ParkingLotCard(
    lot: ParkingLot,
    freeCount: Int,
    favorite: Boolean,
    distanceUnit: DistanceUnit,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val total = lot.totalSpots.coerceAtLeast(1)
    val ratio = (freeCount.toFloat() / total).coerceIn(0f, 1f)
    val freeColor = when {
        freeCount >= 20 -> SpotFree
        freeCount >= 8 -> SpotMine
        else -> MaterialTheme.colorScheme.error
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = lot.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = lot.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (favorite) AppIcons.Favorite else AppIcons.FavoriteBorder,
                        contentDescription = if (favorite) "取消收藏" else "收藏",
                        tint = if (favorite) SpotMine else MaterialTheme.colorScheme.outline
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (lot.navEnabled && lot.floors.isNotEmpty()) {
                    InfoChip(
                        text = "室内导航",
                        container = Teal100,
                        contentColor = Teal700
                    )
                } else {
                    InfoChip(text = "导航配置中")
                }
                InfoChip(text = lot.tags.firstOrNull() ?: "支持预约")
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = AppIcons.LocationOn,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (lot.distanceMeters > 0) {
                        formatDistance(lot.distanceMeters, distanceUnit)
                    } else {
                        "距离未知"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "共 $total 个车位",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "$freeCount",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = freeColor
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "空闲",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(50))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(ratio)
                        .height(6.dp)
                        .background(freeColor.copy(alpha = 0.75f), RoundedCornerShape(50))
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = lot.openHours + " · " + lot.priceDescription,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
