package ru.holodos.app.data.cloud

import ru.holodos.app.BuildConfig

data class SupabaseConfig(
    val projectUrl: String,
    val publishableKey: String,
) {
    val isConfigured: Boolean
        get() = projectUrl.startsWith("https://") && publishableKey.isNotBlank()

    val normalizedUrl: String
        get() = projectUrl.trim().trimEnd('/')

    companion object {
        fun fromBuildConfig() = SupabaseConfig(
            projectUrl = BuildConfig.SUPABASE_URL,
            publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
        )
    }
}

data class SupabaseSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val expiresInSeconds: Long,
)

class CloudNotConfiguredException : IllegalStateException(
    "Supabase is disabled. Set HOLODOS_SUPABASE_URL and HOLODOS_SUPABASE_PUBLISHABLE_KEY.",
)

class CloudRequestException(
    val statusCode: Int,
    message: String,
) : IllegalStateException(message)
