package com.example.parkinglotnavigation.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * 本地数据库：车场/楼层/车位快照缓存 + 预约记录 + 收藏。
 *
 * 之前这些数据以 JSON 字符串塞在 SharedPreferences 里，无法按字段查询、无法做
 * 唯一约束，也不便于做离线统计；改为 Room 后每类数据都有独立的表和索引。
 */
@Database(
    entities = [
        CachedLotEntity::class,
        CachedFloorEntity::class,
        CachedSpotEntity::class,
        ReservationEntity::class,
        FavoriteLotEntity::class
    ],
    version = 1,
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
                ).build().also { instance = it }
            }
    }
}
