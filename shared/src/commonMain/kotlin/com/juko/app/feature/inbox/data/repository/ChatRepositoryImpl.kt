package com.juko.app.feature.inbox.data.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.TokenManager
import com.juko.app.core.network.createJson
import com.juko.app.core.network.dto.CreateMessageInputDto
import com.juko.app.core.network.dto.CreateMessageResponseDto
import com.juko.app.core.network.dto.InboxResponseDto
import com.juko.app.core.network.dto.toChatMessage
import com.juko.app.core.network.dto.toConversationItem
import com.juko.app.core.util.JukoLogger
import com.juko.app.feature.inbox.domain.repository.ChatRepository
import com.juko.app.feature.inbox.presentation.ChatMessage
import com.juko.app.feature.inbox.presentation.ConversationItem
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.datetime.Clock

/**
 * Implementation of ChatRepository connecting to Ktor backend endpoints.
 */
class ChatRepositoryImpl(
    private val httpClient: HttpClient,
    private val appConfig: AppConfig = AppConfig,
    private val tokenManager: TokenManager? = null
) : ChatRepository {

    private val json = createJson()

    override suspend fun getInbox(page: Int, pageSize: Int): Result<List<ConversationItem>> {
        return try {
            val url = "${appConfig.baseUrl}/v1/messaging/inbox/"
            JukoLogger.d("MessagingAPI", "--> GET $url (page=$page, pageSize=$pageSize)")

            val response = httpClient.get(url) {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                parameter("page", page)
                parameter("page_size", pageSize)
            }

            val responseText = response.bodyAsText()
            JukoLogger.response("MessagingAPI", response.status.value, responseText)

            if (response.status.isSuccess()) {
                val inboxResponse = json.decodeFromString<InboxResponseDto>(responseText)
                val myUserId = com.juko.app.core.data.AuthStateManager.currentUserId.value
                    ?: com.juko.app.feature.profile.domain.DriverProfileManager.userId
                val items = inboxResponse.data?.map { it.toConversationItem(myUserId = myUserId) } ?: emptyList()
                Result.success(items)
            } else {
                val errorMsg = extractErrorMessage(response.status.value, responseText)
                JukoLogger.e("MessagingAPI", "getInbox failed (${response.status.value}): $errorMsg")
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            JukoLogger.e("MessagingAPI", "getInbox error: ${e.message}")
            Result.failure(e)
        }
    }

    override suspend fun sendMessage(
        rideId: Int,
        receiverId: Int,
        text: String
    ): Result<ChatMessage> {
        if (rideId <= 0 || receiverId <= 0 || receiverId == com.juko.app.core.data.AuthStateManager.currentUserId.value) {
            return Result.failure(IllegalArgumentException("A valid ride and recipient are required."))
        }
        return try {
            val url = "${appConfig.baseUrl}/v1/messaging/messages/"
            val requestDto = CreateMessageInputDto(
                receiver = receiverId,
                ride = rideId,
                text = text
            )
            JukoLogger.d("MessagingAPI", "--> POST $url (rideId=$rideId, receiverId=$receiverId, textLength=${text.length})")

            val response = httpClient.post(url) {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                setBody(requestDto)
            }

            val responseText = response.bodyAsText()
            JukoLogger.response("MessagingAPI", response.status.value, responseText)

            if (response.status.isSuccess()) {
                val createResponse = json.decodeFromString<CreateMessageResponseDto>(responseText)
                val output = createResponse.data
                if (output != null) {
                    Result.success(output.toChatMessage(isFromMe = true))
                } else {
                    Result.success(
                        ChatMessage(
                            id = Clock.System.now().toEpochMilliseconds().toString(),
                            text = text,
                            timestamp = "Just now",
                            isFromMe = true
                        )
                    )
                }
            } else {
                val errorMsg = extractErrorMessage(response.status.value, responseText)
                JukoLogger.e("MessagingAPI", "sendMessage failed with HTTP ${response.status.value}")

                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            JukoLogger.e("MessagingAPI", "sendMessage error: ${e.message}")

            Result.failure(e)
        }
    }

    override suspend fun getChatHistory(
        rideId: Int,
        otherUserId: Int,
        page: Int,
        pageSize: Int
    ): Result<List<ChatMessage>> {
        if (rideId <= 0 || otherUserId <= 0 || otherUserId == com.juko.app.core.data.AuthStateManager.currentUserId.value) {
            return Result.failure(IllegalArgumentException("A valid ride and recipient are required."))
        }
        return try {
            val url = "${appConfig.baseUrl}/v1/messaging/rides/$rideId/chat/$otherUserId/"
            JukoLogger.d("MessagingAPI", "--> GET $url (page=$page, pageSize=$pageSize)")

            val response = httpClient.get(url) {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                parameter("page", page)
                parameter("page_size", pageSize)
            }

            val responseText = response.bodyAsText()
            JukoLogger.response("MessagingAPI", response.status.value, responseText)

            if (response.status.isSuccess()) {
                val historyResponse = json.decodeFromString<com.juko.app.core.network.dto.ChatHistoryResponseDto>(responseText)
                val sorted = historyResponse.data.orEmpty().sortedWith(
                    compareBy<com.juko.app.core.network.dto.ChatHistoryOutputDto>(
                        { parseTimestampMillis(it.dateCreated) },
                        { it.id }
                    )
                )
                val items = sorted.map { it.toChatMessage(otherUserId = otherUserId) }
                Result.success(items)
            } else {
                val errorMsg = extractErrorMessage(response.status.value, responseText)
                JukoLogger.e("MessagingAPI", "getChatHistory failed (${response.status.value}): $errorMsg")
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            JukoLogger.e("MessagingAPI", "getChatHistory error: ${e.message}")
            Result.failure(e)
        }
    }

    override suspend fun markChatThreadRead(
        rideId: Int,
        otherUserId: Int
    ): Boolean {
        if (rideId <= 0 || otherUserId <= 0 || otherUserId == com.juko.app.core.data.AuthStateManager.currentUserId.value) return false
        return try {
            val url = "${appConfig.baseUrl}/v1/messaging/rides/$rideId/chat/$otherUserId/read/"
            JukoLogger.d("MessagingAPI", "--> POST $url")

            val response = httpClient.post(url) {
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
            }

            JukoLogger.response("MessagingAPI", response.status.value, response.bodyAsText())
            response.status.isSuccess()
        } catch (e: Exception) {
            JukoLogger.e("MessagingAPI", "markChatThreadRead error: ${e.message}")
            false
        }
    }

    internal fun extractErrorMessage(statusCode: Int, responseBody: String): String {
        return try {
            val jsonElement = json.parseToJsonElement(responseBody)
            if (jsonElement is kotlinx.serialization.json.JsonObject) {
                val errors = jsonElement["errors"]
                if (errors is kotlinx.serialization.json.JsonObject) {
                    val messages = mutableListOf<String>()
                    errors.forEach { (field, errVal) ->
                        when (errVal) {
                            is kotlinx.serialization.json.JsonArray -> {
                                val errList = errVal.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
                                messages.add("$field: ${errList.joinToString(", ")}")
                            }
                            is kotlinx.serialization.json.JsonPrimitive -> messages.add("$field: ${errVal.content}")
                            else -> messages.add("$field: $errVal")
                        }
                    }
                    if (messages.isNotEmpty()) return messages.joinToString("\n")
                } else if (errors is kotlinx.serialization.json.JsonPrimitive && errors.content.isNotBlank()) {
                    return errors.content
                } else if (errors is kotlinx.serialization.json.JsonArray) {
                    val errList = errors.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
                    if (errList.isNotEmpty()) return errList.joinToString(", ")
                }
                val nonField = jsonElement["non_field_errors"]
                if (nonField is kotlinx.serialization.json.JsonArray) {
                    val errList = nonField.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
                    if (errList.isNotEmpty()) return errList.joinToString(", ")
                } else if (nonField is kotlinx.serialization.json.JsonPrimitive && nonField.content.isNotBlank()) {
                    return nonField.content
                }
                val detail = (jsonElement["detail"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                if (!detail.isNullOrBlank()) return detail
                val message = (jsonElement["message"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                if (!message.isNullOrBlank()) return message
            }
            "Request failed with status $statusCode"
        } catch (_: Exception) {
            "Request failed with status $statusCode"
        }
    }

    private fun parseTimestampMillis(raw: String?): Long {
        if (raw.isNullOrBlank()) return Long.MAX_VALUE
        return try {
            kotlinx.datetime.Instant.parse(raw).toEpochMilliseconds()
        } catch (_: Exception) {
            Long.MAX_VALUE
        }
    }
}
