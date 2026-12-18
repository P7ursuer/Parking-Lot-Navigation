package com.example.parkinglotnavigation.domain

import com.example.parkinglotnavigation.data.IndoorFloor
import com.example.parkinglotnavigation.data.Spot
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

data class RoutePoint(
    val x: Float,
    val y: Float,
    val nodeId: String? = null,
    val spotId: String? = null
)

enum class TurnType { STRAIGHT, LEFT, RIGHT, UTURN, ARRIVE }

data class RouteStep(
    val pointIndex: Int,
    val point: RoutePoint,
    val turn: TurnType,
    val distanceFromStart: Float
)

data class IndoorRoute(
    val points: List<RoutePoint>,
    val steps: List<RouteStep>,
    val totalDistance: Float
) {
    fun positionAt(traveled: Float): RoutePoint {
        if (points.isEmpty()) return RoutePoint(0f, 0f)
        if (traveled <= 0f) return points.first()
        var remaining = traveled
        for (i in 1 until points.size) {
            val segment = distance(points[i - 1], points[i])
            if (remaining <= segment && segment > 0f) {
                val ratio = remaining / segment
                return RoutePoint(
                    x = points[i - 1].x + (points[i].x - points[i - 1].x) * ratio,
                    y = points[i - 1].y + (points[i].y - points[i - 1].y) * ratio
                )
            }
            remaining -= segment
        }
        return points.last()
    }

    /** 当前应该提示的转向步骤；没有转向时返回终点步骤 */
    fun nextStep(traveled: Float): RouteStep? =
        steps.firstOrNull { it.distanceFromStart > traveled + 1.5f } ?: steps.lastOrNull()

    fun remainingDistance(traveled: Float): Float = (totalDistance - traveled).coerceAtLeast(0f)

    /** 将室内真实定位 (x, y) 投影到规划路线，返回已行驶距离（米） */
    fun projectedTraveled(x: Float, y: Float): Float {
        if (points.size < 2) return 0f
        val target = RoutePoint(x, y)
        var bestDistance = Float.MAX_VALUE
        var bestTraveled = 0f
        var cumulative = 0f
        for (i in 0 until points.size - 1) {
            val a = points[i]
            val b = points[i + 1]
            val t = projectParam(a, b, target)
            val projected = RoutePoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
            val segmentLength = distance(a, b)
            val d = distance(projected, target)
            if (d < bestDistance) {
                bestDistance = d
                bestTraveled = cumulative + segmentLength * t
            }
            cumulative += segmentLength
        }
        return bestTraveled.coerceIn(0f, totalDistance)
    }

    private fun projectParam(a: RoutePoint, b: RoutePoint, p: RoutePoint): Float {
        val abx = b.x - a.x
        val aby = b.y - a.y
        val lengthSq = abx * abx + aby * aby
        if (lengthSq < 0.0001f) return 0f
        return (((p.x - a.x) * abx + (p.y - a.y) * aby) / lengthSq).coerceIn(0f, 1f)
    }

    companion object {
        fun distance(a: RoutePoint, b: RoutePoint): Float = hypot(b.x - a.x, b.y - a.y)
    }
}

/**
 * 室内路径规划：在有向路网上使用 Dijkstra，单向车道只会保留合法行驶方向。
 */
object IndoorRouter {

    fun plan(floor: IndoorFloor, startNodeId: String, target: Spot): IndoorRoute? {
        val nodePath = shortestPath(floor, startNodeId, target.accessNodeId) ?: return null
        val points = buildRoutePoints(floor, nodePath, target)
        return buildRoute(points)
    }

    fun planFromPosition(floor: IndoorFloor, x: Float, y: Float, target: Spot): IndoorRoute? {
        val start = nearestNodeId(floor, x, y) ?: return null
        return plan(floor, start, target)
    }

    fun nearestNodeId(floor: IndoorFloor, x: Float, y: Float): String? {
        val outgoing = floor.edges.map { it.from }.toSet()
        return floor.nodes
            .asSequence()
            .filter { it.id in outgoing }
            .minByOrNull { hypot(it.x - x, it.y - y) }
            ?.id
    }

