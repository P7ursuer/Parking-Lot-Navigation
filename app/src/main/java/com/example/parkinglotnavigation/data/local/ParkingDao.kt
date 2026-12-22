package com.example.parkinglotnavigation.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ParkingCacheDao {

    @Query("SELECT * FROM cached_lot ORDER BY id")
    suspend fun lots(): List<CachedLotEntity>

    @Query("SELECT * FROM cached_floor ORDER BY lotId, sortOrder")
    suspend fun floors(): List<CachedFloorEntity>

    @Query("SELECT * FROM cached_spot ORDER BY lotId, floorId, code")
    suspend fun spots(): List<CachedSpotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLots(items: List<CachedLotEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFloors(items: List<CachedFloorEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSpots(items: List<CachedSpotEntity>)

    @Query("DELETE FROM cached_lot")
    suspend fun clearLots()

    @Query("DELETE FROM cached_floor")
    suspend fun clearFloors()

    @Query("DELETE FROM cached_spot")
    suspend fun clearSpots()
}

@Dao
interface ReservationDao {

    @Query("SELECT * FROM reservation WHERE source = :source ORDER BY createdAt DESC")
    suspend fun bySource(source: String): List<ReservationEntity>

    @Query("SELECT COUNT(*) FROM reservation WHERE source = :source")
    suspend fun count(source: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ReservationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ReservationEntity>)

    @Query("UPDATE reservation SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)

    @Query("UPDATE reservation SET status = 'EXPIRED' WHERE source = :source AND status = 'ACTIVE' AND expiresAt <= :now")
    suspend fun expire(source: String, now: Long)

    @Query("DELETE FROM reservation WHERE source = :source")
    suspend fun clearSource(source: String)
}

@Dao
interface FavoriteDao {

    @Query("SELECT lotId FROM favorite_lot")
    suspend fun ids(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(item: FavoriteLotEntity)

    @Query("DELETE FROM favorite_lot WHERE lotId = :lotId")
    suspend fun remove(lotId: String)
}
