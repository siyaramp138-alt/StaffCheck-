package com.example.hardware

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import android.util.Base64
import androidx.camera.core.ImageProxy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToLong

data class CapturedLocation(
    val latitude: Double,
    val longitude: Double,
    val address: String,
    val accuracyMeters: Float?
)

object LocationHelper {

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context): Result<CapturedLocation> {
        return try {
            val client = LocationServices.getFusedLocationProviderClient(context)
            val cts = CancellationTokenSource()
            val location: Location? = try {
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
            } catch (_: Exception) {
                null
            } ?: try {
                client.lastLocation.await()
            } catch (_: Exception) {
                null
            }

            if (location == null) {
                return Result.failure(
                    IllegalStateException("Unable to detect GPS location. Turn on Location services and try again.")
                )
            }

            val address = reverseGeocode(context, location.latitude, location.longitude)
            Result.success(
                CapturedLocation(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    address = address,
                    accuracyMeters = if (location.hasAccuracy()) location.accuracy else null
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun distanceMetersBetween(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double
    ): Long {
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lng1, lat2, lng2, results)
        return results[0].coerceAtLeast(0f).roundToLong()
    }

    fun formatDistance(meters: Long?): String {
        if (meters == null) return ""
        return if (meters < 1000L) {
            "${meters}m"
        } else {
            String.format(Locale.US, "%.1f km", meters / 1000.0)
        }
    }

    private suspend fun reverseGeocode(
        context: Context,
        latitude: Double,
        longitude: Double
    ): String = withContext(Dispatchers.IO) {
        val fallback = String.format(Locale.US, "%.5f, %.5f", latitude, longitude)
        if (!Geocoder.isPresent()) return@withContext fallback
        try {
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(latitude, longitude, 1) { list ->
                        if (cont.isActive) cont.resume(list)
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 1).orEmpty()
            }
            val addr = addresses.firstOrNull() ?: return@withContext fallback
            val parts = listOfNotNull(
                addr.subLocality?.takeIf { it.isNotBlank() },
                addr.thoroughfare?.takeIf { it.isNotBlank() },
                addr.locality?.takeIf { it.isNotBlank() },
                addr.adminArea?.takeIf { it.isNotBlank() }
            ).distinct()
            val formatted = parts.joinToString(", ").take(150)
            formatted.ifBlank { addr.getAddressLine(0)?.take(150) ?: fallback }
        } catch (_: Exception) {
            fallback
        }
    }
}

object PhotoCodec {

    /**
     * Converts a CameraX ImageProxy into a compact, rotated JPEG Base64 thumbnail
     * sized well below Firestore's 65KB rule limit (typically 10-20KB).
     */
    fun imageProxyToCompactBase64(
        imageProxy: ImageProxy,
        mirrorHorizontally: Boolean
    ): String? {
        return try {
            val rawBitmap = imageProxy.toBitmap()
            val rotation = imageProxy.imageInfo.rotationDegrees.toFloat()
            val matrix = Matrix().apply {
                if (rotation != 0f) postRotate(rotation)
                if (mirrorHorizontally) postScale(-1f, 1f)
            }
            val oriented = Bitmap.createBitmap(
                rawBitmap,
                0,
                0,
                rawBitmap.width,
                rawBitmap.height,
                matrix,
                true
            )
            val maxDim = 240
            val scale = minOf(
                maxDim.toFloat() / oriented.width.coerceAtLeast(1),
                maxDim.toFloat() / oriented.height.coerceAtLeast(1),
                1f
            )
            val targetW = (oriented.width * scale).toInt().coerceAtLeast(1)
            val targetH = (oriented.height * scale).toInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(oriented, targetW, targetH, true)

            val output = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 62, output)
            val bytes = output.toByteArray()
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64ToImageBitmap(base64: String?): ImageBitmap? {
        if (base64.isNullOrBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }
}
