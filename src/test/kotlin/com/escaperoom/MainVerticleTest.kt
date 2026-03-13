package com.escaperoom

import io.vertx.core.DeploymentOptions
import io.vertx.core.Vertx
import io.vertx.core.json.JsonObject
import io.vertx.ext.web.client.WebClient
import io.vertx.junit5.VertxExtension
import io.vertx.junit5.VertxTestContext
import io.vertx.kotlin.coroutines.coAwait
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import java.io.File

@ExtendWith(VertxExtension::class)
class MainVerticleTest {

    private lateinit var dbFile: File
    private lateinit var client: WebClient
    private val port = 18080
    private val slotId = 1

    @BeforeEach
    fun setUp(vertx: Vertx, testContext: VertxTestContext) {
        dbFile = File.createTempFile("escaperoom-test", ".db")
        dbFile.deleteOnExit()
        client = WebClient.create(vertx)

        vertx.deployVerticle(
            MainVerticle(),
            DeploymentOptions().setConfig(
                JsonObject()
                    .put("db_url", "jdbc:sqlite:${dbFile.absolutePath}")
                    .put("port", port)
            ),
            testContext.succeedingThenComplete()
        )
    }

    @AfterEach
    fun tearDown() {
        dbFile.delete()
    }

    @Test
    fun `only one concurrent booking succeeds for the same slot`(vertx: Vertx) {
        val userCount = 10

        // Run 10 users simultaneously trying to book the same slot. Only one should succeed
        val results = runBlocking {
            (1..userCount).map { userId ->
                async {
                    client.post(port, "localhost", "/api/slots/$slotId/book")
                        .addQueryParam("user_id", userId.toString())
                        .send()
                        .coAwait()
                }
            }.awaitAll()
        }

        val bodies = results.map { it.bodyAsJsonObject() }

        val successes = bodies.count { it.containsKey("info") }
        val failures  = bodies.count { it.containsKey("error") }

        assertEquals(1, successes, "Exactly one booking should succeed")
        assertEquals(userCount - 1, failures, "All other bookings should fail as already reserved")
    }

    @Test
    fun `unbook releases a pending reservation back to available`(vertx: Vertx) {
        val userId = 42
        runBlocking {
            // Book the slot first
            val bookResponse = client.post(port, "localhost", "/api/slots/$slotId/book")
                .addQueryParam("user_id", userId.toString())
                .send()
                .coAwait()
            assertEquals("Room slot reserved", bookResponse.bodyAsJsonObject().getString("info"))

            // Unbook it
            val unbookResponse = client.post(port, "localhost", "/api/slots/$slotId/unbook")
                .addQueryParam("user_id", userId.toString())
                .send()
                .coAwait()
            assertEquals("Room slot released", unbookResponse.bodyAsJsonObject().getString("info"))

            // A different user should now be able to book the same slot
            val rebookResponse = client.post(port, "localhost", "/api/slots/$slotId/book")
                .addQueryParam("user_id", "99")
                .send()
                .coAwait()
            assertEquals("Room slot reserved", rebookResponse.bodyAsJsonObject().getString("info"))
        }
    }

    @Test
    fun `confirm moves a pending reservation to reserved`(vertx: Vertx) {
        val userId = 7
        runBlocking {
            // Book to put the slot into PENDING
            val bookResponse = client.post(port, "localhost", "/api/slots/$slotId/book")
                .addQueryParam("user_id", userId.toString())
                .send()
                .coAwait()
            assertEquals("Room slot reserved", bookResponse.bodyAsJsonObject().getString("info"))

            // Confirm the reservation
            val confirmResponse = client.post(port, "localhost", "/api/slots/$slotId/confirm")
                .addQueryParam("user_id", userId.toString())
                .send()
                .coAwait()
            assertEquals("Room slot confirmed", confirmResponse.bodyAsJsonObject().getString("info"))

            // Slot is now RESERVED — another user booking it should fail
            val overlapResponse = client.post(port, "localhost", "/api/slots/$slotId/book")
                .addQueryParam("user_id", "99")
                .send()
                .coAwait()
            assertEquals("Room slot not available", overlapResponse.bodyAsJsonObject().getString("error"))
        }
    }
}
