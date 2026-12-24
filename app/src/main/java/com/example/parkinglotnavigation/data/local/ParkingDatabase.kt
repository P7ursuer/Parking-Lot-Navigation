package com.example.parkinglotnavigation.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * 本地数据库：配置包几何（车场/楼层/车位/路网/设施/信标）+ 预约 + 收藏。
 *
 * 缓存可以随时按后台配置包整体重建，升级时使用破坏性迁移，不做历史数据兼容。
 */
@Database(
    entities = [
        CachedLotEntity::class,
        CachedFloorEntity::class,
        CachedSpotEntity::class,
        CachedNodeEntity::class,
        CachedEdgeEntity::class,
        CachedLandmarkEntity::class,
        CachedBeaconEntity::class,
        ReservationEntity::class,
        FavoriteLotEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class ParkingDatabase : RoomDatabase() {

    abstract fun parkingCacheDao(): ParkingCacheDao

    abstract fun reservationDao(): ReservationDao

    abstract fun favoriteDao(): FavoriteDao

    companion object {
        private const val DB_NAME = "parking_lot.db"

        @Volatile
        private var instance: ParkingDatabase? = null

        fun get(context: Context): ParkingDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ParkingDatabase::class.java,
                    DB_NAME
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
