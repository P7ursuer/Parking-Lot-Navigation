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

    @Query("SELECT * FROM cached_node")
    suspend fun nodes(): List<CachedNodeEntity>

    @Query("SELECT * FROM cached_edge")
    suspend fun edges(): List<CachedEdgeEntity>

    @Query("SELECT * FROM cached_landmark")
    suspend fun landmarks(): List<CachedLandmarkEntity>

    @Query("SELECT * FROM cached_beacon")
    suspend fun beacons(): List<CachedBeaconEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLots(items: List<CachedLotEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFloors(items: List<CachedFloorEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSpots(items: List<CachedSpotEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNodes(items: List<CachedNodeEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEdges(items: List<CachedEdgeEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLandmarks(items: List<CachedLandmarkEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBeacons(items: List<CachedBeaconEntity>)

    @Query("UPDATE cached_spot SET status = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateSpotStatus(id: String, status: String, updatedAt: Long)

    @Query("DELETE FROM cached_lot")
    suspend fun clearLots()

    @Query("DELETE FROM cached_floor")
    suspend fun clearFloors()

    @Query("DELETE FROM cached_spot")
    suspend fun clearSpots()

    @Query("DELETE FROM cached_node")
    suspend fun clearNodes()

    @Query("DELETE FROM cached_edge")
    suspend fun clearEdges()

    @Query("DELETE FROM cached_landmark")
    suspend fun clearLandmarks()

    @Query("DELETE FROM cached_beacon")
    suspend fun clearBeacons()
}

@Dao
interface ReservationDao {

    @Query("SELECT * FROM reservation ORDER BY createdAt DESC")
    suspend fun all(): List<ReservationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ReservationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ReservationEntity>)

    @Query("UPDATE reservation SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)

    @Query("UPDATE reservation SET status = 'EXPIRED' WHERE status = 'ACTIVE' AND expiresAt <= :now")
    suspend fun expire(now: Long)

    @Query("DELETE FROM reservation")
    suspend fun clear()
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
