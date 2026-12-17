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
            entryFloorId = "B1",
            floors = listOf(
                FloorSeed("B1", "B1 层", 15, 11),
                FloorSeed("B2", "B2 层", 15, 23)
            )
        ),
        LotSeed(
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
