package com.escaperoom;

import io.vertx.core.AbstractVerticle;
import io.vertx.core.Promise;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.jdbc.JDBCClient;
import io.vertx.ext.sql.SQLConnection;
import io.vertx.web.Router;
import io.vertx.web.handler.BodyHandler;

public class MainVerticle extends AbstractVerticle {

    private JDBCClient jdbcClient;

    public static void main(String[] args) {
        Vertx vertx = Vertx.vertx();
        vertx.deployVerticle(new MainVerticle());
    }

    @Override
    public void start(Promise<Void> startPromise) {
        JsonObject dbConfig = new JsonObject()
            .put("url", "jdbc:sqlite:/data/escaperoom.db")
            .put("driver_class", "org.sqlite.JDBC")
            .put("max_pool_size", 5);

        jdbcClient = JDBCClient.createShared(vertx, dbConfig);

        initDatabase(startPromise);
    }

    private void initDatabase(Promise<Void> startPromise) {
        jdbcClient.getConnection(connRes -> {
            if (connRes.failed()) {
                startPromise.fail(connRes.cause());
                return;
            }

            SQLConnection conn = connRes.result();
            String createTable =
                "CREATE TABLE IF NOT EXISTS rooms (" +
                "  id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "  name TEXT NOT NULL," +
                "  theme TEXT NOT NULL," +
                "  difficulty TEXT NOT NULL," +
                "  capacity INTEGER NOT NULL" +
                ")";

            conn.execute(createTable, createRes -> {
                if (createRes.failed()) {
                    conn.close();
                    startPromise.fail(createRes.cause());
                    return;
                }

                // Seed some data if the table is empty
                conn.query("SELECT COUNT(*) as cnt FROM rooms", countRes -> {
                    if (countRes.succeeded() && countRes.result().getResults().get(0).getInteger(0) == 0) {
                        String seed =
                            "INSERT INTO rooms (name, theme, difficulty, capacity) VALUES " +
                            "('The Haunted Mansion', 'Horror', 'Hard', 6)," +
                            "('Pirate''s Cove', 'Adventure', 'Medium', 8)," +
                            "('Space Station Omega', 'Sci-Fi', 'Easy', 4)";
                        conn.execute(seed, v -> conn.close());
                    } else {
                        conn.close();
                    }

                    startHttpServer(startPromise);
                });
            });
        });
    }

    private void startHttpServer(Promise<Void> startPromise) {
        Router router = Router.router(vertx);
        router.route().handler(BodyHandler.create());

        // GET /api/rooms - list all escape rooms
        router.get("/api/rooms").handler(ctx -> {
            jdbcClient.query("SELECT * FROM rooms ORDER BY id", res -> {
                if (res.failed()) {
                    ctx.response()
                        .setStatusCode(500)
                        .putHeader("Content-Type", "application/json")
                        .end(new JsonObject().put("error", res.cause().getMessage()).encode());
                    return;
                }

                JsonArray rooms = new JsonArray();
                for (JsonArray row : res.result().getResults()) {
                    rooms.add(new JsonObject()
                        .put("id", row.getInteger(0))
                        .put("name", row.getString(1))
                        .put("theme", row.getString(2))
                        .put("difficulty", row.getString(3))
                        .put("capacity", row.getInteger(4)));
                }

                ctx.response()
                    .setStatusCode(200)
                    .putHeader("Content-Type", "application/json")
                    .end(rooms.encodePrettily());
            });
        });

        // GET /api/rooms/:id - get a single room by ID
        router.get("/api/rooms/:id").handler(ctx -> {
            String id = ctx.pathParam("id");

            jdbcClient.queryWithParams(
                "SELECT * FROM rooms WHERE id = ?",
                new JsonArray().add(id),
                res -> {
                    if (res.failed()) {
                        ctx.response()
                            .setStatusCode(500)
                            .putHeader("Content-Type", "application/json")
                            .end(new JsonObject().put("error", res.cause().getMessage()).encode());
                        return;
                    }

                    if (res.result().getResults().isEmpty()) {
                        ctx.response()
                            .setStatusCode(404)
                            .putHeader("Content-Type", "application/json")
                            .end(new JsonObject().put("error", "Room not found").encode());
                        return;
                    }

                    JsonArray row = res.result().getResults().get(0);
                    JsonObject room = new JsonObject()
                        .put("id", row.getInteger(0))
                        .put("name", row.getString(1))
                        .put("theme", row.getString(2))
                        .put("difficulty", row.getString(3))
                        .put("capacity", row.getInteger(4));

                    ctx.response()
                        .setStatusCode(200)
                        .putHeader("Content-Type", "application/json")
                        .end(room.encodePrettily());
                });
        });

        // Health check
        router.get("/health").handler(ctx ->
            ctx.response()
                .setStatusCode(200)
                .putHeader("Content-Type", "application/json")
                .end(new JsonObject().put("status", "ok").encode())
        );

        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));

        vertx.createHttpServer()
            .requestHandler(router)
            .listen(port, http -> {
                if (http.succeeded()) {
                    System.out.println("HTTP server started on port " + port);
                    startPromise.complete();
                } else {
                    startPromise.fail(http.cause());
                }
            });
    }
}
