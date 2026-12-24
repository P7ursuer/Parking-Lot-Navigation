package com.example.parkinglotnavigation.data.local

import android.content.Context
import androidx.room.withTransaction
import com.example.parkinglotnavigation.data.Beacon
import com.example.parkinglotnavigation.data.IndoorFloor
import com.example.parkinglotnavigation.data.Landmark
import com.example.parkinglotnavigation.data.LandmarkType
import com.example.parkinglotnavigation.data.Lane
import com.example.parkinglotnavigation.data.MapEdge
import com.example.parkinglotnavigation.data.MapNode
import com.example.parkinglotnavigation.data.MapPoint
import com.example.parkinglotnavigation.data.ParkingLot
import com.example.parkinglotnavigation.data.Pillar
import com.example.parkinglotnavigation.data.Reservation
import com.example.parkinglotnavigation.data.ReservationStatus
import com.example.parkinglotnavigation.data.Spot
import com.example.parkinglotnavigation.data.SpotStatus

/**
 * 本地数据库统一入口：配置包几何整体重建、车位状态增量更新、预约与收藏。
 */
class ParkingLocalStore(context: Context) {

    private val database = ParkingDatabase.get(context)
    private val cacheDao = database.parkingCacheDao()
    private val reservationDao = database.reservationDao()
    private val favoriteDao = database.favoriteDao()

    // ---------------------------------------------------------------- 配置包

    suspend fun saveConfig(lots: List<ParkingLot>) {
        val now = System.currentTimeMillis()
        val lotEntities = mutableListOf<CachedLotEntity>()
        val floorEntities = mutableListOf<CachedFloorEntity>()
        val spotEntities = mutableListOf<CachedSpotEntity>()
        val nodeEntities = mutableListOf<CachedNodeEntity>()
        val edgeEntities = mutableListOf<CachedEdgeEntity>()
        val landmarkEntities = mutableListOf<CachedLandmarkEntity>()
        val beaconEntities = mutableListOf<CachedBeaconEntity>()

        lots.forEach { lot ->
            lotEntities += CachedLotEntity(
                id = lot.id,
                name = lot.name,
                address = lot.address,
                openHours = lot.openHours,
                priceDescription = lot.priceDescription,
                tags = lot.tags.joinToString("|"),
                latitude = lot.latitude,
                longitude = lot.longitude,
                entranceName = lot.entranceName,
                geoFenceMeters = lot.geoFenceMeters,
                entryFloorId = lot.entryFloorId,
                navEnabled = true,
                updatedAt = now
            )
            lot.floors.forEach { floor ->
                floorEntities += CachedFloorEntity(
                    lotId = lot.id,
                    id = floor.id,
                    name = floor.name,
                    sortOrder = floor.sortOrder,
                    width = floor.width,
                    height = floor.height,
                    entryNodeId = floor.entryNodeId,
                    exitNodeId = floor.exitNodeId,
                    elevatorX = floor.elevatorX,
                    planImageUrl = floor.planImageUrl,
                    planWidthPx = floor.planWidthPx,
                    planHeightPx = floor.planHeightPx,
                    metersPerPx = floor.metersPerPx
                )
                floor.spots.forEach { spot ->
                    spotEntities += CachedSpotEntity(
                        id = spot.id,
                        lotId = lot.id,
                        floorId = floor.id,
                        code = spot.code,
                        x = spot.x,
                        y = spot.y,
                        width = spot.width,
                        height = spot.height,
                        accessNodeId = spot.accessNodeId,
                        charging = spot.charging,
                        nearElevator = spot.nearElevator,
                        positionDesc = spot.positionDesc,
                        status = SpotStatus.FREE.name,
                        updatedAt = now
                    )
                }
                floor.nodes.forEach { node ->
                    nodeEntities += CachedNodeEntity(floor.id, node.id, node.x, node.y, "")
                }
                floor.edges.forEach { edge ->
                    edgeEntities += CachedEdgeEntity(floor.id, edge.from, edge.to)
                }
                floor.landmarks.forEach { landmark ->
                    landmarkEntities += CachedLandmarkEntity(
                        floorId = floor.id,
                        type = landmark.type.name,
                        x = landmark.x,
                        y = landmark.y,
                        width = null,
                        height = null,
                        label = landmark.label
                    )
                }
                floor.pillars.forEach { pillar ->
                    landmarkEntities += CachedLandmarkEntity(
                        floorId = floor.id,
                        type = "PILLAR",
                        x = pillar.x,
                        y = pillar.y,
                        width = pillar.width,
                        height = pillar.height,
                        label = null
                    )
                }
                floor.beacons.forEach { beacon ->
                    beaconEntities += CachedBeaconEntity(
                        id = "${beacon.uuid}_${beacon.major}_${beacon.minor}",
                        floorId = floor.id,
                        uuid = beacon.uuid,
                        major = beacon.major,
                        minor = beacon.minor,
                        x = beacon.x,
                        y = beacon.y
                    )
                }
            }
        }

        database.withTransaction {
            cacheDao.clearLots()
            cacheDao.clearFloors()
            cacheDao.clearSpots()
            cacheDao.clearNodes()
            cacheDao.clearEdges()
            cacheDao.clearLandmarks()
            cacheDao.clearBeacons()
            if (lotEntities.isNotEmpty()) {
                cacheDao.insertLots(lotEntities)
                cacheDao.insertFloors(floorEntities)
                cacheDao.insertSpots(spotEntities)
                cacheDao.insertNodes(nodeEntities)
                cacheDao.insertEdges(edgeEntities)
                cacheDao.insertLandmarks(landmarkEntities)
                cacheDao.insertBeacons(beaconEntities)
            }
        }
    }

