package com.example.parkinglotnavigation.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 车场元数据缓存：后台配置包（/api/app/bootstrap）下发的展示字段。
 */
@Entity(tableName = "cached_lot")
data class CachedLotEntity(
    @PrimaryKey val id: String,
    val name: String,
    val address: String,
    val openHours: String,
    val priceDescription: String,
    /** 竖线分隔，便于单列存储 */
    val tags: String,
    val latitude: Double,
    val longitude: Double,
    val entranceName: String,
    val geoFenceMeters: Int,
    val entryFloorId: String,
    val navEnabled: Boolean,
    val updatedAt: Long
)

/** 楼层缓存：包含平面图尺寸、比例尺与出入口节点，字段与配置包对齐 */
@Entity(tableName = "cached_floor", primaryKeys = ["lotId", "id"], indices = [Index("lotId")])
data class CachedFloorEntity(
    val lotId: String,
    val id: String,
    val name: String,
    val sortOrder: Int,
    val width: Float,
    val height: Float,
    val entryNodeId: String,
    val exitNodeId: String,
    val elevatorX: Float,
    val planImageUrl: String?,
    val planWidthPx: Int?,
    val planHeightPx: Int?,
    val metersPerPx: Float?
)

/** 车位几何缓存，主键与室内地图车位一致（lot_floor_code） */
@Entity(tableName = "cached_spot", indices = [Index("lotId"), Index("floorId")])
data class CachedSpotEntity(
    @PrimaryKey val id: String,
    val lotId: String,
    val floorId: String,
    val code: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val accessNodeId: String,
    val charging: Boolean,
    val nearElevator: Boolean,
    val positionDesc: String,
    val status: String,
    val updatedAt: Long
)

/** 路网节点：code 在楼层内唯一 */
@Entity(tableName = "cached_node", primaryKeys = ["floorId", "id"], indices = [Index("floorId")])
data class CachedNodeEntity(
    val floorId: String,
    val id: String,
    val x: Float,
    val y: Float,
    val type: String
)

/** 有向路网边 */
@Entity(tableName = "cached_edge", primaryKeys = ["floorId", "fromId", "toId"], indices = [Index("floorId")])
data class CachedEdgeEntity(
    val floorId: String,
    val fromId: String,
    val toId: String
)

/** 设施标注：电梯、楼梯、出入口、柱子 */
@Entity(tableName = "cached_landmark", indices = [Index("floorId")])
data class CachedLandmarkEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val floorId: String,
    val type: String,
    val x: Float,
    val y: Float,
    val width: Float?,
    val height: Float?,
    val label: String?
)

/** 信标台账缓存 */
@Entity(tableName = "cached_beacon", indices = [Index("floorId")])
data class CachedBeaconEntity(
    @PrimaryKey val id: String,
    val floorId: String,
    val uuid: String,
    val major: Int,
    val minor: Int,
    val x: Float,
    val y: Float
)

/** 预约记录（只保留后台数据源） */
@Entity(tableName = "reservation", indices = [Index("lotId"), Index("createdAt")])
data class ReservationEntity(
    @PrimaryKey val id: String,
    val lotId: String,
    val lotName: String,
    val floorId: String,
    val floorName: String,
    val spotId: String,
    val spotCode: String,
    val createdAt: Long,
    val expiresAt: Long,
    val status: String
)

/** 收藏车场 */
@Entity(tableName = "favorite_lot")
data class FavoriteLotEntity(
    @PrimaryKey val lotId: String,
    val createdAt: Long
)
