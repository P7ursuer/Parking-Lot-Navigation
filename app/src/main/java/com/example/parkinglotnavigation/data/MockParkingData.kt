package com.example.parkinglotnavigation.data

import kotlin.math.abs
import kotlin.random.Random

/**
 * 演示数据：当前阶段已接入 2 个完成室内导航改造的停车场。
 * 每个楼层都带有车位几何、车道、承重柱、关键设施与可通行路网（含单行道方向）。
 */
object MockParkingData {

    fun lots(): List<ParkingLot> = listOf(wandaLot(), hospitalLot())

    private fun wandaLot(): ParkingLot {
        val floors = listOf(
            buildFloor("wanda", "B1", "B1 层", spotsPerRow = 15, seed = 11, elevatorFactor = 0.72f),
            buildFloor("wanda", "B2", "B2 层", spotsPerRow = 15, seed = 23, elevatorFactor = 0.35f)
        )
        return ParkingLot(
            id = "wanda",
            name = "万象城·地下停车场",
            address = "湖滨路 66 号 万象城 B1-B2",
            distanceMeters = 850,
            openHours = "24 小时开放",
            priceDescription = "首小时 6 元，之后 3 元/小时，24 小时封顶 50 元",
            tags = listOf("已接入室内导航", "支持车位预约", "充电车位"),
            latitude = 31.230416,
            longitude = 121.473701,
            entranceName = "湖滨路南门入口",
            geoFenceMeters = 50,
            floors = floors,
            entryFloorId = "B1"
        )
    }

    private fun hospitalLot(): ParkingLot {
        val floors = listOf(
            buildFloor("hospital", "B1", "B1 层", spotsPerRow = 10, seed = 37, elevatorFactor = 0.30f),
            buildFloor("hospital", "B2", "B2 层", spotsPerRow = 10, seed = 53, elevatorFactor = 0.65f),
            buildFloor("hospital", "B3", "B3 层", spotsPerRow = 10, seed = 71, elevatorFactor = 0.48f)
        )
        return ParkingLot(
            id = "hospital",
            name = "市第一人民医院停车场",
            address = "复兴中路 118 号 门诊楼下",
            distanceMeters = 2400,
            openHours = "06:00 - 22:30",
            priceDescription = "首小时 8 元，之后 4 元/小时，就医车辆凭单优惠",
            tags = listOf("已接入室内导航", "预约优先入场", "靠近门诊电梯"),
            latitude = 31.218532,
            longitude = 121.465534,
            entranceName = "复兴中路北门入口",
            geoFenceMeters = 50,
            floors = floors,
            entryFloorId = "B1"
        )
    }

