package com.juko.app.feature.inbox.data.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.TokenManager
import com.juko.app.core.network.createJson
import com.juko.app.core.network.dto.InboxResponseDto
import com.juko.app.core.network.dto.toConversationItem
import com.juko.app.core.util.JukoLogger
import com.juko.app.feature.inbox.domain.repository.ChatRepository
import com.juko.app.feature.inbox.presentation.ConversationItem
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess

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
            val token = tokenManager?.getAccessToken()
            val url = "${appConfig.baseUrl}/v1/messaging/inbox/"
            JukoLogger.d("MessagingAPI", "--> GET $url (page=$page, pageSize=$pageSize)")

            val response = httpClient.get(url) {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                if (!token.isNullOrBlank()) {
                    header("Authorization", "Bearer $token")
                }
                parameter("page", page)
                parameter("page_size", pageSize)
            }

            val responseText = response.bodyAsText()
            JukoLogger.response("MessagingAPI", response.status.value, responseText)

            if (response.status.isSuccess()) {
                val inboxResponse = json.decodeFromString<InboxResponseDto>(responseText)
                val items = inboxResponse.data?.map { it.toConversationItem() } ?: emptyList()
                Result.success(items)
            } else {
                JukoLogger.e("MessagingAPI", "getInbox failed (${response.status.value}): $responseText")
                Result.failure(Exception("Failed to fetch inbox: HTTP ${response.status.value}"))
            }
        } catch (e: Exception) {
            JukoLogger.e("MessagingAPI", "getInbox error: ${e.message}")
            Result.failure(e)
        }
    }
}
