package com.example.safevision.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.example.safevision.R
import com.example.safevision.data.SosEvent
import com.example.safevision.data.SosWriteState
import com.example.safevision.location.PhoneCoordinate
import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object SafeLocationMap {
    private const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"
    private val timestampFormatter = DateTimeFormatter
        .ofPattern("dd.MM.yyyy HH:mm:ss", Locale.getDefault())
        .withZone(ZoneId.systemDefault())

    fun coordinate(event: SosEvent?): PhoneCoordinate? {
        val lat = event?.lat?.takeIf { it.isFinite() && it in -90.0..90.0 } ?: return null
        val lng = event.lng?.takeIf { it.isFinite() && it in -180.0..180.0 } ?: return null
        val accuracy = event.accuracyM?.takeIf { it.isFinite() && it >= 0f } ?: 0f
        return PhoneCoordinate(lat, lng, accuracy)
    }

    fun open(
        fragment: Fragment,
        coordinate: PhoneCoordinate?,
        unavailableMessage: Int = R.string.location_pending
    ) {
        if (coordinate == null) {
            android.widget.Toast.makeText(
                fragment.requireContext(),
                unavailableMessage,
                android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }

        val query = formatMapCoordinate(coordinate)
        val mapsIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("geo:$query?q=$query")
        ).setPackage(GOOGLE_MAPS_PACKAGE)
        try {
            fragment.startActivity(mapsIntent)
        } catch (_: ActivityNotFoundException) {
            val browserIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://maps.google.com/?q=$query")
            )
            try {
                fragment.startActivity(browserIntent)
            } catch (_: ActivityNotFoundException) {
                AlertDialog.Builder(fragment.requireContext())
                    .setTitle(R.string.map_coordinates_title)
                    .setMessage(
                        fragment.getString(
                            R.string.map_coordinates_message,
                            formatCoordinate(coordinate)
                        )
                    )
                    .setPositiveButton(android.R.string.ok, null)
                    .show()
            }
        }
    }

    fun formatCoordinate(coordinate: PhoneCoordinate): String = String.format(
        Locale.US,
        "%.5f, %.5f",
        coordinate.latitude,
        coordinate.longitude
    )

    fun formatTimestamp(value: String): String = try {
        timestampFormatter.format(Instant.parse(value))
    } catch (_: DateTimeException) {
        value
    }

    fun formatReason(reason: String): String = when (reason.trim().lowercase()) {
        "ground_pit", "ground", "pit", "pit detected", "hole", "hole detected" ->
            "Zemin / çukur"
        "ground_rise", "step", "stairs", "stair" -> "Zemin / basamak"
        "emergency" -> "Acil durum"
        else -> reason
    }

    fun formatWriteState(state: SosWriteState): String = when (state) {
        SosWriteState.LOCAL -> "Yerel demo"
        SosWriteState.PENDING -> "Firebase'e gönderiliyor"
        SosWriteState.SAVED -> "Firebase'e kaydedildi"
        SosWriteState.FAILED -> "Firebase'e yazılamadı"
    }

    private fun formatMapCoordinate(coordinate: PhoneCoordinate): String = String.format(
        Locale.US,
        "%.5f,%.5f",
        coordinate.latitude,
        coordinate.longitude
    )
}