    /** 建立一个标准地下车库楼层：两条东西向单行车道 + 两端南北向连接车道 + 四排车位 */
    private fun buildFloor(
        lotId: String,
        floorId: String,
        floorName: String,
        spotsPerRow: Int,
        seed: Int,
        elevatorFactor: Float
    ): IndoorFloor {
        val spotWidth = 4.6f
        val spotStep = 5f
        val firstSpotX = 14f
        val leftLaneX = 8f
        val rightLaneX = firstSpotX + (spotsPerRow - 1) * spotStep + spotWidth + 4f
        val mapWidth = rightLaneX + 4f
        val mapHeight = 54f
        val upperAisleY = 13f
        val lowerAisleY = 39f
        val rowTopYs = listOf(3f, 16f, 29f, 42f)
        val rowNames = listOf("A", "B", "C", "D")

        val nodes = mutableListOf<MapNode>()
        val edges = mutableListOf<MapEdge>()
        val spots = mutableListOf<Spot>()
        val elevatorX = leftLaneX + (rightLaneX - leftLaneX) * elevatorFactor

        // 两端南北向连接车道（单向向下），中间为车位与东西向单行车道
        nodes += MapNode(id = "a1_left", x = leftLaneX, y = upperAisleY)
        nodes += MapNode(id = "a2_left", x = leftLaneX, y = lowerAisleY)
        nodes += MapNode(id = "a1_right", x = rightLaneX, y = upperAisleY)
        nodes += MapNode(id = "a2_right", x = rightLaneX, y = lowerAisleY)
        edges += MapEdge("a1_left", "a2_left")
        edges += MapEdge("a1_right", "a2_right")

        nodes += MapNode(id = "entry", x = 1f, y = upperAisleY)
        nodes += MapNode(id = "exit", x = 1f, y = lowerAisleY)
        edges += MapEdge("entry", "a1_left")
        edges += MapEdge("a2_left", "exit")

        for (index in 0 until spotsPerRow) {
            val centerX = firstSpotX + index * spotStep + spotWidth / 2f
            nodes += MapNode(id = "a1_$index", x = centerX, y = upperAisleY)
            nodes += MapNode(id = "a2_$index", x = centerX, y = lowerAisleY)
        }
        // 上排车道自西向东单向行驶，下排车道自东向西单向行驶
        edges += MapEdge("a1_left", "a1_0")
        edges += MapEdge("a1_${spotsPerRow - 1}", "a1_right")
        edges += MapEdge("a2_right", "a2_${spotsPerRow - 1}")
        edges += MapEdge("a2_0", "a2_left")
        for (index in 0 until spotsPerRow - 1) {
            edges += MapEdge("a1_$index", "a1_${index + 1}")
            edges += MapEdge("a2_${index + 1}", "a2_$index")
        }

        for (row in 0..3) {
            val accessNodeId = if (row < 2) "a1_%d" else "a2_%d"
            for (index in 0 until spotsPerRow) {
                val code = "${rowNames[row]}${(index + 1).toString().padStart(2, '0')}"
                val spotId = "${lotId}_${floorId}_$code"
                val centerX = firstSpotX + index * spotStep + spotWidth / 2f
                val nearElevator = abs(centerX - elevatorX) <= 15f
                val desc = when {
                    nearElevator -> "靠近电梯厅，步行至电梯约 ${(abs(centerX - elevatorX) / 8f).toInt() + 1} 分钟"
                    index <= 2 -> "靠近入口坡道"
                    index >= spotsPerRow - 3 -> "靠近出口方向"
                    else -> "场内中部区域，靠近承重柱 B${row + 1}"
                }
                spots += Spot(
                    id = spotId,
                    code = code,
                    floorId = floorId,
                    x = firstSpotX + index * spotStep,
                    y = rowTopYs[row],
                    width = spotWidth,
                    height = 7f,
                    accessNodeId = accessNodeId.format(index),
                    charging = (index + row * 3 + seed) % 7 == 0,
                    nearElevator = nearElevator,
                    positionDesc = desc
                )
            }
        }

        val lanes = buildList {
            add(Lane(MapPoint(leftLaneX, upperAisleY), MapPoint(rightLaneX, upperAisleY)))
            add(Lane(MapPoint(rightLaneX, lowerAisleY), MapPoint(leftLaneX, lowerAisleY)))
            add(Lane(MapPoint(leftLaneX, upperAisleY), MapPoint(leftLaneX, lowerAisleY)))
            add(Lane(MapPoint(rightLaneX, upperAisleY), MapPoint(rightLaneX, lowerAisleY)))
            add(Lane(MapPoint(1f, upperAisleY), MapPoint(leftLaneX, upperAisleY)))
            add(Lane(MapPoint(1f, lowerAisleY), MapPoint(leftLaneX, lowerAisleY)))
        }

        val pillars = buildList {
            var x = firstSpotX + 6f
            while (x < rightLaneX - 4f) {
                if (abs(x - elevatorX) > 9f) add(Pillar(x, 26f))
                x += 14f
            }
            add(Pillar(firstSpotX + 2f, 1.2f, width = 1.2f, height = 1.2f))
            add(Pillar(rightLaneX - 6f, 1.2f, width = 1.2f, height = 1.2f))
        }

        val landmarks = listOf(
            Landmark(LandmarkType.ENTRANCE, 1.0f, upperAisleY, "入口"),
            Landmark(LandmarkType.EXIT, 1.0f, lowerAisleY, "出口"),
            Landmark(LandmarkType.ELEVATOR, elevatorX, 26f, "电梯厅"),
            Landmark(LandmarkType.STAIRS, (elevatorX - 22f).coerceAtLeast(leftLaneX + 6f), 26f, "楼梯")
        )

        return IndoorFloor(
            id = floorId,
            name = floorName,
            width = mapWidth,
            height = mapHeight,
            spots = spots,
            lanes = lanes,
            pillars = pillars,
            landmarks = landmarks,
            nodes = nodes,
            edges = edges,
            entryNodeId = "entry",
            exitNodeId = "exit",
            elevatorX = elevatorX
        )
    }

    /** 初始车位占用情况，用固定种子保证每次启动一致 */
    fun initialStatuses(lots: List<ParkingLot>): Map<String, SpotStatus> {
        val statuses = mutableMapOf<String, SpotStatus>()
        lots.forEach { lot ->
            lot.floors.forEach { floor ->
                val random = Random((lot.id.hashCode() * 31 + floor.id.hashCode()).toLong())
                floor.spots.forEach { spot ->
                    val value = random.nextFloat()
                    statuses[spot.id] = when {
                        value < 0.40f -> SpotStatus.OCCUPIED
                        value < 0.47f -> SpotStatus.RESERVED_OTHER
                        else -> SpotStatus.FREE
                    }
                }
            }
        }
        return statuses
    }
}
