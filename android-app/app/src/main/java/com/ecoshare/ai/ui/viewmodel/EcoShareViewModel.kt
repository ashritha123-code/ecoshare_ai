package com.ecoshare.ai.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ecoshare.ai.data.model.ChatMessageDto
import com.ecoshare.ai.data.model.CoordinatesDto
import com.ecoshare.ai.data.model.CreateItemRequest
import com.ecoshare.ai.data.model.DonationRequestDto
import com.ecoshare.ai.data.model.ItemDto
import com.ecoshare.ai.data.model.LiveLocationDto
import com.ecoshare.ai.data.network.ApiClient
import com.ecoshare.ai.data.repository.EcoShareRepository
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EcoShareUiState(
    val currentUser: FirebaseUser? = null,
    val serverUrl: String = "",
    val healthStatus: String? = null,
    val healthError: String? = null,
    val healthChecking: Boolean = false,
    val authLoading: Boolean = false,
    val items: List<ItemDto> = emptyList(),
    val itemsLoading: Boolean = false,
    val itemsError: String? = null,
    val selectedCategory: String = "All",
    val searchQuery: String = "",
    val postingItem: Boolean = false,
    val requests: List<DonationRequestDto> = emptyList(),
    val requestsLoading: Boolean = false,
    val activeRequest: DonationRequestDto? = null,
    val messages: List<ChatMessageDto> = emptyList(),
    val liveLocations: List<LiveLocationDto> = emptyList(),
    val chatLoading: Boolean = false,
    val bannerMessage: String? = null,
    val errorMessage: String? = null
)

class EcoShareViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = EcoShareRepository(ApiClient(application))
    private var loadItemsJob: Job? = null

    private val _uiState = MutableStateFlow(
        EcoShareUiState(
            currentUser = repository.currentUser(),
            serverUrl = repository.getServerUrl()
        )
    )
    val uiState: StateFlow<EcoShareUiState> = _uiState.asStateFlow()

    init {
        if (repository.currentUser() != null) {
            refreshAll()
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(errorMessage = null, bannerMessage = null) }
    }

    fun updateServerUrl(url: String) {
        val validationError = ApiClient.validateBaseUrl(url)
        if (validationError != null) {
            _uiState.update { it.copy(healthError = validationError, errorMessage = validationError) }
            return
        }
        val normalized = repository.updateServerUrl(url)
        _uiState.update {
            it.copy(
                serverUrl = normalized,
                healthError = null,
                bannerMessage = "API URL set to $normalized"
            )
        }
        checkServerHealth()
        if (_uiState.value.currentUser != null) {
            refreshAll()
        }
    }

    fun testServerHealth(rawUrl: String) {
        val validationError = ApiClient.validateBaseUrl(rawUrl)
        if (validationError != null) {
            _uiState.update { it.copy(healthChecking = false, healthStatus = null, healthError = validationError) }
            return
        }
        val normalized = repository.updateServerUrl(rawUrl)
        _uiState.update { it.copy(serverUrl = normalized) }
        checkServerHealth()
    }

    fun checkServerHealth() {
        viewModelScope.launch {
            _uiState.update { it.copy(healthChecking = true, healthError = null) }
            runCatching { repository.checkHealth() }
                .onSuccess { msg ->
                    _uiState.update {
                        it.copy(healthChecking = false, healthStatus = msg, healthError = null, errorMessage = null)
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            healthChecking = false,
                            healthStatus = null,
                            healthError = err.message ?: "Failed to connect to FastAPI backend."
                        )
                    }
                }
        }
    }

    fun signIn(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Please enter email and password.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(authLoading = true, errorMessage = null) }
            runCatching { repository.login(email, password) }
                .onSuccess { user ->
                    _uiState.update { it.copy(authLoading = false, currentUser = user) }
                    refreshAll()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(authLoading = false, errorMessage = err.message ?: "Login failed.")
                    }
                }
        }
    }

    fun register(email: String, password: String, name: String) {
        if (email.isBlank() || password.length < 6 || name.isBlank()) {
            _uiState.update {
                it.copy(errorMessage = "Enter name, valid email, and password (6+ chars).")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(authLoading = true, errorMessage = null) }
            runCatching { repository.register(email, password, name) }
                .onSuccess { user ->
                    _uiState.update {
                        it.copy(
                            authLoading = false,
                            currentUser = user,
                            bannerMessage = "Welcome to EcoShare AI, ${user.displayName ?: name}!"
                        )
                    }
                    refreshAll()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(authLoading = false, errorMessage = err.message ?: "Registration failed.")
                    }
                }
        }
    }

    fun logout() {
        repository.logout()
        _uiState.value = EcoShareUiState(
            currentUser = null,
            serverUrl = repository.getServerUrl()
        )
    }

    fun refreshAll() {
        loadItems()
        loadRequests()
    }

    fun setCategory(category: String) {
        _uiState.update { it.copy(selectedCategory = category) }
        loadItems()
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun loadItems() {
        loadItemsJob?.cancel()
        val state = _uiState.value
        loadItemsJob = viewModelScope.launch {
            _uiState.update { it.copy(itemsLoading = true, itemsError = null) }
            try {
                val list = repository.fetchItems(state.selectedCategory, state.searchQuery)
                _uiState.update { it.copy(items = list, itemsLoading = false, itemsError = null) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Exception) {
                val msg = err.message ?: "Unable to load items."
                _uiState.update {
                    it.copy(itemsLoading = false, itemsError = msg, errorMessage = msg)
                }
            } finally {
                _uiState.update { it.copy(itemsLoading = false) }
            }
        }
    }

    fun postItem(
        title: String,
        description: String,
        category: String,
        quantity: String,
        expiryOrPickup: String,
        location: String,
        imageBase64OrUrl: String,
        coordinates: CoordinatesDto?,
        onSuccess: () -> Unit
    ) {
        if (title.isBlank() || location.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Item title and pickup location are required.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(postingItem = true, errorMessage = null) }
            val payload = CreateItemRequest(
                title = title.trim(),
                description = description.trim(),
                category = category,
                quantity = quantity.trim().ifBlank { null },
                expiryDate = expiryOrPickup.trim().ifBlank { null },
                availabilityTime = expiryOrPickup.trim().ifBlank { null },
                location = location.trim(),
                pickupAddress = location.trim(),
                imageUrl = imageBase64OrUrl.trim(),
                coordinates = coordinates
            )
            runCatching { repository.postItem(payload) }
                .onSuccess { created ->
                    _uiState.update {
                        it.copy(
                            postingItem = false,
                            items = listOf(created) + it.items,
                            bannerMessage = "Posted \"${created.title}\" successfully!"
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(postingItem = false, errorMessage = err.message ?: "Failed to post item.")
                    }
                }
        }
    }

    fun requestItem(donationId: String, note: String?) {
        viewModelScope.launch {
            runCatching { repository.createRequest(donationId, note?.takeIf { it.isNotBlank() }) }
                .onSuccess { req ->
                    _uiState.update {
                        it.copy(bannerMessage = "Request sent for \"${req.donationTitle}\"!")
                    }
                    refreshAll()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Could not request item.") }
                }
        }
    }

    fun loadRequests() {
        viewModelScope.launch {
            _uiState.update { it.copy(requestsLoading = true) }
            runCatching { repository.fetchRequests() }
                .onSuccess { list ->
                    _uiState.update { it.copy(requests = list, requestsLoading = false) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(requestsLoading = false, errorMessage = err.message ?: "Failed to load requests.")
                    }
                }
        }
    }

    fun updateRequestStatus(requestId: String, newStatus: String, pickupInstructions: String? = null) {
        viewModelScope.launch {
            runCatching { repository.updateRequestStatus(requestId, newStatus, pickupInstructions) }
                .onSuccess { updated ->
                    _uiState.update {
                        it.copy(
                            bannerMessage = "Request \"${updated.donationTitle}\" marked as ${updated.status}."
                        )
                    }
                    refreshAll()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(errorMessage = err.message ?: "Failed to update request status.")
                    }
                }
        }
    }

    fun openChatForRequest(request: DonationRequestDto) {
        _uiState.update {
            it.copy(activeRequest = request, messages = emptyList(), liveLocations = emptyList())
        }
        refreshChatAndLocation(request.id)
    }

    fun refreshChatAndLocation(requestId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(chatLoading = true) }
            val msgsResult = runCatching { repository.fetchMessages(requestId) }
            val locsResult = runCatching { repository.fetchLiveLocations(requestId) }
            _uiState.update { current ->
                current.copy(
                    chatLoading = false,
                    messages = msgsResult.getOrDefault(current.messages),
                    liveLocations = locsResult.getOrDefault(current.liveLocations),
                    errorMessage = msgsResult.exceptionOrNull()?.message ?: current.errorMessage
                )
            }
        }
    }

    fun sendMessage(requestId: String, content: String) {
        if (content.isBlank()) return
        viewModelScope.launch {
            runCatching { repository.sendMessage(requestId, content.trim()) }
                .onSuccess { sent ->
                    _uiState.update { it.copy(messages = it.messages + sent) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Failed to send message.") }
                }
        }
    }

    fun shareLiveLocation(requestId: String, lat: Double, lng: Double) {
        viewModelScope.launch {
            runCatching { repository.publishLiveLocation(requestId, lat, lng) }
                .onSuccess { updated ->
                    _uiState.update { state ->
                        val others = state.liveLocations.filterNot { it.userId == updated.userId }
                        state.copy(
                            liveLocations = others + updated,
                            bannerMessage = "Live GPS location updated."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Failed to share location.") }
                }
        }
    }
}
