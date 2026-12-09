package com.ecoshare.ai.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ecoshare.ai.ui.screens.ChatLocationScreen
import com.ecoshare.ai.ui.screens.HomeFeedScreen
import com.ecoshare.ai.ui.screens.LoginScreen
import com.ecoshare.ai.ui.screens.PostItemScreen
import com.ecoshare.ai.ui.screens.RequestsScreen
import com.ecoshare.ai.ui.screens.ServerConfigDialog
import com.ecoshare.ai.ui.viewmodel.EcoShareViewModel

private enum class MainTab(val label: String) {
    FEED("Feed"),
    POST("Post Item"),
    REQUESTS("Requests")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcoShareApp(viewModel: EcoShareViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by remember { mutableStateOf(MainTab.FEED) }
    var showChatScreen by remember { mutableStateOf(false) }
    var showServerDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.bannerMessage, state.errorMessage) {
        val message = state.errorMessage ?: state.bannerMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearFeedback()
        }
    }

    val user = state.currentUser
    if (user == null) {
        LoginScreen(
            loading = state.authLoading,
            errorMessage = state.errorMessage,
            onLogin = viewModel::signIn,
            onRegister = viewModel::register
        )
        return
    }

    val activeRequest = state.activeRequest
    if (showChatScreen && activeRequest != null) {
        ChatLocationScreen(
            request = activeRequest,
            currentUserId = user.uid,
            messages = state.messages,
            liveLocations = state.liveLocations,
            onBack = { showChatScreen = false },
            onRefresh = { viewModel.refreshChatAndLocation(activeRequest.id) },
            onSendMessage = { msg -> viewModel.sendMessage(activeRequest.id, msg) },
            onShareMyLocation = { lat, lng ->
                viewModel.shareLiveLocation(activeRequest.id, lat, lng)
            }
        )
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "EcoShare AI",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                },
                actions = {
                    IconButton(onClick = { showServerDialog = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Backend API URL")
                    }
                    IconButton(onClick = {
                        showChatScreen = false
                        viewModel.logout()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign Out")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentTab == MainTab.FEED,
                    onClick = {
                        currentTab = MainTab.FEED
                        viewModel.loadItems()
                    },
                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                    label = { Text(MainTab.FEED.label) }
                )
                NavigationBarItem(
                    selected = currentTab == MainTab.POST,
                    onClick = { currentTab = MainTab.POST },
                    icon = { Icon(Icons.Default.AddCircle, contentDescription = null) },
                    label = { Text(MainTab.POST.label) }
                )
                NavigationBarItem(
                    selected = currentTab == MainTab.REQUESTS,
                    onClick = {
                        currentTab = MainTab.REQUESTS
                        viewModel.loadRequests()
                    },
                    icon = { Icon(Icons.Default.ListAlt, contentDescription = null) },
                    label = { Text(MainTab.REQUESTS.label) }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (currentTab) {
                MainTab.FEED -> HomeFeedScreen(
                    items = state.items,
                    loading = state.itemsLoading,
                    errorMessage = state.itemsError,
                    currentUserId = user.uid,
                    selectedCategory = state.selectedCategory,
                    searchQuery = state.searchQuery,
                    onSelectCategory = viewModel::setCategory,
                    onSearchChange = { query ->
                        viewModel.setSearchQuery(query)
                        viewModel.loadItems()
                    },
                    onRefresh = viewModel::loadItems,
                    onOpenServerSettings = { showServerDialog = true },
                    onOpenPostItem = { currentTab = MainTab.POST },
                    onRequestItem = viewModel::requestItem
                )

                MainTab.POST -> PostItemScreen(
                    posting = state.postingItem,
                    onPostItem = { title, desc, cat, qty, expiry, loc, img, coords ->
                        viewModel.postItem(
                            title = title,
                            description = desc,
                            category = cat,
                            quantity = qty,
                            expiryOrPickup = expiry,
                            location = loc,
                            imageBase64OrUrl = img,
                            coordinates = coords,
                            onSuccess = { currentTab = MainTab.FEED }
                        )
                    }
                )

                MainTab.REQUESTS -> RequestsScreen(
                    requests = state.requests,
                    currentUserId = user.uid,
                    loading = state.requestsLoading,
                    onRefresh = viewModel::loadRequests,
                    onUpdateStatus = viewModel::updateRequestStatus,
                    onOpenChat = { req ->
                        viewModel.openChatForRequest(req)
                        showChatScreen = true
                    }
                )
            }
        }
    }

    if (showServerDialog) {
        ServerConfigDialog(
            currentUrl = state.serverUrl,
            healthStatus = state.healthStatus,
            healthError = state.healthError,
            healthChecking = state.healthChecking,
            onDismiss = { showServerDialog = false },
            onSave = { url ->
                viewModel.updateServerUrl(url)
                showServerDialog = false
            },
            onTest = viewModel::testServerHealth
        )
    }
}
