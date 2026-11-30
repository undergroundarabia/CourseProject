package ru.holodos.app.data.cloud

import org.json.JSONObject

class SupabaseAuthClient(
    private val config: SupabaseConfig,
    private val transport: CloudHttpTransport = UrlConnectionCloudTransport(),
) {
    suspend fun signIn(email: String, password: String): SupabaseSession {
        ensureConfigured()
        val payload = JSONObject()
            .put("email", email.trim())
            .put("password", password)
            .toString()
        val response = transport.request(
            method = "POST",
            url = "${config.normalizedUrl}/auth/v1/token?grant_type=password",
            headers = mapOf(
                "apikey" to config.publishableKey,
                "Content-Type" to "application/json",
            ),
            body = payload,
        )
        if (response.statusCode !in 200..299) {
            throw CloudRequestException(response.statusCode, readableError(response.body, "Authentication failed"))
        }
        val root = JSONObject(response.body)
        return SupabaseSession(
            accessToken = root.getString("access_token"),
            refreshToken = root.getString("refresh_token"),
            userId = root.getJSONObject("user").getString("id"),
            expiresInSeconds = root.optLong("expires_in", 3600),
        )
    }

    private fun ensureConfigured() {
        if (!config.isConfigured) throw CloudNotConfiguredException()
    }
}

internal fun readableError(body: String, fallback: String): String = runCatching {
    val json = JSONObject(body)
    json.optString("message").ifBlank { json.optString("error_description") }.ifBlank { fallback }
}.getOrDefault(fallback)
