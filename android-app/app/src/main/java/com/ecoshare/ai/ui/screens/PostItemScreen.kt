package com.ecoshare.ai.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ecoshare.ai.data.model.CoordinatesDto
import com.ecoshare.ai.utils.ImageUtils
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale

private val POST_CATEGORIES = listOf("Food", "Groceries", "Books", "Clothes", "Electronics", "Other")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostItemScreen(
    posting: Boolean,
    onPostItem: (
        title: String,
        description: String,
        category: String,
        quantity: String,
        expiryOrPickup: String,
        location: String,
        imageBase64OrUrl: String,
        coordinates: CoordinatesDto?
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("Food") }
    var categoryExpanded by remember { mutableStateOf(false) }
    var quantity by rememberSaveable { mutableStateOf("") }
    var expiryOrPickup by rememberSaveable { mutableStateOf("") }
    var location by rememberSaveable { mutableStateOf("") }

    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedPreviewUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var previewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var imageDataUri by remember { mutableStateOf("") }
    var processingImage by remember { mutableStateOf(false) }

    var coordinates by remember { mutableStateOf<CoordinatesDto?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var capturingGps by remember { mutableStateOf(false) }

    fun encodeSelectedUri(uri: Uri, sourceLabel: String) {
        selectedPreviewUriString = uri.toString()
        processingImage = true
        statusText = "Compressing $sourceLabel photo..."
        scope.launch(Dispatchers.IO) {
            val result = runCatching { ImageUtils.uriToCompressedImageResult(context, uri) }
            withContext(Dispatchers.Main) {
                processingImage = false
                result.onSuccess { (bitmap, dataUri) ->
                    previewBitmap = bitmap
                    imageDataUri = dataUri
                    statusText = "$sourceLabel photo ready."
                }.onFailure {
                    statusText = "Failed to process $sourceLabel image: ${it.message}"
                }
            }
        }
    }

    // Re-hydrate preview bitmap & compressed base64 if Activity was recreated while a URI was already selected.
    LaunchedEffect(selectedPreviewUriString) {
        val savedUri = selectedPreviewUriString
        if (!savedUri.isNullOrBlank() && (imageDataUri.isBlank() || previewBitmap == null) && !processingImage) {
            encodeSelectedUri(Uri.parse(savedUri), "selected")
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uriString = pendingCameraUriString
        if (success && !uriString.isNullOrBlank()) {
            encodeSelectedUri(Uri.parse(uriString), "camera")
        } else if (!success) {
            pendingCameraUriString = null
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            encodeSelectedUri(uri, "gallery")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = ImageUtils.createTempCameraUri(context)
            pendingCameraUriString = uri.toString()
            cameraLauncher.launch(uri)
        } else {
            statusText = "Camera permission denied. You can still pick from Gallery."
        }
    }

    fun fetchCurrentGps() {
        capturingGps = true
        scope.launch {
            val result = captureDeviceCoordinates(context)
            capturingGps = false
            result.onSuccess { (coords, address) ->
                coordinates = coords
                if (location.isBlank() && !address.isNullOrBlank()) {
                    location = address
                }
                statusText = "GPS captured: ${"%.5f".format(coords.lat)}, ${"%.5f".format(coords.lng)}"
            }.onFailure { err ->
                statusText = err.message ?: "Unable to get GPS location."
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            fetchCurrentGps()
        } else {
            statusText = "Location permission denied. Enter pickup address manually."
        }
    }

    val hasSelectedPhoto = !selectedPreviewUriString.isNullOrBlank() || previewBitmap != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Post Surplus Resource",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        if (hasSelectedPhoto) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap!!,
                            contentDescription = "Selected item preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        )
                    } else if (!selectedPreviewUriString.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(Uri.parse(selectedPreviewUriString))
                                .crossfade(true)
                                .build(),
                            contentDescription = "Selected item preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        )
                    }

                    if (processingImage) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { galleryLauncher.launch("image/*") }) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Change Photo")
                        }
                        TextButton(onClick = {
                            selectedPreviewUriString = null
                            pendingCameraUriString = null
                            previewBitmap = null
                            imageDataUri = ""
                            statusText = "Photo removed."
                        }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Remove Photo", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Add a photo via Camera or Gallery",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val hasCam = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasCam) {
                        val uri = ImageUtils.createTempCameraUri(context)
                        pendingCameraUriString = uri.toString()
                        cameraLauncher.launch(uri)
                    } else {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Camera")
            }

            OutlinedButton(
                onClick = { galleryLauncher.launch("image/*") },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Gallery")
            }
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Item Title *") },
            placeholder = { Text("e.g., Fresh Vegetable Meals") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        ExposedDropdownMenuBox(
            expanded = categoryExpanded,
            onExpandedChange = { categoryExpanded = !categoryExpanded }
        ) {
            OutlinedTextField(
                value = category,
                onValueChange = {},
                readOnly = true,
                label = { Text("Category") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                modifier = Modifier
                    .menuAnchor()
                    .fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = categoryExpanded,
                onDismissRequest = { categoryExpanded = false }
            ) {
                POST_CATEGORIES.forEach { cat ->
                    DropdownMenuItem(
                        text = { Text(cat) },
                        onClick = {
                            category = cat
                            categoryExpanded = false
                        }
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = quantity,
                onValueChange = { quantity = it },
                label = { Text("Quantity") },
                placeholder = { Text("e.g., 10 packs") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = expiryOrPickup,
                onValueChange = { expiryOrPickup = it },
                label = { Text("Expiry / Pickup Window") },
                placeholder = { Text("Today 7 PM") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Description") },
            placeholder = { Text("Condition, ingredients, or packaging details") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = location,
            onValueChange = { location = it },
            label = { Text("Donor Pickup Location *") },
            placeholder = { Text("Address or landmark") },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedButton(
            onClick = {
                val fineGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                val coarseGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                if (fineGranted || coarseGranted) {
                    fetchCurrentGps()
                } else {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            },
            enabled = !capturingGps,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (capturingGps) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                if (coordinates != null) {
                    "GPS Ready (${"%.4f".format(coordinates!!.lat)}, ${"%.4f".format(coordinates!!.lng)})"
                } else {
                    "Capture Current GPS Coordinates"
                }
            )
        }

        if (!statusText.isNullOrBlank()) {
            Text(
                text = statusText!!,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Button(
            onClick = {
                onPostItem(
                    title,
                    description,
                    category,
                    quantity,
                    expiryOrPickup,
                    location,
                    imageDataUri,
                    coordinates
                )
            },
            enabled = !posting && !processingImage,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            if (posting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Text(if (processingImage) "Processing Photo..." else "Publish Donation")
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@SuppressLint("MissingPermission")
suspend fun captureDeviceCoordinates(context: Context): Result<Pair<CoordinatesDto, String?>> {
    return runCatching {
        val fused = LocationServices.getFusedLocationProviderClient(context)
        val loc = fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
            ?: fused.lastLocation.await()
            ?: error("GPS unavailable. Turn on device Location and try again.")

        val coords = CoordinatesDto(lat = loc.latitude, lng = loc.longitude)
        val addressLine = withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                val list = Geocoder(context, Locale.getDefault())
                    .getFromLocation(loc.latitude, loc.longitude, 1)
                list?.firstOrNull()?.getAddressLine(0)
            }.getOrNull()
        }
        coords to addressLine
    }
}