    private fun buildRoutePoints(floor: IndoorFloor, nodePath: List<String>, target: Spot): List<RoutePoint> {
        val nodeById = floor.nodes.associateBy { it.id }
        val points = nodePath.mapNotNull { id ->
            nodeById[id]?.let { RoutePoint(it.x, it.y, nodeId = id) }
        }.toMutableList()
        points += RoutePoint(target.centerX, target.centerY, spotId = target.id)
        return points
    }

    private fun buildRoute(points: List<RoutePoint>): IndoorRoute {
        val cumulative = FloatArray(points.size)
        for (i in 1 until points.size) {
            cumulative[i] = cumulative[i - 1] + IndoorRoute.distance(points[i - 1], points[i])
        }
        val total = cumulative.lastOrNull() ?: 0f

        val steps = mutableListOf<RouteStep>()
        for (i in 1 until points.size - 1) {
            val turn = turnAt(points[i - 1], points[i], points[i + 1])
            if (turn == TurnType.LEFT || turn == TurnType.RIGHT || turn == TurnType.UTURN) {
                // 距离终点很近的转向不单独播报，直接作为到达提示
                if (total - cumulative[i] > 8f) {
                    steps += RouteStep(i, points[i], turn, cumulative[i])
                }
            }
        }
        steps += RouteStep(points.lastIndex, points.last(), TurnType.ARRIVE, total)
        return IndoorRoute(points = points, steps = steps, totalDistance = total)
    }

    private fun turnAt(a: RoutePoint, b: RoutePoint, c: RoutePoint): TurnType {
        val v1x = b.x - a.x
        val v1y = b.y - a.y
        val v2x = c.x - b.x
        val v2y = c.y - b.y
        val len1 = sqrt(v1x * v1x + v1y * v1y)
        val len2 = sqrt(v2x * v2x + v2y * v2y)
        if (len1 < 0.01f || len2 < 0.01f) return TurnType.STRAIGHT
        val cross = (v1x * v2y - v1y * v2x) / (len1 * len2)
        val dot = (v1x * v2x + v1y * v2y) / (len1 * len2)
        val angle = Math.toDegrees(atan2(cross.toDouble(), dot.toDouble()))
        return when {
            abs(angle) <= 25.0 -> TurnType.STRAIGHT
            abs(angle) >= 155.0 -> TurnType.UTURN
            angle > 0 -> TurnType.RIGHT
            else -> TurnType.LEFT
        }
    }

    private fun shortestPath(floor: IndoorFloor, startId: String, goalId: String): List<String>? {
        if (startId == goalId) return listOf(startId)
        val nodeById = floor.nodes.associateBy { it.id }
        if (startId !in nodeById || goalId !in nodeById) return null

        val adjacency = mutableMapOf<String, MutableList<Pair<String, Float>>>()
        floor.edges.forEach { edge ->
            val from = nodeById[edge.from] ?: return@forEach
            val to = nodeById[edge.to] ?: return@forEach
            adjacency.getOrPut(edge.from) { mutableListOf() }
                .add(edge.to to hypot(to.x - from.x, to.y - from.y))
        }

        val distances = mutableMapOf<String, Float>().withDefault { Float.MAX_VALUE }
        val previous = mutableMapOf<String, String>()
        val settled = mutableSetOf<String>()
        distances[startId] = 0f
        val queue = PriorityQueue<Pair<String, Float>>(compareBy { it.second })
        queue += startId to 0f

        while (queue.isNotEmpty()) {
            val (current, currentDistance) = queue.poll()
            if (current in settled) continue
            if (current == goalId) break
            settled += current
            adjacency[current].orEmpty().forEach { (next, weight) ->
                if (next in settled) return@forEach
                val candidate = currentDistance + weight
                if (candidate < (distances[next] ?: Float.MAX_VALUE)) {
                    distances[next] = candidate
                    previous[next] = current
                    queue += next to candidate
                }
            }
        }

        if (startId != goalId && goalId !in previous) return null
        val path = mutableListOf(goalId)
        var cursor = goalId
        while (cursor != startId) {
            cursor = previous[cursor] ?: return null
            path += cursor
        }
        return path.reversed()
    }

    fun maneuverLabel(turn: TurnType): String = when (turn) {
        TurnType.LEFT -> "左转"
        TurnType.RIGHT -> "右转"
        TurnType.UTURN -> "掉头"
        TurnType.STRAIGHT -> "直行"
        TurnType.ARRIVE -> "到达车位"
    }
}
