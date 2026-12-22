package com.example.parkinglotnavigation.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 车场元数据缓存：后台管理系统下发的名称、地址、坐标等，
 * 室内几何（车道/路网/车位坐标）仍由客户端 [com.example.parkinglotnavigation.data.MockParkingData] 提供。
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
    val distanceMeters: Int,
    val entryFloorId: String,
    val updatedAt: Long
)

/** 楼层（后台 parking_area）缓存 */
@Entity(tableName = "cached_floor", primaryKeys = ["lotId", "id"], indices = [Index("lotId")])
data class CachedFloorEntity(
    val lotId: String,
    val id: String,
    val name: String,
    val totalSpots: Int,
    val freeSpots: Int,
    val sortOrder: Int
)

/** 车位实时状态缓存，主键与室内地图车位一致（lot_floor_code） */
@Entity(tableName = "cached_spot", indices = [Index("lotId"), Index("floorId")])
data class CachedSpotEntity(
    @PrimaryKey val id: String,
    val lotId: String,
    val floorId: String,
    val code: String,
    val status: String,
    val updatedAt: Long
)

/** 预约记录，source 区分「本地演示」与「后台接口」两套数据，互不污染 */
@Entity(tableName = "reservation", indices = [Index("source"), Index("lotId"), Index("createdAt")])
data class ReservationEntity(
    @PrimaryKey val id: String,
    val source: String,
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

/** 收藏车场（跨数据源共享） */
@Entity(tableName = "favorite_lot")
data class FavoriteLotEntity(
    @PrimaryKey val lotId: String,
    val createdAt: Long
)