    suspend fun cachedLots(): List<ParkingLot> {
        val lots = cacheDao.lots()
        if (lots.isEmpty()) return emptyList()
        val floorsByLot = cacheDao.floors().groupBy { it.lotId }
        val spotsByFloor = cacheDao.spots().groupBy { it.floorId }
        val nodesByFloor = cacheDao.nodes().groupBy { it.floorId }
        val edgesByFloor = cacheDao.edges().groupBy { it.floorId }
        val landmarksByFloor = cacheDao.landmarks().groupBy { it.floorId }
        val beaconsByFloor = cacheDao.beacons().groupBy { it.floorId }

        return lots.map { lot ->
            val floors = (floorsByLot[lot.id] ?: emptyList()).map { floor ->
                val nodes = (nodesByFloor[floor.id] ?: emptyList()).map { MapNode(it.id, it.x, it.y) }
                val nodeById = nodes.associateBy { it.id }
                val edges = (edgesByFloor[floor.id] ?: emptyList()).map { MapEdge(it.fromId, it.toId) }
                val landmarks = (landmarksByFloor[floor.id] ?: emptyList())
                IndoorFloor(
                    id = floor.id,
                    name = floor.name,
                    width = floor.width,
                    height = floor.height,
                    spots = (spotsByFloor[floor.id] ?: emptyList()).map { spot ->
                        Spot(
                            id = spot.id,
                            code = spot.code,
                            floorId = floor.id,
                            x = spot.x,
                            y = spot.y,
                            width = spot.width,
                            height = spot.height,
                            accessNodeId = spot.accessNodeId,
                            charging = spot.charging,
                            nearElevator = spot.nearElevator,
                            positionDesc = spot.positionDesc
                        )
                    },
                    lanes = edges.mapNotNull { edge ->
                        val from = nodeById[edge.from] ?: return@mapNotNull null
                        val to = nodeById[edge.to] ?: return@mapNotNull null
                        Lane(MapPoint(from.x, from.y), MapPoint(to.x, to.y), true)
                    },
                    pillars = landmarks.filter { it.type == "PILLAR" }.map {
                        Pillar(it.x, it.y, it.width ?: 1.6f, it.height ?: 1.6f)
                    },
                    landmarks = landmarks.mapNotNull { item ->
                        val type = runCatching { LandmarkType.valueOf(item.type) }.getOrNull()
                            ?: return@mapNotNull null
                        Landmark(type, item.x, item.y, item.label.orEmpty())
                    },
                    nodes = nodes,
                    edges = edges,
                    beacons = (beaconsByFloor[floor.id] ?: emptyList()).map {
                        Beacon(
                            id = it.id,
                            floorId = floor.id,
                            uuid = it.uuid,
                            major = it.major,
                            minor = it.minor,
                            x = it.x,
                            y = it.y
                        )
                    },
                    entryNodeId = floor.entryNodeId,
                    exitNodeId = floor.exitNodeId,
                    elevatorX = floor.elevatorX,
                    sortOrder = floor.sortOrder,
                    planImageUrl = floor.planImageUrl,
                    planWidthPx = floor.planWidthPx,
                    planHeightPx = floor.planHeightPx,
                    metersPerPx = floor.metersPerPx
                )
            }
            ParkingLot(
                id = lot.id,
                name = lot.name,
                address = lot.address,
                distanceMeters = 0,
                openHours = lot.openHours,
                priceDescription = lot.priceDescription,
                tags = lot.tags.split("|").filter { it.isNotBlank() },
                latitude = lot.latitude,
                longitude = lot.longitude,
                entranceName = lot.entranceName,
                geoFenceMeters = lot.geoFenceMeters,
                floors = floors,
                entryFloorId = lot.entryFloorId.ifBlank { floors.firstOrNull()?.id.orEmpty() }
            )
        }
    }

    suspend fun cachedStatuses(): Map<String, SpotStatus> =
        cacheDao.spots().associate { spot ->
            spot.id to runCatching { SpotStatus.valueOf(spot.status) }.getOrDefault(SpotStatus.FREE)
        }

    suspend fun saveStatuses(statuses: Map<String, SpotStatus>) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            statuses.forEach { (spotId, status) ->
                cacheDao.updateSpotStatus(spotId, status.name, now)
            }
        }
    }

    // ---------------------------------------------------------------- 预约

    suspend fun reservations(): List<Reservation> {
        reservationDao.expire(System.currentTimeMillis())
        return reservationDao.all().map { it.toModel() }
    }

    suspend fun replaceReservations(reservations: List<Reservation>) {
        database.withTransaction {
            reservationDao.clear()
            reservationDao.upsertAll(reservations.map { it.toEntity() })
        }
    }

    suspend fun upsertReservation(reservation: Reservation) {
        reservationDao.upsert(reservation.toEntity())
    }

    suspend fun updateReservationStatus(id: String, status: ReservationStatus) {
        reservationDao.updateStatus(id, status.name)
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

private fun Reservation.toEntity() = ReservationEntity(
    id = id,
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
