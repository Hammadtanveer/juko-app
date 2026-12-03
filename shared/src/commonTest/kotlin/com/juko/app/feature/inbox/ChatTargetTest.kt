package com.juko.app.feature.inbox

import com.juko.app.core.data.AuthStateManager
import com.juko.app.core.network.createJson
import com.juko.app.feature.inbox.data.repository.ChatRepositoryImpl
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChatTargetTest {
    @Test
    fun missingTargetsNeverDispatchMessagingRequests() = runTest {
        var requests = 0
        val client = HttpClient(MockEngine { requests++; respond("{}") })
        val repository = ChatRepositoryImpl(client)
        assertTrue(repository.sendMessage(0, 123, "message").isFailure)
        assertTrue(repository.sendMessage(123, 0, "message").isFailure)
        assertTrue(repository.getChatHistory(-1, 123).isFailure)
        assertFalse(repository.markChatThreadRead(123, 0))
        assertEquals(0, requests)
        client.close()
    }

    @Test
    fun selfTargetNeverDispatchesAMessage() = runTest {
        var requests = 0
        val client = HttpClient(MockEngine { requests++; respond("{}") })
        try {
            AuthStateManager.setLoggedIn(true, userId = 123)
            assertTrue(ChatRepositoryImpl(client).sendMessage(456, 123, "message").isFailure)
            assertEquals(0, requests)
        } finally {
            AuthStateManager.clearSessionAsync()
            client.close()
        }
    }

    @Test
    fun validTargetIsSentExactlyAsProvided() = runTest {
        var body = ""
        val client = HttpClient(MockEngine { request ->
            body = (request.body as TextContent).text
            respond("{\"data\":null}", HttpStatusCode.Created)
        }) { install(ContentNegotiation) { json(createJson()) } }
        assertTrue(ChatRepositoryImpl(client).sendMessage(456, 789, "pickup").isSuccess)
        assertTrue(body.contains("\"receiver\":789"))
        assertTrue(body.contains("\"ride\":456"))
        client.close()
    }

    @Test
    fun getChatHistorySortsNewestFirstResponseChronologically() = runTest {
        val responseJson = """
            {
              "data": [
                {"id": 3, "ride": 456, "sender": 789, "receiver": 100, "text": "Third", "date_created": "2026-12-02T11:02:00Z"},
                {"id": 1, "ride": 456, "sender": 100, "receiver": 789, "text": "First", "date_created": "2026-12-02T11:00:00Z"},
                {"id": 2, "ride": 456, "sender": 789, "receiver": 100, "text": "Second", "date_created": "2026-12-02T11:01:00Z"}
              ]
            }
        """.trimIndent()
        val client = HttpClient(MockEngine {
            respond(
                content = responseJson,
                status = HttpStatusCode.OK,
                headers = io.ktor.http.headersOf(io.ktor.http.HttpHeaders.ContentType, "application/json")
            )
        }) { install(ContentNegotiation) { json(createJson()) } }

        val result = ChatRepositoryImpl(client).getChatHistory(rideId = 456, otherUserId = 789)
        assertTrue(result.isSuccess)
        val texts = result.getOrThrow().map { it.text }
        assertEquals(listOf("First", "Second", "Third"), texts)
        client.close()
    }
}
