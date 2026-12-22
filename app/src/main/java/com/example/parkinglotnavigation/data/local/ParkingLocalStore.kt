package com.example.parkinglotnavigation.data.local

import android.content.Context
import androidx.room.withTransaction
import com.example.parkinglotnavigation.data.DataSourceType
import com.example.parkinglotnavigation.data.Reservation
import com.example.parkinglotnavigation.data.ReservationStatus

/**
 * 本地数据库的统一入口：缓存快照、读写预约、维护收藏。
 */
class ParkingLocalStore(context: Context) {

    private val database = ParkingDatabase.get(context)
    private val cacheDao = database.parkingCacheDao()
    private val reservationDao = database.reservationDao()
    private val favoriteDao = database.favoriteDao()

    // ---------------------------------------------------------------- 快照缓存

    suspend fun cachedLots(): List<CachedLotEntity> = cacheDao.lots()

    suspend fun cachedFloors(): List<CachedFloorEntity> = cacheDao.floors()

    suspend fun cachedSpots(): List<CachedSpotEntity> = cacheDao.spots()

    suspend fun saveSnapshot(
        lots: List<CachedLotEntity>,
        floors: List<CachedFloorEntity>,
        spots: List<CachedSpotEntity>
    ) {
        database.withTransaction {
            cacheDao.clearLots()
            cacheDao.clearFloors()
            cacheDao.clearSpots()
            cacheDao.insertLots(lots)
            cacheDao.insertFloors(floors)
            cacheDao.insertSpots(spots)
        }
    }

    // ---------------------------------------------------------------- 预约

    suspend fun reservations(source: DataSourceType): List<Reservation> {
        reservationDao.expire(source.name, System.currentTimeMillis())
        return reservationDao.bySource(source.name).map { it.toModel() }
    }

    suspend fun reservationCount(source: DataSourceType): Int =
        reservationDao.count(source.name)

    suspend fun replaceReservations(source: DataSourceType, reservations: List<Reservation>) {
        database.withTransaction {
            reservationDao.clearSource(source.name)
            reservationDao.upsertAll(reservations.map { it.toEntity(source) })
        }
    }

    suspend fun upsertReservation(source: DataSourceType, reservation: Reservation) {
        reservationDao.upsert(reservation.toEntity(source))
    }

    suspend fun updateReservationStatus(id: String, status: ReservationStatus) {
        reservationDao.updateStatus(id, status.name)
    }

    suspend fun expireReservations(source: DataSourceType) {
        reservationDao.expire(source.name, System.currentTimeMillis())
    }

    // ---------------------------------------------------------------- 收藏

    suspend fun favorites(): Set<String> = favoriteDao.ids().toSet()

    suspend fun setFavorite(lotId: String, favorite: Boolean) {
        if (favorite) {
            favoriteDao.add(FavoriteLotEntity(lotId, System.currentTimeMillis()))
        } else {
            favoriteDao.remove(lotId)
        }
    }
}

private fun Reservation.toEntity(source: DataSourceType) = ReservationEntity(
    id = id,
    source = source.name,
    lotId = lotId,
    lotName = lotName,
    floorId = floorId,
    floorName = floorName,
    spotId = spotId,
    spotCode = spotCode,
    createdAt = createdAt,
    expiresAt = expiresAt,
    status = status.name
)

private fun ReservationEntity.toModel() = Reservation(
    id = id,
    lotId = lotId,
    lotName = lotName,
    floorId = floorId,
    floorName = floorName,
    spotId = spotId,
    spotCode = spotCode,
    createdAt = createdAt,
    expiresAt = expiresAt,
    status = runCatching { ReservationStatus.valueOf(status) }.getOrDefault(ReservationStatus.ACTIVE)
)
