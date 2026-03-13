package com.escaperoom

import io.vertx.core.Vertx
import io.vertx.core.http.HttpServer
import io.vertx.core.json.JsonArray
import io.vertx.core.json.JsonObject
import io.vertx.ext.jdbc.JDBCClient
import io.vertx.ext.web.Router
import io.vertx.ext.web.handler.BodyHandler
import io.vertx.kotlin.coroutines.CoroutineVerticle
import io.vertx.kotlin.coroutines.awaitResult
import kotlinx.coroutines.launch

class MainVerticle : CoroutineVerticle() {

    companion object {
        @JvmStatic
        fun main(args: Array<String>) {
            Vertx.vertx().deployVerticle(MainVerticle())
        }
    }

    /**
     * Start the server
     */
    override suspend fun start() {
        val dbConfig = JsonObject()
            .put("url", config.getString("db_url", "jdbc:sqlite:/data/escaperoom.db"))
            .put("driver_class", "org.sqlite.JDBC")
            .put("max_pool_size", 5)

        val jdbcClient = JDBCClient.createShared(vertx, dbConfig)
        val repository = RoomRepository(jdbcClient)

        repository.initDatabase()
        startHttpServer(repository)
    }

    /**
     * Set up the server with routes that process using the repository
     */
    private suspend fun startHttpServer(repository: RoomRepository) {
        val router = Router.router(vertx)
        router.route().handler(BodyHandler.create())

        router.get("/api/rooms").handler { ctx ->
            launch {
                try {
                    val rooms = repository.findAll()
                    ctx.response()
                        .setStatusCode(200)
                        .putHeader("Content-Type", "application/json")
                        .end(JsonArray(rooms).encodePrettily())
                } catch (e: Exception) {
                    ctx.response()
                        .setStatusCode(500)
                        .putHeader("Content-Type", "application/json")
                        .end(JsonObject().put("error", e.message).encode())
                }
            }
        }

        router.get("/api/rooms/:id").handler { ctx ->
            launch {
                try {
                    val room = repository.findById(ctx.pathParam("id"))
                    if (room == null) {
                        ctx.response()
                            .setStatusCode(404)
                            .putHeader("Content-Type", "application/json")
                            .end(JsonObject().put("error", "Room not found").encode())
                    } else {
                        ctx.response()
                            .setStatusCode(200)
                            .putHeader("Content-Type", "application/json")
                            .end(room.encodePrettily())
                    }
                } catch (e: Exception) {
                    ctx.response()
                        .setStatusCode(500)
                        .putHeader("Content-Type", "application/json")
                        .end(JsonObject().put("error", e.message).encode())
                }
            }
        }

        router.get("/health").handler { ctx ->
            ctx.response()
                .setStatusCode(200)
                .putHeader("Content-Type", "application/json")
                .end(JsonObject().put("status", "ok").encode())
        }

        router.post("/api/slots/:slot_id/book").handler { ctx ->
            val userId: Int = Integer.parseInt(ctx.queryParam("user_id")[0])
            val slotId: Int = Integer.parseInt(ctx.pathParam("slot_id"))
            launch {
                try {
                    val reserved: Boolean = repository.attemptToReserveSlot(slotId = slotId, userId = userId)
                    if(reserved) {
                        ctx.response()
                            .setStatusCode(200)
                            .putHeader("Content-Type", "application/json")
                            .end(JsonObject().put("info", "Room slot reserved").encode())
                    } else {
                        ctx.response()
                            .setStatusCode(200)
                            .putHeader("Content-Type", "application/json")
                            .end(JsonObject().put("error", "Room slot not available").encode())
                    }
                } catch (e: Exception) {
                    ctx.response()
                        .setStatusCode(500)
                        .putHeader("Content-Type", "application/json")
                        .end(JsonObject().put("error", e.message).encode())
                }
            }
        }

        router.post("/api/slots/:slot_id/unbook").handler { ctx ->
            val userId: Int = Integer.parseInt(ctx.queryParam("user_id")[0])
            val slotId: Int = Integer.parseInt(ctx.pathParam("slot_id"))
            launch {
                try {
                    val reserved: Boolean = repository.cancelPendingReservation(slotId = slotId, userId = userId)
                    if(reserved) {
                        ctx.response()
                            .setStatusCode(200)
                            .putHeader("Content-Type", "application/json")
                            .end(JsonObject().put("info", "Room slot released").encode())
                    } else {
                        ctx.response()
                            .setStatusCode(200)
                            .putHeader("Content-Type", "application/json")
                            .end(JsonObject().put("error", "No room slot found").encode())
                    }
                } catch (e: Exception) {
                    ctx.response()
                        .setStatusCode(500)
                        .putHeader("Content-Type", "application/json")
                        .end(JsonObject().put("error", e.message).encode())
                }
            }
        }

        router.post("/api/slots/:slot_id/confirm").handler { ctx ->
            val userId: Int = Integer.parseInt(ctx.queryParam("user_id")[0])
            val slotId: Int = Integer.parseInt(ctx.pathParam("slot_id"))
            launch {
                try {
                    val reserved: Boolean = repository.confirmReservation(slotId = slotId, userId = userId)
                    if(reserved) {
                        ctx.response()
                            .setStatusCode(200)
                            .putHeader("Content-Type", "application/json")
                            .end(JsonObject().put("info", "Room slot confirmed").encode())
                    } else {
                        ctx.response()
                            .setStatusCode(200)
                            .putHeader("Content-Type", "application/json")
                            .end(JsonObject().put("error", "No pending reservation found").encode())
                    }
                } catch (e: Exception) {
                    ctx.response()
                        .setStatusCode(500)
                        .putHeader("Content-Type", "application/json")
                        .end(JsonObject().put("error", e.message).encode())
                }
            }
        }

        val port = config.getInteger("port", System.getenv("PORT")?.toInt() ?: 8080)

        awaitResult<HttpServer> {
            vertx.createHttpServer()
                .requestHandler(router)
                .listen(port, it)
        }

        println("HTTP server started on port $port")
    }
}
