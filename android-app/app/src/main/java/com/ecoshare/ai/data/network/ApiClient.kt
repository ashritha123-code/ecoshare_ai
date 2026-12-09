package com.ecoshare.ai.data.network

import android.content.Context
import com.ecoshare.ai.BuildConfig
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

class ApiClient(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var cachedBaseUrl: String = sanitizeStoredUrl(
        prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL
    )

    @Volatile
    private var cachedApi: EcoShareApi = buildApi(cachedBaseUrl)

    fun getBaseUrl(): String = cachedBaseUrl

    fun setBaseUrl(rawUrl: String): String {
        val validationError = validateBaseUrl(rawUrl)
        if (validationError != null) {
            throw IllegalArgumentException(validationError)
        }
        val normalized = normalizeBaseUrl(rawUrl)
        prefs.edit().putString(KEY_BASE_URL, normalized).apply()
        if (normalized != cachedBaseUrl) {
            cachedBaseUrl = normalized
            cachedApi = buildApi(normalized)
        }
        return normalized
    }

    fun api(): EcoShareApi = cachedApi

    private fun buildApi(baseUrl: String): EcoShareApi {
        val authInterceptor = Interceptor { chain ->
            val original = chain.request()
            val user = FirebaseAuth.getInstance().currentUser
            val builder = original.newBuilder()

            if (user != null) {
                val tokenResult = runCatching {
                    Tasks.await(user.getIdToken(false), 5, TimeUnit.SECONDS)
                }.getOrNull()
                val token = tokenResult?.token
                if (!token.isNullOrBlank()) {
                    builder.header("Authorization", "Bearer $token")
                }
            }
            chain.proceed(builder.build())
        }

        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(logging)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(EcoShareApi::class.java)
    }

    companion object {
        private const val PREFS_NAME = "ecoshare_prefs"
        private const val KEY_BASE_URL = "api_base_url"
        const val DEFAULT_BASE_URL = "http://127.0.0.1:8000/"

        private fun sanitizeStoredUrl(raw: String): String {
            return if (validateBaseUrl(raw) == null) normalizeBaseUrl(raw) else DEFAULT_BASE_URL
        }

        /**
         * Returns null when [raw] is a valid reachable URL, or a user-facing validation message.
         */
        fun validateBaseUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                return "Enter your laptop's numeric IPv4 address, e.g. http://192.168.1.15:8000/"
            }
            val lower = trimmed.lowercase()
            if ("<" in trimmed || ">" in trimmed || "your_laptop" in lower || "laptop_ip" in lower || " " in trimmed) {
                return "Enter your laptop's numeric IPv4 address, e.g. http://192.168.1.15:8000/"
            }
            val normalized = normalizeBaseUrl(trimmed)
            val parsed = normalized.toHttpUrlOrNull()
                ?: return "Invalid URL. Enter your laptop's numeric IPv4 address, e.g. http://192.168.1.15:8000/"
            if (parsed.host.isBlank()) {
                return "Enter your laptop's numeric IPv4 address, e.g. http://192.168.1.15:8000/"
            }
            return null
        }

        fun normalizeBaseUrl(raw: String): String {
            val trimmed = raw.trim().ifEmpty { DEFAULT_BASE_URL }
            val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "http://$trimmed"
            }
            return if (withScheme.endsWith("/")) withScheme else "$withScheme/"
        }
    }
}
