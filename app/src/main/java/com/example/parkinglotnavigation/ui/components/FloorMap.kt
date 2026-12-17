package com.example.parkinglotnavigation.ui.components

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.parkinglotnavigation.data.IndoorFloor
import com.example.parkinglotnavigation.data.Landmark
import com.example.parkinglotnavigation.data.LandmarkType
import com.example.parkinglotnavigation.data.Spot
import com.example.parkinglotnavigation.data.SpotStatus
import com.example.parkinglotnavigation.domain.IndoorRoute
import com.example.parkinglotnavigation.domain.RoutePoint
import com.example.parkinglotnavigation.ui.theme.ElevatorColor
import com.example.parkinglotnavigation.ui.theme.EntranceColor
import com.example.parkinglotnavigation.ui.theme.ExitColor
import com.example.parkinglotnavigation.ui.theme.MapBackground
import com.example.parkinglotnavigation.ui.theme.MapLane
import com.example.parkinglotnavigation.ui.theme.MapPillar
import com.example.parkinglotnavigation.ui.theme.MapWall
import com.example.parkinglotnavigation.ui.theme.RouteColor
import com.example.parkinglotnavigation.ui.theme.SpotFree
import com.example.parkinglotnavigation.ui.theme.SpotMine
import com.example.parkinglotnavigation.ui.theme.SpotOccupied
import com.example.parkinglotnavigation.ui.theme.SpotReservedOther
import com.example.parkinglotnavigation.ui.theme.SpotSelected
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.roundToInt

fun spotStatusColor(status: SpotStatus): Color = when (status) {
    SpotStatus.FREE -> SpotFree
    SpotStatus.OCCUPIED -> SpotOccupied
    SpotStatus.RESERVED_OTHER -> SpotReservedOther
    SpotStatus.RESERVED_MINE -> SpotMine
}

fun spotStatusLabel(status: SpotStatus): String = when (status) {
    SpotStatus.FREE -> "空闲可预约"
    SpotStatus.OCCUPIED -> "已被占用"
    SpotStatus.RESERVED_OTHER -> "他人已预约"
    SpotStatus.RESERVED_MINE -> "我的预约"
}

private data class MapTransform(val scale: Float, val offsetX: Float, val offsetY: Float)

private fun computeTransform(size: Size, floor: IndoorFloor, padding: Float): MapTransform {
    if (size.width <= 0f || size.height <= 0f) return MapTransform(1f, 0f, 0f)
    val availableWidth = (size.width - padding * 2).coerceAtLeast(1f)
    val availableHeight = (size.height - padding * 2).coerceAtLeast(1f)
    val scale = min(availableWidth / floor.width, availableHeight / floor.height)
    val offsetX = (size.width - floor.width * scale) / 2f
    val offsetY = (size.height - floor.height * scale) / 2f
    return MapTransform(scale, offsetX, offsetY)
}

/**
 * 停车场室内平面图：车位、车道、柱子、电梯/楼梯/出入口、规划路线与实时位置。
 */
