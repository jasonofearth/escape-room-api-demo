package com.escaperoom

import io.vertx.core.json.JsonArray
import io.vertx.core.json.JsonObject
import io.vertx.ext.jdbc.JDBCClient
import io.vertx.ext.sql.SQLConnection
import io.vertx.kotlin.coroutines.awaitResult

class RoomRepository(private val jdbcClient: JDBCClient) {

    suspend fun initDatabase() {
        val conn = awaitResult<SQLConnection> { jdbcClient.getConnection(it) }
        try {
            awaitResult<Void> {
                conn.execute(
                    """CREATE TABLE IF NOT EXISTS rooms (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        name TEXT NOT NULL,
                        theme TEXT NOT NULL,
                        difficulty TEXT NOT NULL,
                        capacity INTEGER NOT NULL
                    )""",
                    it
                )
            }

            val count = awaitResult<io.vertx.ext.sql.ResultSet> {
                conn.query("SELECT COUNT(*) FROM rooms", it)
            }.results[0].getInteger(0)

            if (count == 0) {
                awaitResult<Void> {
                    conn.execute(
                        """INSERT INTO rooms (name, theme, difficulty, capacity) VALUES
                            ('The Haunted Mansion', 'Horror', 'Hard', 6),
                            ('Pirate''s Cove', 'Adventure', 'Medium', 8),
                            ('Space Station Omega', 'Sci-Fi', 'Easy', 4)""",
                        it
                    )
                }
            }
        } finally {
            conn.close()
        }
    }

    suspend fun findAll(): List<JsonObject> {
        val result = awaitResult<io.vertx.ext.sql.ResultSet> {
            jdbcClient.query("SELECT * FROM rooms ORDER BY id", it)
        }
        return result.results.map { rowToRoom(it) }
    }

    suspend fun findById(id: String): JsonObject? {
        val result = awaitResult<io.vertx.ext.sql.ResultSet> {
            jdbcClient.queryWithParams("SELECT * FROM rooms WHERE id = ?", JsonArray().add(id), it)
        }
        return result.results.firstOrNull()?.let { rowToRoom(it) }
    }

    private fun rowToRoom(row: JsonArray) = JsonObject()
        .put("id", row.getInteger(0))
        .put("name", row.getString(1))
        .put("theme", row.getString(2))
        .put("difficulty", row.getString(3))
        .put("capacity", row.getInteger(4))
}
