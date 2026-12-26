package com.example.openobd.data.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Resolves human-readable plaza / highway names from GPS coordinates using Android's
 * built-in Geocoder (no Google Maps API key required). Fails gracefully offline.
 */
object GateGeocoderHelper {

    suspend fun resolvePlaceLabel(context: Context, lat: Double, lon: Double): String? {
        if (!Geocoder.isPresent()) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val geocoder = Geocoder(context.applicationContext, Locale.getDefault())
                val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine<Address?> { cont ->
                        geocoder.getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (cont.isActive) cont.resume(addresses.firstOrNull())
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(null)
                            }
                        })
                    }
                } else {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
                }
                formatAddress(address)
            }.getOrNull()
        }
    }

    private fun formatAddress(address: Address?): String? {
        address ?: return null
        val feature = address.featureName?.takeIf { it.isNotBlank() && it.any(Char::isLetter) }
        val road = address.thoroughfare?.takeIf { it.isNotBlank() }
        val locality = address.locality?.takeIf { it.isNotBlank() }
            ?: address.subAdminArea?.takeIf { it.isNotBlank() }
            ?: address.adminArea?.takeIf { it.isNotBlank() }
        return listOfNotNull(road ?: feature, locality)
            .distinct()
            .joinToString(", ")
            .takeIf { it.isNotBlank() }
            ?.take(48)
    }
}