@Composable
fun FloorMap(
    floor: IndoorFloor,
    statuses: Map<String, SpotStatus>,
    modifier: Modifier = Modifier,
    selectedSpotId: String? = null,
    targetSpotId: String? = null,
    route: IndoorRoute? = null,
    userPosition: RoutePoint? = null,
    onSpotClick: ((Spot) -> Unit)? = null
) {
    val density = LocalDensity.current
    val paddingPx = with(density) { 10.dp.toPx() }
    val interactionSource = remember { MutableInteractionSource() }

    val spotTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            color = android.graphics.Color.WHITE
            isFakeBoldText = true
        }
    }
    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            color = android.graphics.Color.WHITE
        }
    }

    BoxWithConstraints(modifier = modifier) {
        val transform = computeTransform(
            size = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()),
            floor = floor,
            padding = paddingPx
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRoundRect(
                color = MapBackground,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx())
            )
            withTransform({
                translate(transform.offsetX, transform.offsetY)
                scale(transform.scale, transform.scale, pivot = Offset.Zero)
            }) {
                drawMapContent(
                    floor = floor,
                    statuses = statuses,
                    selectedSpotId = selectedSpotId,
                    targetSpotId = targetSpotId,
                    route = route,
                    userPosition = userPosition,
                    spotTextPaint = spotTextPaint,
                    labelPaint = labelPaint,
                    showSpotCodes = transform.scale > 2.2f
                )
            }
        }

        // 每个车位覆盖一个透明点击区域，避免手动换算触摸坐标
        val click = onSpotClick
        if (click != null && transform.scale > 0f) {
            floor.spots.forEach { spot ->
                val leftPx = (transform.offsetX + spot.x * transform.scale).roundToInt()
                val topPx = (transform.offsetY + spot.y * transform.scale).roundToInt()
                val widthPx = (spot.width * transform.scale).coerceAtLeast(1f).roundToInt()
                val heightPx = (spot.height * transform.scale).coerceAtLeast(1f).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset(leftPx, topPx) }
                        .size(
                            width = with(density) { widthPx.toDp() },
                            height = with(density) { heightPx.toDp() }
                        )
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { click(spot) }
                        )
                )
            }
        }
    }
}

private fun DrawScope.drawMapContent(
    floor: IndoorFloor,
    statuses: Map<String, SpotStatus>,
    selectedSpotId: String?,
    targetSpotId: String?,
    route: IndoorRoute?,
    userPosition: RoutePoint?,
    spotTextPaint: Paint,
    labelPaint: Paint,
    showSpotCodes: Boolean
) {
    // 墙体
    drawRoundRect(
        color = Color.White,
        size = Size(floor.width, floor.height),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.6f)
    )
    drawRoundRect(
        color = MapWall,
        size = Size(floor.width, floor.height),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.6f),
        style = Stroke(width = 0.5f)
    )

    // 车道
    floor.lanes.forEach { lane ->
        drawLine(
            color = MapLane,
            start = Offset(lane.start.x, lane.start.y),
            end = Offset(lane.end.x, lane.end.y),
            strokeWidth = 5.2f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White.copy(alpha = 0.85f),
            start = Offset(lane.start.x, lane.start.y),
            end = Offset(lane.end.x, lane.end.y),
            strokeWidth = 0.16f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.4f, 1.6f)),
            cap = StrokeCap.Round
        )
    }

    // 单行方向箭头
    floor.lanes.filter { it.oneWay }.forEach { lane ->
        val dx = lane.end.x - lane.start.x
        val dy = lane.end.y - lane.start.y
        val length = kotlin.math.hypot(dx, dy)
        if (length < 6f) return@forEach
        val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        listOf(0.3f, 0.7f).forEach { fraction ->
            val x = lane.start.x + dx * fraction
            val y = lane.start.y + dy * fraction
            rotate(degrees = angle, pivot = Offset(x, y)) {
                val arrow = Path().apply {
                    moveTo(x + 0.9f, y)
                    lineTo(x - 0.7f, y - 0.9f)
                    lineTo(x - 0.7f, y + 0.9f)
                    close()
                }
                drawPath(arrow, color = Color.White.copy(alpha = 0.95f))
            }
        }
    }

    // 关键设施
    floor.landmarks.forEach { landmark -> drawLandmark(landmark, labelPaint) }

    // 车位
    floor.spots.forEach { spot ->
        val status = statuses[spot.id] ?: SpotStatus.FREE
        val color = spotStatusColor(status)
        drawRoundRect(
            color = color,
            topLeft = Offset(spot.x, spot.y),
            size = Size(spot.width, spot.height),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(0.8f)
        )
        if (spot.id == targetSpotId) {
            drawRoundRect(
                color = SpotMine,
                topLeft = Offset(spot.x - 0.6f, spot.y - 0.6f),
                size = Size(spot.width + 1.2f, spot.height + 1.2f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.2f),
                style = Stroke(width = 0.8f)
            )
        }
        if (spot.id == selectedSpotId) {
            drawRoundRect(
                color = SpotSelected,
                topLeft = Offset(spot.x - 0.4f, spot.y - 0.4f),
                size = Size(spot.width + 0.8f, spot.height + 0.8f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f),
                style = Stroke(width = 0.45f)
            )
        }
        if (showSpotCodes) {
            spotTextPaint.textSize = 2.1f
            drawContext.canvas.nativeCanvas.drawText(
                spot.code,
                spot.centerX,
                spot.centerY + 0.75f,
                spotTextPaint
            )
        }
    }

    // 承重柱
    floor.pillars.forEach { pillar ->
        drawRoundRect(
            color = MapPillar,
            topLeft = Offset(pillar.x - pillar.width / 2f, pillar.y - pillar.height / 2f),
            size = Size(pillar.width, pillar.height),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(0.2f)
        )
    }

    // 规划路线
    route?.let { planned ->
        if (planned.points.size >= 2) {
            val path = Path().apply {
                moveTo(planned.points.first().x, planned.points.first().y)
                planned.points.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(
                path = path,
                color = Color.White.copy(alpha = 0.95f),
                style = Stroke(width = 5.2f, cap = StrokeCap.Round)
            )
            drawPath(
                path = path,
                color = RouteColor,
                style = Stroke(width = 3.2f, cap = StrokeCap.Round)
            )
            drawRouteArrows(path)
        }
    }

    // 实时位置
    userPosition?.let { position ->
        drawCircle(color = Color.White, radius = 3.6f, center = Offset(position.x, position.y))
        drawCircle(color = RouteColor, radius = 2.5f, center = Offset(position.x, position.y))
        drawCircle(
            color = RouteColor.copy(alpha = 0.25f),
            radius = 5.4f,
            center = Offset(position.x, position.y)
        )
        drawCircle(color = Color.White, radius = 0.7f, center = Offset(position.x, position.y))
    }
}

