package com.example.safevision.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.example.safevision.R
import com.example.safevision.data.ObstacleReading
import com.example.safevision.data.SosStatus
import com.example.safevision.databinding.FragmentDashboardBinding
import com.example.safevision.location.PhoneCoordinate
import kotlinx.coroutines.launch
import java.util.Locale

class DashboardFragment : Fragment(R.layout.fragment_dashboard) {
    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = requireNotNull(_binding)
    private lateinit var viewModel: AppViewModel

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            viewModel.setLocationPermissionGranted(results.values.any { it })
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentDashboardBinding.bind(view)
        viewModel = ViewModelProvider(requireActivity())[AppViewModel::class.java]

        SafeVisionImages.load(requireContext(), binding.safeStatusIcon, "ic_status_safe.svg")
        SafeVisionImages.load(requireContext(), binding.locationStatusIcon, "ic_status_teal.svg")
        SafeVisionImages.load(requireContext(), binding.locationMarker, "ic_location_marker.svg")

        binding.testButton.setOnClickListener { viewModel.toggleTestScenario() }
        binding.logoutButton.setOnClickListener {
            findNavController().navigate(R.id.action_dashboard_to_login)
        }
        binding.sosActionButton.setOnClickListener { viewModel.advanceSos() }
        binding.openMapsButton.setOnClickListener { openCurrentLocation() }
        binding.sosLocation.setOnClickListener { openCurrentLocation() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.dashboardState.collect(::render)
            }
        }
        requestLocationIfNeeded()
    }

    private fun requestLocationIfNeeded() {
        val fineGranted = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (fineGranted || coarseGranted) {
            viewModel.setLocationPermissionGranted(true)
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun render(state: DashboardUiState) {
        val telemetry = state.telemetry
        val sosStatus = telemetry.sosStatus
        val activeSos = sosStatus?.isActive == true

        binding.accountEmail.text = state.userEmail
        binding.deviceId.text = telemetry.deviceId
        binding.lastUpdateMetric.metricLabel.text = "Son veri"
        binding.lastUpdateMetric.metricValue.text = "${telemetry.secondsSinceUpdate} sn önce"
        binding.batteryMetric.metricLabel.text = "Pil"
        binding.batteryMetric.metricValue.text = "%${telemetry.batteryPercent}"
        binding.wifiMetric.metricLabel.text = "Wi-Fi"
        binding.wifiMetric.metricValue.text = "${telemetry.wifiDbm} dBm"
        bindDistance(
            binding.leftDistance,
            binding.leftDistanceFill,
            binding.leftDistanceValue,
            telemetry.obstacles[0],
            activeSos
        )
        bindDistance(
            binding.frontDistance,
            binding.frontDistanceFill,
            binding.frontDistanceValue,
            telemetry.obstacles[1],
            activeSos
        )
        bindDistance(
            binding.rightDistance,
            binding.rightDistanceFill,
            binding.rightDistanceValue,
            telemetry.obstacles[2],
            activeSos
        )

        binding.sosBanner.visibility = if (activeSos) View.VISIBLE else View.GONE
        binding.appHeader.visibility = if (activeSos) View.GONE else View.VISIBLE
        binding.sosWorkflowCard.visibility =
            if (sosStatus != null) View.VISIBLE else View.GONE
        binding.locationCard.visibility = if (activeSos) View.GONE else View.VISIBLE
        binding.deviceMetrics.visibility = if (activeSos) View.GONE else View.VISIBLE
        binding.normalAlertsCard.visibility = if (activeSos) View.GONE else View.VISIBLE
        binding.deviceStatusLabel.text = if (activeSos) "SOS gönderildi" else "Çevrimiçi"
        binding.deviceStatusIcon.visibility = View.VISIBLE
        SafeVisionImages.load(
            requireContext(),
            binding.deviceStatusIcon,
            if (activeSos) "ic_status_critical.svg" else "ic_status_safe.svg"
        )
        binding.deviceStatusBadge.setBackgroundResource(
            if (activeSos) R.drawable.bg_badge_critical else R.drawable.bg_badge_safe
        )
        binding.deviceStatusLabel.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (activeSos) R.color.critical else R.color.safe
            )
        )
        binding.deviceStatusStrip.setBackgroundColor(
            ContextCompat.getColor(
                requireContext(),
                if (activeSos) R.color.critical else R.color.teal
            )
        )
        renderSosWorkflow(sosStatus)
        renderLocation(state.coordinate, state.hasLocationPermission)
    }

    private fun bindDistance(
        name: TextView,
        fill: View,
        value: TextView,
        obstacle: ObstacleReading,
        isSos: Boolean
    ) {
        name.text = obstacle.direction
        value.text = "${obstacle.distanceCm} cm · ${obstacle.state}"
        val color = when (obstacle.state) {
            "Kritik" -> R.color.critical
            "Uyarı" -> R.color.warning
            else -> R.color.safe
        }
        value.setTextColor(ContextCompat.getColor(requireContext(), color))
        fill.setBackgroundResource(
            when (obstacle.state) {
                "Kritik" -> R.drawable.bg_progress_critical
                "Uyarı" -> R.drawable.bg_progress_warning
                else -> R.drawable.bg_progress_safe
            }
        )
        val fillWidth = when {
            obstacle.state == "Kritik" -> 155
            obstacle.direction == "Ön" -> 100
            obstacle.direction == "Sağ" -> 34
            isSos -> 155
            else -> 52
        }
        fill.layoutParams = fill.layoutParams.apply {
            width = (fillWidth * resources.displayMetrics.density).toInt()
        }
    }

    private fun renderSosWorkflow(status: SosStatus?) {
        if (status == null) return
        binding.dashboardContent.removeView(binding.sosWorkflowCard)
        val obstaclesIndex = binding.dashboardContent.indexOfChild(binding.obstaclesCard)
        binding.dashboardContent.addView(binding.sosWorkflowCard, obstaclesIndex)
        binding.sosTitle.text = if (status.isActive) {
            "ACİL DURUM: SOS alarmı aktif (Durum:\n${status.title})"
        } else {
            "SOS alarmı kapatıldı"
        }
        binding.sosActor.text = "İşlemi yapan: ${viewModel.dashboardState.value.userEmail} · 14:33"
        binding.sosLocation.text = viewModel.dashboardState.value.coordinate?.let {
            "Telefon konumu: maps.google.com/?q=${formatMapCoordinate(it)}"
        } ?: "Telefon konumu: ${getString(R.string.location_pending)}"
        binding.sosActionButton.text = status.nextAction
        binding.sosActionButton.isEnabled = status.isActive
        val currentIndex = if (status == SosStatus.CLOSED) 4 else status.stepIndex + 1
        renderSosStep(binding.sosStepNew, SosStatus.NEW, currentIndex)
        renderSosStep(binding.sosStepSeen, SosStatus.SEEN, currentIndex)
        renderSosStep(binding.sosStepContacted, SosStatus.CONTACTED, currentIndex)
        renderSosStep(binding.sosStepClosed, SosStatus.CLOSED, currentIndex)
    }

    private fun renderSosStep(
        step: com.example.safevision.databinding.RowSosStepBinding,
        stepStatus: SosStatus,
        currentIndex: Int
    ) {
        val completed = currentIndex > stepStatus.stepIndex
        val current = currentIndex == stepStatus.stepIndex
        step.stepTitle.text = stepStatus.title
        step.stepMarker.text = if (completed) "✓" else (stepStatus.stepIndex + 1).toString()
        val background = when {
            completed -> R.drawable.bg_step_complete
            current -> R.drawable.bg_step_current
            else -> R.drawable.bg_step_pending
        }
        step.stepMarker.setBackgroundResource(background)
        step.stepMarker.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (completed || current) R.color.white else R.color.muted
            )
        )
        step.stepDetail.text = when {
            stepStatus == SosStatus.NEW -> "Alarm 14:32'de alındı"
            current -> "İşlem bekliyor"
            completed -> "Tamamlandı"
            else -> "Bekleniyor"
        }
    }

    private fun renderLocation(coordinate: PhoneCoordinate?, hasPermission: Boolean) {
        binding.locationStatus.text = when {
            coordinate != null -> getString(R.string.phone_location_active)
            hasPermission -> getString(R.string.location_pending)
            else -> getString(R.string.location_permission_needed)
        }
        binding.locationCoordinates.text = coordinate?.let(::formatCoordinate)
            ?: getString(R.string.location_pending)
        binding.sosLocation.text = coordinate?.let {
            "Telefon konumu: maps.google.com/?q=${formatMapCoordinate(it)}"
        } ?: "Telefon konumu: ${getString(R.string.location_pending)}"
    }

    private fun openMaps(coordinate: PhoneCoordinate) {
        val query = formatMapCoordinate(coordinate)
        val mapsIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("geo:$query?q=$query")
        ).setPackage(GOOGLE_MAPS_PACKAGE)
        try {
            startActivity(mapsIntent)
        } catch (_: ActivityNotFoundException) {
            val browserIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://maps.google.com/?q=$query")
            )
            try {
                startActivity(browserIntent)
            } catch (_: ActivityNotFoundException) {
                showCoordinates(coordinate)
            }
        }
    }

    private fun openCurrentLocation() {
        val coordinate = viewModel.dashboardState.value.coordinate
        if (coordinate == null) {
            Toast.makeText(
                requireContext(),
                getString(R.string.location_pending),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        openMaps(coordinate)
    }

    private fun showCoordinates(coordinate: PhoneCoordinate) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.map_coordinates_title)
            .setMessage(
                getString(
                    R.string.map_coordinates_message,
                    formatCoordinate(coordinate)
                )
            )
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun formatCoordinate(coordinate: PhoneCoordinate): String = String.format(
        Locale.US,
        "%.5f, %.5f",
        coordinate.latitude,
        coordinate.longitude
    )

    private fun formatMapCoordinate(coordinate: PhoneCoordinate): String = String.format(
        Locale.US,
        "%.5f,%.5f",
        coordinate.latitude,
        coordinate.longitude
    )

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"
    }
}
