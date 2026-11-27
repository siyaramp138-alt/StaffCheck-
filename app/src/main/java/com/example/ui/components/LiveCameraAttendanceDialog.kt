package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.AttendanceStatus
import com.example.data.DateHelper
import com.example.hardware.CapturedLocation
import com.example.hardware.LocationHelper
import com.example.hardware.PhotoCodec
import com.example.ui.theme.LocalAttendanceColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class CameraPunchMode {
    CHECK_IN,
    CHECK_OUT
}

@Composable
fun LiveCameraAttendanceDialog(
    employeeName: String,
    employeeCode: String,
    shiftStart: String,
    mode: CameraPunchMode,
    officeLabel: String?,
    officeLatitude: Double?,
    officeLongitude: Double?,
    officeRadiusMeters: Long?,
    requireWithinRadius: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirmPunch: (
        status: AttendanceStatus,
        location: CapturedLocation?,
        photoBase64: String,
        note: String?
    ) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val semantic = LocalAttendanceColors.current

    fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    var cameraGranted by remember { mutableStateOf(hasCameraPermission()) }
    var locationGranted by remember { mutableStateOf(hasLocationPermission()) }
    var useFrontCamera by remember { mutableStateOf(true) }

    var isFetchingLocation by remember { mutableStateOf(false) }
    var capturedLocation by remember { mutableStateOf<CapturedLocation?>(null) }
    var locationError by remember { mutableStateOf<String?>(null) }

    var isCapturingPhoto by remember { mutableStateOf(false) }
    var capturedPhotoBase64 by remember { mutableStateOf<String?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    val suggestedStatus = remember(shiftStart) {
        val shiftStartMin = DateHelper.parseTime24hToMinutes(shiftStart)
        val nowMin = DateHelper.currentMinutesOfDay()
        if (shiftStartMin != null && nowMin > shiftStartMin + 15L) {
            AttendanceStatus.LATE
        } else {
            AttendanceStatus.PRESENT
        }
    }
    var selectedStatus by remember { mutableStateOf(suggestedStatus) }
    var noteText by remember { mutableStateOf("") }
    var liveClock by remember { mutableStateOf("") }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        cameraGranted = results[Manifest.permission.CAMERA] == true || hasCameraPermission()
        locationGranted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            hasLocationPermission()
    }

    fun refreshLocation() {
        if (!locationGranted) return
        scope.launch {
            isFetchingLocation = true
            locationError = null
            LocationHelper.fetchCurrentLocation(context)
                .onSuccess { capturedLocation = it }
                .onFailure { locationError = it.localizedMessage ?: "Could not detect GPS location." }
            isFetchingLocation = false
        }
    }

    LaunchedEffect(Unit) {
        val fmt = SimpleDateFormat("hh:mm:ss a", Locale.getDefault())
        while (true) {
            liveClock = fmt.format(Date())
            delay(1000L)
        }
    }

    LaunchedEffect(Unit) {
        if (!cameraGranted || !locationGranted) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.CAMERA,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(locationGranted) {
        if (locationGranted && capturedLocation == null) {
            refreshLocation()
        }
    }

    val distanceMeters: Long? = remember(capturedLocation, officeLatitude, officeLongitude) {
        val loc = capturedLocation
        if (loc != null && officeLatitude != null && officeLongitude != null) {
            LocationHelper.distanceMetersBetween(loc.latitude, loc.longitude, officeLatitude, officeLongitude)
        } else null
    }

    val hasGeofence = officeLatitude != null && officeLongitude != null && (officeRadiusMeters ?: 0L) >= 50L
    val isWithinZone: Boolean? = if (hasGeofence && distanceMeters != null && officeRadiusMeters != null) {
        distanceMeters <= officeRadiusMeters
    } else null

    val blockedByGeofence = requireWithinRadius && hasGeofence && (isWithinZone != true)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false
        )
    ) {
        BackHandler(onBack = onDismiss)

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (mode == CameraPunchMode.CHECK_IN) {
                                "Live Camera Check-In"
                            } else {
                                "Live Camera Check-Out"
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "$employeeName ($employeeCode) • $liveClock",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_camera_dialog_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close)
                        )
                    }
                }

                // Permission Gate or Camera Viewport
                if (!cameraGranted || !locationGranted) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "Camera & Location Permission Needed",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "StaffCheck captures a live selfie and verifies your current GPS coordinates when marking attendance.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.CAMERA,
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("grant_camera_location_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Allow Camera & Location")
                            }
                        }
                    }
                } else {
                    // Live CameraX Preview OR Captured Selfie Preview
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFF0A1412)),
                        contentAlignment = Alignment.Center
                    ) {
                        val decodedBitmap = remember(capturedPhotoBase64) {
                            PhotoCodec.decodeBase64ToImageBitmap(capturedPhotoBase64)
                        }
                        if (decodedBitmap != null) {
                            Image(
                                bitmap = decodedBitmap,
                                contentDescription = stringResource(R.string.cd_selfie_thumbnail),
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = semantic.present,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VerifiedUser,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Live Photo Ready",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { capturedPhotoBase64 = null },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color.Black.copy(alpha = 0.55f),
                                    contentColor = Color.White
                                ),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(12.dp)
                                    .testTag("retake_photo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Retake")
                            }
                        } else {
                            CameraPreviewBox(
                                useFrontCamera = useFrontCamera,
                                imageCapture = imageCapture,
                                lifecycleOwner = lifecycleOwner,
                                onCameraError = { cameraError = it },
                                modifier = Modifier.fillMaxSize()
                            )

                            // Circular Face Guide Overlay
                            Box(
                                modifier = Modifier
                                    .size(175.dp)
                                    .border(
                                        width = 2.dp,
                                        color = Color.White.copy(alpha = 0.65f),
                                        shape = CircleShape
                                    )
                            )

                            // Top live clock pill
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Black.copy(alpha = 0.58f),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF4ADE80))
                                    )
                                    Text(
                                        text = "LIVE • $liveClock",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }

                            // Flip Camera button
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                            ) {
                                IconButton(
                                    onClick = { useFrontCamera = !useFrontCamera },
                                    modifier = Modifier.testTag("flip_camera_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Cameraswitch,
                                        contentDescription = stringResource(R.string.cd_flip_camera),
                                        tint = Color.White
                                    )
                                }
                            }

                            // Capture Shutter Button
                            Button(
                                onClick = {
                                    if (isCapturingPhoto) return@Button
                                    isCapturingPhoto = true
                                    cameraError = null
                                    val executor = ContextCompat.getMainExecutor(context)
                                    imageCapture.takePicture(
                                        executor,
                                        object : ImageCapture.OnImageCapturedCallback() {
                                            override fun onCaptureSuccess(image: ImageProxy) {
                                                val encoded = try {
                                                    PhotoCodec.imageProxyToCompactBase64(
                                                        imageProxy = image,
                                                        mirrorHorizontally = useFrontCamera
                                                    )
                                                } finally {
                                                    image.close()
                                                }
                                                isCapturingPhoto = false
                                                if (encoded != null) {
                                                    capturedPhotoBase64 = encoded
                                                } else {
                                                    cameraError = "Could not process captured photo. Try again."
                                                }
                                            }

                                            override fun onError(exception: ImageCaptureException) {
                                                Log.e("LiveCamera", "Capture failed", exception)
                                                isCapturingPhoto = false
                                                cameraError = exception.localizedMessage
                                                    ?: "Camera capture failed. Try again."
                                            }
                                        }
                                    )
                                },
                                enabled = !isCapturingPhoto,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color(0xFF0A3F39)
                                ),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 14.dp)
                                    .height(48.dp)
                                    .testTag("capture_selfie_button")
                            ) {
                                if (isCapturingPhoto) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Capturing...")
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.CameraAlt,
                                        contentDescription = stringResource(R.string.cd_capture_photo),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Capture Live Selfie", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (cameraError != null) {
                        Text(
                            text = cameraError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                // Live GPS Location & Geofence Verification Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Live GPS Location",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            IconButton(
                                onClick = { refreshLocation() },
                                enabled = locationGranted && !isFetchingLocation,
                                modifier = Modifier.testTag("refresh_gps_button")
                            ) {
                                if (isFetchingLocation) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.MyLocation,
                                        contentDescription = stringResource(R.string.cd_refresh_location)
                                    )
                                }
                            }
                        }

                        val loc = capturedLocation
                        when {
                            !locationGranted -> {
                                Text(
                                    text = "Location permission required to record attendance location.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            loc != null -> {
                                Text(
                                    text = loc.address,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "GPS: %.5f, %.5f",
                                        loc.latitude,
                                        loc.longitude
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            locationError != null -> {
                                Text(
                                    text = locationError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            else -> {
                                Text(
                                    text = "Detecting current GPS coordinates...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Office Geofence Distance Status
                        if (hasGeofence && officeRadiusMeters != null) {
                            val zoneColor = when (isWithinZone) {
                                true -> semantic.present
                                false -> semantic.absent
                                null -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            val zoneBg = when (isWithinZone) {
                                true -> semantic.presentContainer
                                false -> semantic.absentContainer
                                null -> MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = zoneBg
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isWithinZone == true) {
                                            Icons.Rounded.CheckCircle
                                        } else {
                                            Icons.Rounded.WarningAmber
                                        },
                                        contentDescription = null,
                                        tint = zoneColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    val officeName = officeLabel?.takeIf { it.isNotBlank() } ?: "Office"
                                    val statusText = when {
                                        distanceMeters == null -> "Waiting for GPS to verify distance from $officeName (${officeRadiusMeters}m zone)"
                                        isWithinZone == true -> "${LocationHelper.formatDistance(distanceMeters)} from $officeName • Inside ${officeRadiusMeters}m zone"
                                        else -> "${LocationHelper.formatDistance(distanceMeters)} from $officeName • Outside ${officeRadiusMeters}m zone"
                                    }
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = zoneColor
                                    )
                                }
                            }
                        }
                    }
                }

                // Status selector for Check-In mode
                if (mode == CameraPunchMode.CHECK_IN) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Attendance Status",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                AttendanceStatus.PRESENT,
                                AttendanceStatus.LATE,
                                AttendanceStatus.HALF_DAY
                            ).forEach { st ->
                                val (fg, bg) = statusColorsFor(st)
                                FilterChip(
                                    selected = selectedStatus == st,
                                    onClick = { selectedStatus = st },
                                    label = { Text(st.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = fg,
                                        selectedLabelColor = Color.White,
                                        containerColor = bg.copy(alpha = 0.55f),
                                        labelColor = fg
                                    )
                                )
                            }
                        }

                        OutlinedTextField(
                            value = noteText,
                            onValueChange = { noteText = it.take(240) },
                            label = { Text("Note / Work Site (optional)") },
                            placeholder = { Text("e.g. Main office, Client visit") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (blockedByGeofence) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = "Your manager requires being inside the configured office radius (${officeRadiusMeters}m) to punch attendance. Move closer and tap Refresh GPS.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Final Submit CTA
                val readyToSubmit = !isSaving &&
                    !capturedPhotoBase64.isNullOrBlank() &&
                    capturedLocation != null &&
                    !blockedByGeofence

                Button(
                    onClick = {
                        val photo = capturedPhotoBase64 ?: return@Button
                        onConfirmPunch(
                            selectedStatus,
                            capturedLocation,
                            photo,
                            noteText.trim().ifBlank { null }
                        )
                    },
                    enabled = readyToSubmit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("submit_camera_punch_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Saving Verified Attendance...")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                capturedPhotoBase64.isNullOrBlank() -> "Capture Live Selfie First"
                                capturedLocation == null -> "Waiting for Live GPS..."
                                mode == CameraPunchMode.CHECK_IN -> "Submit Verified Check-In"
                                else -> "Submit Verified Check-Out"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraPreviewBox(
    useFrontCamera: Boolean,
    imageCapture: ImageCapture,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    onCameraError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(useFrontCamera, lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        var providerRef: ProcessCameraProvider? = null

        cameraProviderFuture.addListener(
            {
                try {
                    val provider = cameraProviderFuture.get()
                    providerRef = provider
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val primarySelector = if (useFrontCamera) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }
                    val selector = if (provider.hasCamera(primarySelector)) {
                        primarySelector
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                } catch (e: Exception) {
                    Log.e("CameraPreviewBox", "Failed to bind CameraX", e)
                    onCameraError("Camera preview unavailable on this device.")
                }
            },
            executor
        )

        onDispose {
            try {
                providerRef?.unbindAll()
            } catch (_: Exception) {
                // Safe cleanup
            }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}
