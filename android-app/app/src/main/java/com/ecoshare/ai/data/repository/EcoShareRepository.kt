package com.ecoshare.ai.data.repository

import com.ecoshare.ai.data.model.ChatMessageDto
import com.ecoshare.ai.data.model.CreateItemRequest
import com.ecoshare.ai.data.model.CreateRequestPayload
import com.ecoshare.ai.data.model.DonationRequestDto
import com.ecoshare.ai.data.model.ItemDto
import com.ecoshare.ai.data.model.LiveLocationDto
import com.ecoshare.ai.data.model.SendMessagePayload
import com.ecoshare.ai.data.model.UpdateLocationPayload
import com.ecoshare.ai.data.model.UpdateRequestPayload
import com.ecoshare.ai.data.network.ApiClient
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.tasks.await
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class EcoShareRepository(
    private val apiClient: ApiClient,
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    fun currentUser(): FirebaseUser? = firebaseAuth.currentUser

    suspend fun login(email: String, password: String): FirebaseUser {
        val result = firebaseAuth.signInWithEmailAndPassword(email.trim(), password).await()
        return result.user ?: error("Sign-in succeeded but user is null.")
    }

    suspend fun register(email: String, password: String, fullName: String): FirebaseUser {
        val result = firebaseAuth.createUserWithEmailAndPassword(email.trim(), password).await()
        val user = result.user ?: error("Registration succeeded but user is null.")
        if (fullName.isNotBlank()) {
            val profileUpdates = UserProfileChangeRequest.Builder()
                .setDisplayName(fullName.trim())
                .build()
            user.updateProfile(profileUpdates).await()
        }
        return user
    }

    fun logout() {
        firebaseAuth.signOut()
    }

    fun getServerUrl(): String = apiClient.getBaseUrl()

    fun updateServerUrl(url: String): String = apiClient.setBaseUrl(url)

    suspend fun checkHealth(): String = wrapApiCall {
        val health = apiClient.api().health()
        "Connected to ${health.firebaseProject} (Firebase ready: ${health.firebaseReady})"
    }

    suspend fun fetchItems(category: String? = null, search: String? = null): List<ItemDto> =
        wrapApiCall {
            apiClient.api().getItems(
                status = "available",
                category = category?.takeIf { it != "All" },
                search = search?.takeIf { it.isNotBlank() }
            )
        }

    suspend fun postItem(request: CreateItemRequest): ItemDto =
        wrapApiCall { apiClient.api().createItem(request) }

    suspend fun fetchRequests(): List<DonationRequestDto> =
        wrapApiCall { apiClient.api().getRequests() }

    suspend fun createRequest(donationId: String, note: String?): DonationRequestDto =
        wrapApiCall { apiClient.api().createRequest(CreateRequestPayload(donationId, note)) }

    suspend fun updateRequestStatus(
        requestId: String,
        status: String,
        pickupInstructions: String? = null
    ): DonationRequestDto = wrapApiCall {
        apiClient.api().updateRequestStatus(
            requestId,
            UpdateRequestPayload(status = status, pickupInstructions = pickupInstructions)
        )
    }

    suspend fun fetchMessages(requestId: String): List<ChatMessageDto> =
        wrapApiCall { apiClient.api().getMessages(requestId) }

    suspend fun sendMessage(requestId: String, content: String): ChatMessageDto =
        wrapApiCall { apiClient.api().sendMessage(requestId, SendMessagePayload(content = content)) }

    suspend fun fetchLiveLocations(requestId: String): List<LiveLocationDto> =
        wrapApiCall { apiClient.api().getLiveLocations(requestId) }

    suspend fun publishLiveLocation(requestId: String, lat: Double, lng: Double): LiveLocationDto =
        wrapApiCall { apiClient.api().updateLiveLocation(requestId, UpdateLocationPayload(lat, lng)) }

    private inline fun <T> wrapApiCall(block: () -> T): T {
        return try {
            block()
        } catch (e: HttpException) {
            val body = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
            throw IllegalStateException(
                "API error (${e.code()}): ${body?.take(220) ?: e.message()}"
            )
        } catch (e: UnknownHostException) {
            throw IllegalStateException(
                "Unable to resolve host in ${apiClient.getBaseUrl()}. Enter your laptop's numeric IPv4 address (e.g. http://192.168.1.15:8000/)."
            )
        } catch (e: SocketTimeoutException) {
            throw IllegalStateException(
                "Timed out connecting to ${apiClient.getBaseUrl()}. Ensure uvicorn is running on port 8000 and phone + laptop share the same Wi-Fi."
            )
        } catch (e: IOException) {
            throw IllegalStateException(
                "Cannot reach FastAPI at ${apiClient.getBaseUrl()}. Verify laptop IP and port 8000."
            )
        }
    }
}