private fun DrawScope.drawRouteArrows(path: Path) {
    val measure = PathMeasure()
    measure.setPath(path, false)
    val length = measure.length
    if (length < 8f) return
    listOf(0.18f, 0.45f, 0.72f, 0.92f).forEach { fraction ->
        val position = measure.getPosition(length * fraction)
        val tangent = measure.getTangent(length * fraction)
        val angle = Math.toDegrees(atan2(tangent.y.toDouble(), tangent.x.toDouble())).toFloat()
        rotate(degrees = angle, pivot = position) {
            val arrow = Path().apply {
                moveTo(position.x + 1.2f, position.y)
                lineTo(position.x - 0.9f, position.y - 1.0f)
                lineTo(position.x - 0.9f, position.y + 1.0f)
                close()
            }
            drawPath(arrow, color = Color.White)
        }
    }
}

private fun DrawScope.drawLandmark(landmark: Landmark, labelPaint: Paint) {
    val color = when (landmark.type) {
        LandmarkType.ENTRANCE -> EntranceColor
        LandmarkType.EXIT -> ExitColor
        LandmarkType.ELEVATOR -> ElevatorColor
        LandmarkType.STAIRS -> Color(0xFF64748B)
    }
    when (landmark.type) {
        LandmarkType.ENTRANCE, LandmarkType.EXIT -> {
            drawCircle(color = color, radius = 1.5f, center = Offset(landmark.x, landmark.y))
            drawCircle(
                color = Color.White,
                radius = 1.5f,
                center = Offset(landmark.x, landmark.y),
                style = Stroke(width = 0.35f)
            )
            labelPaint.color = android.graphics.Color.DKGRAY
            labelPaint.textSize = 1.9f
            drawContext.canvas.nativeCanvas.drawText(
                landmark.label,
                landmark.x + 4.2f,
                landmark.y + 0.7f,
                labelPaint
            )
        }

        else -> {
            val width = 7f
            val height = 4f
            drawRoundRect(
                color = color,
                topLeft = Offset(landmark.x - width / 2f, landmark.y - height / 2f),
                size = Size(width, height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(0.8f)
            )
            labelPaint.color = android.graphics.Color.WHITE
            labelPaint.textSize = 1.7f
            drawContext.canvas.nativeCanvas.drawText(
                landmark.label,
                landmark.x,
                landmark.y + 0.6f,
                labelPaint
            )
        }
    }
}

/** 室外导航演示地图 */
@Composable
fun OutdoorRouteMap(progress: Float, modifier: Modifier = Modifier) {
    val subtle = Color(0xFFDCE7E0)
    Canvas(modifier = modifier) {
        drawRect(MapBackground)
        val w = size.width
        val h = size.height

        // 街区
        drawRoundRect(
            color = subtle,
            topLeft = Offset(w * 0.05f, h * 0.06f),
            size = Size(w * 0.34f, h * 0.28f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(18f)
        )
        drawRoundRect(
            color = Color(0xFFE7EEF5),
            topLeft = Offset(w * 0.55f, h * 0.1f),
            size = Size(w * 0.36f, h * 0.24f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(18f)
        )
        drawRoundRect(
            color = Color(0xFFE9F1EA),
            topLeft = Offset(w * 0.1f, h * 0.62f),
            size = Size(w * 0.3f, h * 0.28f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(18f)
        )
        drawRoundRect(
            color = Color(0xFFE7EEF5),
            topLeft = Offset(w * 0.58f, h * 0.62f),
            size = Size(w * 0.34f, h * 0.28f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(18f)
        )

        // 道路
        val roadColor = Color.White
        listOf(0.46f, 0.78f).forEach { y ->
            drawLine(roadColor, Offset(0f, h * y), Offset(w, h * y), strokeWidth = 22.dp.toPx())
            drawLine(
                Color(0xFFF2C94C).copy(alpha = 0.6f),
                Offset(0f, h * y),
                Offset(w, h * y),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 14f))
            )
        }
        listOf(0.42f, 0.86f).forEach { x ->
            drawLine(roadColor, Offset(w * x, 0f), Offset(w * x, h), strokeWidth = 22.dp.toPx())
        }

        val start = Offset(w * 0.1f, h * 0.88f)
        val end = Offset(w * 0.82f, h * 0.16f)
        val route = Path().apply {
            moveTo(start.x, start.y)
            cubicTo(w * 0.28f, h * 0.9f, w * 0.3f, h * 0.5f, w * 0.47f, h * 0.43f)
            cubicTo(w * 0.63f, h * 0.37f, w * 0.66f, h * 0.2f, end.x, end.y)
        }
        drawPath(
            path = route,
            color = Color.White,
            style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = route,
            color = Color(0xFF9AA8B4),
            style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
        )

        val measure = PathMeasure()
        measure.setPath(route, false)
        val length = measure.length
        val traveled = Path()
        measure.getSegment(0f, length * progress.coerceIn(0f, 1f), traveled, true)
        drawPath(
            path = traveled,
            color = RouteColor,
            style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
        )

        // 起点
        drawCircle(color = Color.White, radius = 11.dp.toPx(), center = start)
        drawCircle(color = RouteColor, radius = 7.dp.toPx(), center = start)

        // 终点（停车场入口）
        drawCircle(color = Color.White, radius = 15.dp.toPx(), center = end)
        drawCircle(color = SpotMine, radius = 11.dp.toPx(), center = end)

        // 车辆
        val carPosition = measure.getPosition(length * progress.coerceIn(0f, 1f))
        drawCircle(color = Color.White, radius = 12.dp.toPx(), center = carPosition)
        drawCircle(color = Color(0xFF1D4ED8), radius = 8.dp.toPx(), center = carPosition)
        drawCircle(color = Color.White, radius = 3.dp.toPx(), center = carPosition)
    }
}
