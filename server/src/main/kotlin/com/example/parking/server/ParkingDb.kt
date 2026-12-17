package com.example.parking.server

import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import java.sql.SQLException
import java.util.UUID
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.random.Random

/**
 * 停车场数据存储层：SQLite（文件型数据库，免部署）。
 *
 * 表结构：
 *  - users        用户账号
 *  - sessions     登录令牌（Bearer Token）
 *  - lots/floors/spots  停车场元数据与车位实时状态
 *  - reservations 预约记录（每用户、每车位各只允许 1 条 ACTIVE，通过部分唯一索引保证）
 */
class ParkingDb(dbFile: File) {

    private val lock = ReentrantLock()
    private val conn: Connection = open(dbFile)

    init {
        transaction { c ->
            createSchema(c)
            seedIfEmpty(c)
            expireReservationsInternal(c)
        }
        println("[db] SQLite ready: ${dbFile.absolutePath}")
    }

    // ---------------------------------------------------------------- 连接与事务

    private fun open(file: File): Connection {
        file.parentFile?.mkdirs()
        Class.forName("org.sqlite.JDBC")
        val connection = DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}")
        connection.createStatement().use { st ->
            st.execute("PRAGMA journal_mode=WAL")
            st.execute("PRAGMA busy_timeout=5000")
        }
        return connection
    }

    private fun <T> read(block: (Connection) -> T): T = lock.withLock { block(conn) }

    private fun <T> transaction(block: (Connection) -> T): T = lock.withLock {
        conn.autoCommit = false
        try {
            val result = block(conn)
            conn.commit()
            result
        } catch (t: Throwable) {
            runCatching { conn.rollback() }
            throw t
        } finally {
            conn.autoCommit = true
        }
    }

    private fun createSchema(c: Connection) {
        val statements = listOf(
            """
            CREATE TABLE IF NOT EXISTS users(
                phone TEXT PRIMARY KEY,
                nickname TEXT NOT NULL,
                method TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS sessions(
                token TEXT PRIMARY KEY,
                phone TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                expires_at INTEGER NOT NULL
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS lots(
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                address TEXT NOT NULL,
                distance_meters INTEGER NOT NULL,
                open_hours TEXT NOT NULL,
                price_description TEXT NOT NULL,
                tags TEXT NOT NULL,
                latitude REAL NOT NULL,
                longitude REAL NOT NULL,
                entrance_name TEXT NOT NULL,
                geo_fence_meters INTEGER NOT NULL,
                entry_floor_id TEXT NOT NULL,
                sort_order INTEGER NOT NULL
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS floors(
                lot_id TEXT NOT NULL,
                id TEXT NOT NULL,
                name TEXT NOT NULL,
                sort_order INTEGER NOT NULL,
                PRIMARY KEY (lot_id, id)
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS spots(
                id TEXT PRIMARY KEY,
                lot_id TEXT NOT NULL,
                floor_id TEXT NOT NULL,
                code TEXT NOT NULL,
                status TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """,
            "CREATE INDEX IF NOT EXISTS idx_spots_floor ON spots(lot_id, floor_id)",
            """
            CREATE TABLE IF NOT EXISTS reservations(
                id TEXT PRIMARY KEY,
                phone TEXT NOT NULL,
                lot_id TEXT NOT NULL,
                lot_name TEXT NOT NULL,
                floor_id TEXT NOT NULL,
                floor_name TEXT NOT NULL,
                spot_id TEXT NOT NULL,
                spot_code TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                expires_at INTEGER NOT NULL,
                status TEXT NOT NULL
            )
            """,
            "CREATE UNIQUE INDEX IF NOT EXISTS ux_active_user ON reservations(phone) WHERE status = 'ACTIVE'",
            "CREATE UNIQUE INDEX IF NOT EXISTS ux_active_spot ON reservations(spot_id) WHERE status = 'ACTIVE'",
            "CREATE INDEX IF NOT EXISTS idx_res_phone ON reservations(phone, created_at DESC)"
        )
        c.createStatement().use { st -> statements.forEach { st.execute(it) } }
    }

    private fun seedIfEmpty(c: Connection) {
        val count = c.createStatement().use { st ->
            st.executeQuery("SELECT COUNT(*) FROM lots").use { rs -> if (rs.next()) rs.getInt(1) else 0 }
        }
        if (count > 0) return

        val now = System.currentTimeMillis()
        c.prepareStatement(
            """
            INSERT INTO lots(id,name,address,distance_meters,open_hours,price_description,tags,latitude,longitude,
                entrance_name,geo_fence_meters,entry_floor_id,sort_order) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)
            """
        ).use { ps ->
            SeedData.lots.forEachIndexed { index, lot ->
                ps.setString(1, lot.id)
                ps.setString(2, lot.name)
                ps.setString(3, lot.address)
                ps.setInt(4, lot.distanceMeters)
                ps.setString(5, lot.openHours)
                ps.setString(6, lot.priceDescription)
                ps.setString(7, lot.tags.joinToString("|"))
                ps.setDouble(8, lot.latitude)
                ps.setDouble(9, lot.longitude)
                ps.setString(10, lot.entranceName)
                ps.setInt(11, lot.geoFenceMeters)
                ps.setString(12, lot.entryFloorId)
                ps.setInt(13, index)
                ps.addBatch()
            }
            ps.executeBatch()
        }

        c.prepareStatement("INSERT INTO floors(lot_id,id,name,sort_order) VALUES(?,?,?,?)").use { ps ->
            SeedData.lots.forEach { lot ->
                lot.floors.forEachIndexed { index, floor ->
                    ps.setString(1, lot.id)
                    ps.setString(2, floor.id)
                    ps.setString(3, floor.name)
                    ps.setInt(4, index)
                    ps.addBatch()
                }
            }
            ps.executeBatch()
        }

        c.prepareStatement("INSERT INTO spots(id,lot_id,floor_id,code,status,updated_at) VALUES(?,?,?,?,?,?)").use { ps ->
            SeedData.lots.forEach { lot ->
                lot.floors.forEach { floor ->
                    SeedData.floorSpots(lot.id, floor).forEach { spot ->
                        ps.setString(1, spot.id)
                        ps.setString(2, lot.id)
                        ps.setString(3, floor.id)
                        ps.setString(4, spot.code)
                        ps.setString(5, spot.status)
                        ps.setLong(6, now)
                        ps.addBatch()
                    }
                }
            }
            ps.executeBatch()
        }
        println("[db] seeded ${SeedData.lots.size} lots")
    }

    // ---------------------------------------------------------------- 账号与令牌

    /** 演示环境不接入短信网关：验证码固定为 123456 */
    fun issueSmsCode(phone: String): SmsCodeResponse {
        requirePhone(phone)
        return SmsCodeResponse(code = DEMO_SMS_CODE, expiresInSeconds = 300)
    }

    fun login(phone: String, code: String, method: String): LoginResponse {
        requirePhone(phone)
        if (code != DEMO_SMS_CODE) {
            throw ApiException(401, "验证码不正确（演示验证码为 $DEMO_SMS_CODE）", "INVALID_CODE")
        }
        val loginMethod = if (method.equals("WECHAT", ignoreCase = true)) "WECHAT" else "PHONE"
        val now = System.currentTimeMillis()
        val token = UUID.randomUUID().toString().replace("-", "")

        transaction { c ->
            val existing = c.prepareStatement("SELECT nickname, method FROM users WHERE phone = ?").use { ps ->
                ps.setString(1, phone)
                ps.executeQuery().use { rs ->
                    if (rs.next()) rs.getString(1) to rs.getString(2) else null
                }
            }
            if (existing == null) {
                val nickname = if (loginMethod == "WECHAT") "微信用户" else "车主${phone.takeLast(4)}"
                c.prepareStatement("INSERT INTO users(phone,nickname,method,created_at) VALUES(?,?,?,?)").use { ps ->
                    ps.setString(1, phone)
                    ps.setString(2, nickname)
                    ps.setString(3, loginMethod)
                    ps.setLong(4, now)
                    ps.executeUpdate()
                }
            }
            c.prepareStatement("INSERT INTO sessions(token,phone,created_at,expires_at) VALUES(?,?,?,?)").use { ps ->
                ps.setString(1, token)
                ps.setString(2, phone)
                ps.setLong(3, now)
                ps.setLong(4, now + SESSION_TTL_MILLIS)
                ps.executeUpdate()
            }
            c.prepareStatement("DELETE FROM sessions WHERE expires_at < ?").use { ps ->
                ps.setLong(1, now)
                ps.executeUpdate()
            }
        }

        val user = userOfPhone(phone) ?: throw ApiException(500, "用户信息读取失败", "USER_ERROR")
        return LoginResponse(token = token, user = user.copy(loginAt = now))
    }

    /** 校验 Bearer Token，返回当前用户；token 无效返回 null */
    fun userByToken(token: String?): UserDto? {
        if (token.isNullOrBlank()) return null
        val now = System.currentTimeMillis()
        return read { c ->
            val session = c.prepareStatement(
                "SELECT phone, created_at FROM sessions WHERE token = ? AND expires_at > ?"
            ).use { ps ->
                ps.setString(1, token)
                ps.setLong(2, now)
                ps.executeQuery().use { rs ->
                    if (rs.next()) rs.getString(1) to rs.getLong(2) else null
                }
            } ?: return@read null
            userOfPhone(session.first)?.copy(loginAt = session.second)
        }
    }

    fun logout(token: String?) {
        if (token.isNullOrBlank()) return
        read { c ->
            c.prepareStatement("DELETE FROM sessions WHERE token = ?").use { ps ->
                ps.setString(1, token)
                ps.executeUpdate()
            }
        }
    }

    private fun userOfPhone(phone: String): UserDto? = read { c ->
        c.prepareStatement("SELECT phone, nickname, method, created_at FROM users WHERE phone = ?").use { ps ->
            ps.setString(1, phone)
            ps.executeQuery().use { rs ->
                if (!rs.next()) null else UserDto(
                    phone = rs.getString("phone"),
                    nickname = rs.getString("nickname"),
                    method = rs.getString("method"),
                    loginAt = rs.getLong("created_at")
                )
            }
        }
    }

    private fun requirePhone(phone: String) {
        if (!phone.matches(Regex("^1\\d{10}$"))) {
            throw ApiException(400, "请输入正确的 11 位手机号", "INVALID_PHONE")
        }
    }

    // ---------------------------------------------------------------- 快照查询

    /** 一次性返回全部停车场、车位状态与“我的预约”，供 App 轮询（默认 5 秒） */
    fun snapshot(viewerPhone: String?): SnapshotResponse {
        expireReservations()
        return read { c ->
            val now = System.currentTimeMillis()
            val activeBySpot = activeSpotOwners(c, now)

            data class LotRow(
                val id: String, val name: String, val address: String, val distance: Int,
                val openHours: String, val price: String, val tags: List<String>,
                val lat: Double, val lng: Double, val entrance: String, val fence: Int, val entryFloor: String
            )

            val lotRows = c.prepareStatement(
                """
                SELECT id,name,address,distance_meters,open_hours,price_description,tags,latitude,longitude,
                       entrance_name,geo_fence_meters,entry_floor_id
                FROM lots ORDER BY sort_order
                """
            ).use { ps ->
                ps.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) {
                            add(
                                LotRow(
                                    id = rs.getString("id"),
                                    name = rs.getString("name"),
                                    address = rs.getString("address"),
                                    distance = rs.getInt("distance_meters"),
                                    openHours = rs.getString("open_hours"),
                                    price = rs.getString("price_description"),
                                    tags = rs.getString("tags").split("|").filter { it.isNotBlank() },
                                    lat = rs.getDouble("latitude"),
                                    lng = rs.getDouble("longitude"),
                                    entrance = rs.getString("entrance_name"),
                                    fence = rs.getInt("geo_fence_meters"),
                                    entryFloor = rs.getString("entry_floor_id")
                                )
                            )
                        }
                    }
                }
            }

            val floorRows = c.prepareStatement(
                "SELECT lot_id, id, name FROM floors ORDER BY lot_id, sort_order"
            ).use { ps ->
                ps.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) add(Triple(rs.getString(1), rs.getString(2), rs.getString(3)))
                    }
                }
            }

            val spotRows = c.prepareStatement(
                "SELECT id, lot_id, floor_id, code, status FROM spots ORDER BY lot_id, floor_id, code"
            ).use { ps ->
                ps.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) {
                            add(SpotRow(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5)))
                        }
                    }
                }
            }

            val spotsByFloor = spotRows.groupBy { it.lotId to it.floorId }

            val lots = lotRows.map { lot ->
                val floors = floorRows.filter { it.first == lot.id }.map { (lotId, floorId, floorName) ->
                    val spots = (spotsByFloor[lotId to floorId] ?: emptyList()).map { row ->
                        val owner = activeBySpot[row.id]
                        val status = when {
                            owner != null && owner == viewerPhone -> "RESERVED_MINE"
                            owner != null -> "RESERVED_OTHER"
                            else -> row.status
                        }
                        SpotDto(id = row.id, code = row.code, status = status)
                    }
                    FloorDto(
                        id = floorId,
                        name = floorName,
                        totalSpots = spots.size,
                        freeSpots = spots.count { it.status == "FREE" },
                        spots = spots
                    )
                }
                LotDto(
                    id = lot.id,
                    name = lot.name,
                    address = lot.address,
                    distanceMeters = lot.distance,
                    openHours = lot.openHours,
                    priceDescription = lot.price,
                    tags = lot.tags,
                    latitude = lot.lat,
                    longitude = lot.lng,
                    entranceName = lot.entrance,
                    geoFenceMeters = lot.fence,
                    entryFloorId = lot.entryFloor,
                    totalSpots = floors.sumOf { it.totalSpots },
                    freeSpots = floors.sumOf { it.freeSpots },
                    floors = floors
                )
            }

            SnapshotResponse(
                serverTime = now,
                lots = lots,
                reservations = if (viewerPhone == null) emptyList() else reservationsOf(c, viewerPhone)
            )
        }
    }

    fun reservationsOf(phone: String): List<ReservationDto> = read { c -> reservationsOf(c, phone) }

    private data class SpotRow(
        val id: String,
        val lotId: String,
        val floorId: String,
        val code: String,
        val status: String
    )

    private fun reservationsOf(c: Connection, phone: String): List<ReservationDto> {
        return c.prepareStatement(
            "SELECT * FROM reservations WHERE phone = ? ORDER BY created_at DESC LIMIT 100"
        ).use { ps ->
            ps.setString(1, phone)
            ps.executeQuery().use { rs ->
                buildList { while (rs.next()) add(rs.toReservation().toDto()) }
            }
        }
    }

    private fun activeSpotOwners(c: Connection, now: Long): Map<String, String> {
        return c.prepareStatement(
            "SELECT spot_id, phone FROM reservations WHERE status = 'ACTIVE' AND expires_at > ?"
        ).use { ps ->
            ps.setLong(1, now)
            ps.executeQuery().use { rs ->
                buildMap { while (rs.next()) put(rs.getString(1), rs.getString(2)) }
            }
        }
    }

    // ---------------------------------------------------------------- 预约生命周期

    fun reserve(phone: String, lotId: String, floorId: String, spotId: String): ReservationDto = transaction { c ->
        expireReservationsInternal(c)
        val now = System.currentTimeMillis()

        val spot = c.prepareStatement(
            "SELECT id, code, status FROM spots WHERE id = ? AND lot_id = ? AND floor_id = ?"
        ).use { ps ->
            ps.setString(1, spotId)
            ps.setString(2, lotId)
            ps.setString(3, floorId)
            ps.executeQuery().use { rs ->
                if (rs.next()) Triple(rs.getString(1), rs.getString(2), rs.getString(3)) else null
            }
        } ?: throw ApiException(404, "车位不存在", "SPOT_NOT_FOUND")

        val existing = findActive(c, phone)
        if (existing != null) {
            if (existing.spotId == spotId) return@transaction existing.toDto()
            throw ApiException(
                409,
                "您已预约了 ${existing.floorName} ${existing.spotCode}，请先取消原预约",
                "HAS_ACTIVE_RESERVATION"
            )
        }

        val owner = c.prepareStatement(
            "SELECT phone FROM reservations WHERE spot_id = ? AND status = 'ACTIVE' AND expires_at > ?"
        ).use { ps ->
            ps.setString(1, spotId)
            ps.setLong(2, now)
            ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
        }
        if (owner != null || spot.third != "FREE") {
            throw ApiException(409, "车位 ${spot.second} 刚刚被占用，请选择其他车位", "SPOT_TAKEN")
        }

        val names = c.prepareStatement(
            "SELECT (SELECT name FROM lots WHERE id = ?), (SELECT name FROM floors WHERE lot_id = ? AND id = ?)"
        ).use { ps ->
            ps.setString(1, lotId)
            ps.setString(2, lotId)
            ps.setString(3, floorId)
            ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1) to rs.getString(2) else null }
        } ?: throw ApiException(404, "楼层不存在", "FLOOR_NOT_FOUND")

        val reservation = ReservationDto(
            id = UUID.randomUUID().toString(),
            lotId = lotId,
            lotName = names.first,
            floorId = floorId,
            floorName = names.second,
            spotId = spotId,
            spotCode = spot.second,
            createdAt = now,
            expiresAt = now + RESERVATION_HOLD_MILLIS,
            status = "ACTIVE"
        )
        try {
            c.prepareStatement(
                """
                INSERT INTO reservations(id,phone,lot_id,lot_name,floor_id,floor_name,spot_id,spot_code,
                    created_at,expires_at,status) VALUES(?,?,?,?,?,?,?,?,?,?,?)
                """
            ).use { ps ->
                ps.setString(1, reservation.id)
                ps.setString(2, phone)
                ps.setString(3, reservation.lotId)
                ps.setString(4, reservation.lotName)
                ps.setString(5, reservation.floorId)
                ps.setString(6, reservation.floorName)
                ps.setString(7, reservation.spotId)
                ps.setString(8, reservation.spotCode)
                ps.setLong(9, reservation.createdAt)
                ps.setLong(10, reservation.expiresAt)
                ps.setString(11, reservation.status)
                ps.executeUpdate()
            }
        } catch (e: SQLException) {
            // 部分唯一索引兜底：并发下同一车位或同一用户只允许一条 ACTIVE
            throw ApiException(409, "车位刚刚被他人预约，请选择其他车位", "SPOT_TAKEN")
        }
        reservation
    }

    fun cancel(phone: String, reservationId: String): ReservationDto = transaction { c ->
        expireReservationsInternal(c)
        val target = findReservation(c, reservationId)
            ?: throw ApiException(404, "预约不存在", "RESERVATION_NOT_FOUND")
        if (target.phone != phone) throw ApiException(403, "无权操作该预约", "FORBIDDEN")
        if (target.status != "ACTIVE") {
            throw ApiException(409, "该预约已结束，无需取消", "RESERVATION_STATE")
        }
        c.prepareStatement("UPDATE reservations SET status = 'CANCELLED' WHERE id = ?").use { ps ->
            ps.setString(1, reservationId)
            ps.executeUpdate()
        }
        target.toDto().copy(status = "CANCELLED")
    }

    fun arrive(phone: String, reservationId: String): ReservationDto = transaction { c ->
        expireReservationsInternal(c)
        val target = findReservation(c, reservationId)
            ?: throw ApiException(404, "预约不存在", "RESERVATION_NOT_FOUND")
        if (target.phone != phone) throw ApiException(403, "无权操作该预约", "FORBIDDEN")
        if (target.status != "ACTIVE") {
            throw ApiException(409, "该预约已结束，无法确认入场", "RESERVATION_STATE")
        }
        c.prepareStatement("UPDATE reservations SET status = 'ARRIVED' WHERE id = ?").use { ps ->
            ps.setString(1, reservationId)
            ps.executeUpdate()
        }
        c.prepareStatement("UPDATE spots SET status = 'OCCUPIED', updated_at = ? WHERE id = ?").use { ps ->
            ps.setLong(1, System.currentTimeMillis())
            ps.setString(2, target.spotId)
            ps.executeUpdate()
        }
        target.toDto().copy(status = "ARRIVED")
    }

    private data class ReservationRow(
        val id: String,
        val phone: String,
        val lotId: String,
        val lotName: String,
        val floorId: String,
        val floorName: String,
        val spotId: String,
        val spotCode: String,
        val createdAt: Long,
        val expiresAt: Long,
        val status: String
    ) {
        fun toDto() = ReservationDto(
            id, lotId, lotName, floorId, floorName, spotId, spotCode, createdAt, expiresAt, status
        )
    }

    private fun ResultSet.toReservation() = ReservationRow(
        id = getString("id"),
        phone = getString("phone"),
        lotId = getString("lot_id"),
        lotName = getString("lot_name"),
        floorId = getString("floor_id"),
        floorName = getString("floor_name"),
        spotId = getString("spot_id"),
        spotCode = getString("spot_code"),
        createdAt = getLong("created_at"),
        expiresAt = getLong("expires_at"),
        status = getString("status")
    )

    private fun findReservation(c: Connection, id: String): ReservationRow? =
        c.prepareStatement("SELECT * FROM reservations WHERE id = ?").use { ps ->
            ps.setString(1, id)
            ps.executeQuery().use { rs -> if (rs.next()) rs.toReservation() else null }
        }

    private fun findActive(c: Connection, phone: String): ReservationRow? =
        c.prepareStatement(
            "SELECT * FROM reservations WHERE phone = ? AND status = 'ACTIVE' ORDER BY created_at DESC LIMIT 1"
        ).use { ps ->
            ps.setString(1, phone)
            ps.executeQuery().use { rs -> if (rs.next()) rs.toReservation() else null }
        }

    // ---------------------------------------------------------------- 后台任务

    /** 超时未入场自动释放 */
    fun expireReservations(): Int = transaction { c -> expireReservationsInternal(c) }

    private fun expireReservationsInternal(c: Connection): Int {
        val now = System.currentTimeMillis()
        return c.prepareStatement(
            "UPDATE reservations SET status = 'EXPIRED' WHERE status = 'ACTIVE' AND expires_at <= ?"
        ).use { ps ->
            ps.setLong(1, now)
            ps.executeUpdate()
        }
    }

    /**
     * 模拟停车场传感器上报：每轮随机改变少量车位的占用状态。
     * 真实环境应替换为地磁/摄像头/车位锁的 MQTT 或 HTTP 上报。
     */
    fun simulateSensorUpdates(): Int = transaction { c ->
        val now = System.currentTimeMillis()
        val reserved = activeSpotOwners(c, now).keys
        val rows = c.prepareStatement("SELECT id, lot_id, floor_id, status FROM spots").use { ps ->
            ps.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(SpotRow(rs.getString(1), rs.getString(2), rs.getString(3), "", rs.getString(4)))
                    }
                }
            }
        }
        val freePerFloor = rows.groupBy { it.lotId to it.floorId }
            .mapValues { (_, spots) -> spots.count { it.status == "FREE" } }
            .toMutableMap()
        val candidates = rows.filter { it.id !in reserved && (it.status == "FREE" || it.status == "OCCUPIED") }
            .shuffled(Random.Default)
        if (candidates.isEmpty()) return@transaction 0

        var changed = 0
        for (spot in candidates) {
            if (changed >= 3) break
            val key = spot.lotId to spot.floorId
            when {
                spot.status == "FREE" && (freePerFloor[key] ?: 0) > 5 -> {
                    updateSpotStatus(c, spot.id, "OCCUPIED", now)
                    freePerFloor[key] = (freePerFloor[key] ?: 1) - 1
                    changed++
                }

                spot.status == "OCCUPIED" -> {
                    updateSpotStatus(c, spot.id, "FREE", now)
                    freePerFloor[key] = (freePerFloor[key] ?: 0) + 1
                    changed++
                }
            }
        }
        changed
    }

    private fun updateSpotStatus(c: Connection, spotId: String, status: String, now: Long) {
        c.prepareStatement("UPDATE spots SET status = ?, updated_at = ? WHERE id = ?").use { ps ->
            ps.setString(1, status)
            ps.setLong(2, now)
            ps.setString(3, spotId)
            ps.executeUpdate()
        }
    }

    fun close() {
        runCatching { conn.close() }
    }
}
