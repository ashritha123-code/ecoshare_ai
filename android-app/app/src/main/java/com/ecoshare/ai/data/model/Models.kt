package com.ecoshare.ai.data.model

data class CoordinatesDto(
    val lat: Double,
    val lng: Double
)

data class ItemDto(
    val id: String,
    val donorId: String,
    val donorName: String,
    val title: String,
    val description: String = "",
    val category: String,
    val condition: String = "Good",
    val location: String,
    val pickupAddress: String? = null,
    val imageUrl: String = "",
    val images: List<String> = emptyList(),
    val quantity: String? = null,
    val availabilityTime: String? = null,
    val expiryDate: String? = null,
    val contactInfo: String? = null,
    val coordinates: CoordinatesDto? = null,
    val status: String = "available",
    val createdAt: String = "",
    val verified: Boolean = false
)

data class CreateItemRequest(
    val title: String,
    val description: String,
    val category: String,
    val condition: String = "Good",
    val quantity: String? = null,
    val expiryDate: String? = null,
    val availabilityTime: String? = null,
    val location: String,
    val pickupAddress: String? = null,
    val imageUrl: String = "",
    val contactInfo: String? = null,
    val coordinates: CoordinatesDto? = null
)

data class DonationRequestDto(
    val id: String,
    val donationId: String,
    val donationTitle: String,
    val donorId: String,
    val donorName: String,
    val receiverId: String,
    val receiverName: String,
    val status: String,
    val createdAt: String,
    val updatedAt: String,
    val pickupInstructions: String? = null,
    val note: String? = null
)

data class CreateRequestPayload(
    val donationId: String,
    val note: String? = null
)

data class UpdateRequestPayload(
    val status: String,
    val pickupInstructions: String? = null,
    val note: String? = null
)

data class ChatMessageDto(
    val id: String,
    val chatId: String,
    val senderId: String,
    val content: String,
    val type: String = "text",
    val timestamp: String,
    val read: Boolean = false
)

data class SendMessagePayload(
    val content: String,
    val type: String = "text"
)

data class LiveLocationDto(
    val userId: String,
    val userName: String,
    val requestId: String,
    val role: String = "receiver",
    val lat: Double,
    val lng: Double,
    val updatedAt: String
)

data class UpdateLocationPayload(
    val lat: Double,
    val lng: Double
)

data class HealthResponse(
    val status: String,
    val firebaseProject: String,
    val firebaseReady: Boolean
)
