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
                        length INTEGER NOT NULL,
                        capacity INTEGER NOT NULL
                    )""",
                    it
                )
            }

            awaitResult<Void> {
                conn.execute(
                    """CREATE TABLE IF NOT EXISTS reservation_slots (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        slot_time TEXT NOT NULL,
                        room_id INTEGER NOT NULL,
                        reservation_status TEXT NOT NULL,
                        reserved_at INTEGER,
                        reserved_by INTEGER
                    )""",
                    it
                )
            }

            val roomCount = awaitResult<io.vertx.ext.sql.ResultSet> {
                conn.query("SELECT COUNT(*) FROM rooms", it)
            }.results[0].getInteger(0)

            if (roomCount == 0) {
                awaitResult<Void> {
                    conn.execute(
                        """INSERT INTO rooms (name, theme, difficulty, length, capacity) VALUES
                            ('The Haunted Mansion', 'Horror', 'Hard', 3, 6),
                            ('Pirate''s Cove', 'Adventure', 'Medium', 2, 8),
                            ('Space Station Omega', 'Sci-Fi', 'Easy', 1, 4)""",
                        it
                    )
                }
            }

            val slotCount = awaitResult<io.vertx.ext.sql.ResultSet> {
                conn.query("SELECT COUNT(*) FROM reservation_slots", it)
            }.results[0].getInteger(0)

            if (slotCount == 0) {
                awaitResult<Void> {
                    conn.execute(
                        """INSERT INTO reservation_slots (slot_time,room_id,reservation_status,reserved_at) VALUES
                            ('2026-4-1T10:00', 1, 'NOT_RESERVED', 0),
                            ('2026-4-1T11:15', 1, 'NOT_RESERVED', 0),
                            ('2026-4-1T12:30', 1, 'NOT_RESERVED', 0),
                            ('2026-4-1T13:45', 1, 'NOT_RESERVED', 0),
                            ('2026-4-1T15:00', 1, 'NOT_RESERVED', 0),
                            ('2026-4-1T10:00', 2, 'NOT_RESERVED', 0),
                            ('2026-4-1T12:15', 2, 'NOT_RESERVED', 0),
                            ('2026-4-1T14:30', 2, 'NOT_RESERVED', 0),
                            ('2026-4-1T10:00', 3, 'NOT_RESERVED', 0),
                            ('2026-4-1T13:15', 3, 'NOT_RESERVED', 0)""",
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

    /**
     * Attempt to reserve a slot. A valid reservation can happen on a slot that is
     * 1. NOT_RESERVED or
     * 2. PENDING, but reserved_at is longer than 300 seconds (5 minutes)
     * If the reservation occurs the update will succeed
     *
     */
    suspend fun attemptToReserveSlot(slotId: Int, userId: Int):Boolean {
        val result = awaitResult<io.vertx.ext.sql.UpdateResult> {
            jdbcClient.updateWithParams("UPDATE reservation_slots " +
                    "SET reservation_status = 'PENDING', reserved_at = strftime('%s','now'), reserved_by = ? " +
                    "WHERE id = ? AND (" +
                    "    reservation_status = 'NOT_RESERVED'" +
                    "    OR (" +
                    "      reservation_status = 'PENDING'" +
                    "      AND reserved_at < (strftime('%s', 'now') - 300)" +
                    "    )" +
                    "  )",
                JsonArray().add(userId).add(slotId),it)
        }.updated
        if(result > 1) {
            // If this happens something went wrong with JDBC auto increment or someone added reservation slots
            // and set the ids that overlapped. This should never ever happen.
            throw RuntimeException("Two reservations with the same id were found")
        }
        return result > 0
    }

    suspend fun confirmReservation(slotId: Int, userId: Int):Boolean {
        val result = awaitResult<io.vertx.ext.sql.ResultSet> {
            jdbcClient.queryWithParams("UPDATE reservation_slots " +
                    "SET reservation_status = 'RESERVED'" +
                    "WHERE id = ? AND reservation_status IN ('PENDING') AND " +
                    "reserved_by = ?",
                JsonArray().add(slotId).add(userId),it)
        }.results[0].getInteger(0)
        if(result > 1) {
            // If this happens something went wrong with JDBC auto increment or someone added reservation slots
            // and set the ids that overlapped. This should never ever happen.
            throw RuntimeException("Two reservations with the same id were found")
        }
        return result > 0
    }

    suspend fun cancelPendingReservation(slotId: Int, userId: Int):Boolean {
        val result = awaitResult<io.vertx.ext.sql.ResultSet> {
            jdbcClient.queryWithParams("UPDATE reservation_slots " +
                    "SET reservation_status = 'NOT_RESERVED'" +
                    "WHERE id = ? AND reservation_status IN ('PENDING') AND " +
                    "reserved_by = ?",
                JsonArray().add(slotId).add(userId),it)
        }.results[0].getInteger(0)
        if(result > 1) {
            // If this happens something went wrong with JDBC auto increment or someone added reservation slots
            // and set the ids that overlapped. This should never ever happen.
            throw RuntimeException("Two reservations with the same id were found")
        }
        return result > 0
    }

    private fun rowToRoom(row: JsonArray) = JsonObject()
        .put("id", row.getInteger(0))
        .put("name", row.getString(1))
        .put("theme", row.getString(2))
        .put("difficulty", row.getString(3))
        .put("length", row.getInteger(4))
        .put("capacity", row.getInteger(5))
}
