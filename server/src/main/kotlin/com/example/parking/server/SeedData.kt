package com.example.parking.server

import java.util.Random

/**
 * 停车场基础数据（首次启动时写入 SQLite）。
 * 车位编号规则与 App 端保持一致：{lotId}_{floorId}_{code}，便于 App 把服务端状态渲染到本地室内地图上。
 */
object SeedData {

    data class FloorSeed(val id: String, val name: String, val spotsPerRow: Int, val seed: Int)

    data class LotSeed(
        val id: String,
        val name: String,
        val address: String,
        val distanceMeters: Int,
        val openHours: String,
        val priceDescription: String,
        val tags: List<String>,
        val latitude: Double,
        val longitude: Double,
        val entranceName: String,
        val geoFenceMeters: Int,
        val entryFloorId: String,
        val floors: List<FloorSeed>
    )

    val lots: List<LotSeed> = listOf(
        LotSeed(
            id = "gaoke",
            name = "高科大厦地上停车场",
            address = "武汉市洪山区佳园路 2 号（珞喻东路与佳园路交叉口）",
            distanceMeters = 850,
            openHours = "24 小时开放",
            priceDescription = "首小时 4 元，之后 2 元/小时，24 小时封顶 30 元",
            tags = listOf("已接入室内导航", "支持车位预约", "充电车位"),
            latitude = 30.5085,
            longitude = 114.4274,
            entranceName = "佳园路入口",
            geoFenceMeters = 50,
            entryFloorId = "B1",
            floors = listOf(
                FloorSeed("B1", "B1 层", 15, 11),
                FloorSeed("B2", "B2 层", 15, 23)
            )
        ),
        LotSeed(
            id = "huigu",
            name = "武汉慧谷时空-门前停车场",
            address = "武汉市洪山区珞喻东路 4 号（珞喻东路与佳园路交叉口）",
            distanceMeters = 2400,
            openHours = "24 小时开放",
            priceDescription = "首小时 5 元，之后 2.5 元/小时，24 小时封顶 35 元",
            tags = listOf("已接入室内导航", "预约优先入场", "靠近写字楼入口"),
            latitude = 30.5078,
            longitude = 114.4288,
            entranceName = "珞喻东路入口",
            geoFenceMeters = 50,
            entryFloorId = "B1",
            floors = listOf(
                FloorSeed("B1", "B1 层", 10, 37),
                FloorSeed("B2", "B2 层", 10, 53),
                FloorSeed("B3", "B3 层", 10, 71)
            )
        )
    )

    data class SpotSeed(val id: String, val code: String, val status: String)

    /** 生成某楼层全部车位：4 排（A-D 排），每排 spotsPerRow 个 */
    fun floorSpots(lotId: String, floor: FloorSeed): List<SpotSeed> {
        val rowNames = listOf("A", "B", "C", "D")
        val random = Random((lotId.hashCode() * 31 + floor.seed).toLong())
        return buildList {
            rowNames.forEach { row ->
                for (index in 1..floor.spotsPerRow) {
                    val code = "$row${index.toString().padStart(2, '0')}"
                    val value = random.nextFloat()
                    val status = when {
                        value < 0.40f -> "OCCUPIED"
                        value < 0.47f -> "RESERVED_OTHER"
                        else -> "FREE"
                    }
                    add(SpotSeed(id = "${lotId}_${floor.id}_$code", code = code, status = status))
                }
            }
        }
    }
}
