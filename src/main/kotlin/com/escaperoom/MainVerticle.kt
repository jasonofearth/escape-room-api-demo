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

    override suspend fun start() {
        val dbConfig = JsonObject()
            .put("url", "jdbc:sqlite:/data/escaperoom.db")
            .put("driver_class", "org.sqlite.JDBC")
            .put("max_pool_size", 5)

        val jdbcClient = JDBCClient.createShared(vertx, dbConfig)
        val repository = RoomRepository(jdbcClient)

        repository.initDatabase()
        startHttpServer(repository)
    }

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

        val port = System.getenv("PORT")?.toInt() ?: 8080

        awaitResult<HttpServer> {
            vertx.createHttpServer()
                .requestHandler(router)
                .listen(port, it)
        }

        println("HTTP server started on port $port")
    }
}
