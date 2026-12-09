package com.ecoshare.ai.data.network

import com.ecoshare.ai.data.model.ChatMessageDto
import com.ecoshare.ai.data.model.CreateItemRequest
import com.ecoshare.ai.data.model.CreateRequestPayload
import com.ecoshare.ai.data.model.DonationRequestDto
import com.ecoshare.ai.data.model.HealthResponse
import com.ecoshare.ai.data.model.ItemDto
import com.ecoshare.ai.data.model.LiveLocationDto
import com.ecoshare.ai.data.model.SendMessagePayload
import com.ecoshare.ai.data.model.UpdateLocationPayload
import com.ecoshare.ai.data.model.UpdateRequestPayload
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface EcoShareApi {
    @GET("health")
    suspend fun health(): HealthResponse

    @GET("api/items")
    suspend fun getItems(
        @Query("status") status: String = "available",
        @Query("category") category: String? = null,
        @Query("search") search: String? = null
    ): List<ItemDto>

    @POST("api/items")
    suspend fun createItem(@Body payload: CreateItemRequest): ItemDto

    @GET("api/requests")
    suspend fun getRequests(): List<DonationRequestDto>

    @POST("api/requests")
    suspend fun createRequest(@Body payload: CreateRequestPayload): DonationRequestDto

    @PATCH("api/requests/{requestId}")
    suspend fun updateRequestStatus(
        @Path("requestId") requestId: String,
        @Body payload: UpdateRequestPayload
    ): DonationRequestDto

    @GET("api/chat/{requestId}/messages")
    suspend fun getMessages(
        @Path("requestId") requestId: String,
        @Query("since") since: String? = null
    ): List<ChatMessageDto>

    @POST("api/chat/{requestId}/messages")
    suspend fun sendMessage(
        @Path("requestId") requestId: String,
        @Body payload: SendMessagePayload
    ): ChatMessageDto

    @GET("api/chat/{requestId}/location")
    suspend fun getLiveLocations(@Path("requestId") requestId: String): List<LiveLocationDto>

    @PUT("api/chat/{requestId}/location")
    suspend fun updateLiveLocation(
        @Path("requestId") requestId: String,
        @Body payload: UpdateLocationPayload
    ): LiveLocationDto
}
