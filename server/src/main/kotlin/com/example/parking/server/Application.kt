package com.example.parking.server

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.slf4j.event.Level
import java.io.File

/**
 * 泊车通后端服务入口。
 *
 * 启动：`./gradlew -p server run`（默认监听 0.0.0.0:8080，数据库 server/data/parking.db）
 * 可用环境变量：PARKING_SERVER_PORT、PARKING_DB_PATH
 */
fun main() {
    val port = System.getenv("PARKING_SERVER_PORT")?.toIntOrNull() ?: 8080
    val dbFile = File(System.getenv("PARKING_DB_PATH") ?: "data/parking.db")
    val db = ParkingDb(dbFile)
    Runtime.getRuntime().addShutdownHook(Thread { db.close() })

    println("[server] listening on http://0.0.0.0:$port")
    embeddedServer(Netty, port = port, host = "0.0.0.0") { module(db) }.start(wait = true)
}

fun Application.module(db: ParkingDb) {
    install(ContentNegotiation) {
        json(
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            }
        )
    }
    install(CallLogging) { level = Level.INFO }
    install(StatusPages) {
        exception<ApiException> { call, cause ->
            call.respond(
                HttpStatusCode.fromValue(cause.status),
                ErrorResponse(cause.message ?: "请求失败", cause.code)
            )
        }
        exception<BadRequestException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("请求参数格式不正确", "BAD_REQUEST"))
        }
        exception<Throwable> { call, cause ->
            call.application.environment.log.error("未处理的异常", cause)
            call.respond(HttpStatusCode.InternalServerError, ErrorResponse("服务器内部错误", "INTERNAL_ERROR"))
        }
    }

    // 后台任务：预约超时释放 + 车位状态刷新（模拟传感器上报）
    launch {
        while (isActive) {
            delay(5_000)
            runCatching { db.expireReservations() }
                .onFailure { log.warn("释放超时预约失败: ${it.message}") }
            runCatching { db.simulateSensorUpdates() }
                .onFailure { log.warn("刷新车位状态失败: ${it.message}") }
        }
    }

    routing {
        get("/health") {
            call.respond(HealthResponse(status = "ok", serverTime = System.currentTimeMillis()))
        }

        route("/api") {
            // -------------------------------------------------- 登录鉴权
            post("/auth/sms-code") {
                val request = call.receive<SmsCodeRequest>()
                call.respond(db.issueSmsCode(request.phone))
            }

            post("/auth/login") {
                val request = call.receive<LoginRequest>()
                call.respond(db.login(request.phone, request.code, request.method))
            }

            post("/auth/logout") {
                db.logout(call.bearerToken())
                call.respond(HttpStatusCode.NoContent)
            }

            // -------------------------------------------------- 数据快照（App 每 5 秒轮询）
            get("/snapshot") {
                val token = call.bearerToken()
                val viewer = if (token == null) {
                    null
                } else {
                    db.userByToken(token) ?: throw ApiException(401, "登录已过期，请重新登录", "UNAUTHORIZED")
                }
                call.respond(db.snapshot(viewer?.phone))
            }

            // -------------------------------------------------- 预约
            get("/reservations") {
                val user = call.requireUser(db)
                call.respond(db.reservationsOf(user.phone))
            }

            post("/reservations") {
                val user = call.requireUser(db)
                val request = call.receive<ReserveRequest>()
                call.respond(db.reserve(user.phone, request.lotId, request.floorId, request.spotId))
            }

            delete("/reservations/{id}") {
                val user = call.requireUser(db)
                val id = call.parameters["id"] ?: throw ApiException(400, "缺少预约编号", "BAD_REQUEST")
                call.respond(db.cancel(user.phone, id))
            }

            post("/reservations/{id}/arrive") {
                val user = call.requireUser(db)
                val id = call.parameters["id"] ?: throw ApiException(400, "缺少预约编号", "BAD_REQUEST")
                call.respond(db.arrive(user.phone, id))
            }
        }
    }
}

private fun ApplicationCall.bearerToken(): String? {
    val raw = request.headers[HttpHeaders.Authorization] ?: return null
    val token = raw.removePrefix("Bearer").trim()
    return token.ifBlank { null }
}

private fun ApplicationCall.requireUser(db: ParkingDb): UserDto {
    val token = bearerToken() ?: throw ApiException(401, "请先登录", "UNAUTHORIZED")
    return db.userByToken(token) ?: throw ApiException(401, "登录已过期，请重新登录", "UNAUTHORIZED")
}
