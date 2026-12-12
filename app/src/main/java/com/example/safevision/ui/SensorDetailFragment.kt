package com.example.safevision.ui

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.core.content.ContextCompat
import com.example.safevision.R
import com.example.safevision.data.GroundCameraStatus
import com.example.safevision.data.GroundValidationLevel
import com.example.safevision.databinding.FragmentSensorDetailBinding
import kotlinx.coroutines.launch

class SensorDetailFragment : Fragment(R.layout.fragment_sensor_detail) {
    private var _binding: FragmentSensorDetailBinding? = null
    private val binding get() = requireNotNull(_binding)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentSensorDetailBinding.bind(view)
        val viewModel = ViewModelProvider(requireActivity())[AppViewModel::class.java]

        setupInitialViews()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.dashboardState.collect { state ->
                    val telemetry = state.telemetry

                    telemetry.obstacles.forEach { reading ->
                        when (reading.direction) {
                            "Sol" -> updateSensorCard(binding.leftSensorCard, reading)
                            "Ön" -> updateSensorCard(binding.frontSensorCard, reading)
                            "Sağ" -> updateSensorCard(binding.rightSensorCard, reading)
                        }
                    }

                    binding.deviceTelemetryTitle.text = "${telemetry.deviceId} · canlı telemetri"

                    binding.groundSensorCard.sensorValue.text =
                        telemetry.groundDistanceCm?.let { "$it cm" } ?: "—"

                    val groundStatus = telemetry.groundStatus ?: "Bilinmiyor"
                    binding.groundSensorCard.sensorBadge.text = groundStatusLabel(groundStatus)
                    binding.groundSensorCard.sensorBadge.setBackgroundResource(
                        if (groundStatus == "normal") R.drawable.bg_badge_safe
                        else if (groundStatus == "possible_drop" || groundStatus == "possible_rise") {
                            R.drawable.bg_badge_warning
                        } else {
                            R.drawable.bg_badge_teal
                        }
                    )
                    binding.groundSensorCard.sensorBadge.setTextColor(
                        ContextCompat.getColor(
                            requireContext(),
                            if (groundStatus == "normal") R.color.safe
                            else if (groundStatus == "possible_drop" || groundStatus == "possible_rise") {
                                R.color.warning
                            } else {
                                R.color.teal
                            }
                        )
                    )
                    binding.groundValidationStatus.text = state.groundValidation.label
                    binding.groundValidationStatus.setTextColor(
                        ContextCompat.getColor(
                            requireContext(),
                            when (state.groundValidation.level) {
                                GroundValidationLevel.CONFIRMED -> R.color.critical
                                GroundValidationLevel.UNVERIFIED,
                                GroundValidationLevel.CALIBRATING -> R.color.warning
                                GroundValidationLevel.NORMAL -> R.color.safe
                                GroundValidationLevel.UNKNOWN -> R.color.muted
                            }
                        )
                    )
                    binding.groundCameraStatus.text = getString(
                        when (state.groundCamera.status) {
                            GroundCameraStatus.OFF -> R.string.camera_off_tof_only
                            GroundCameraStatus.PERMISSION_REQUIRED -> R.string.camera_permission_required
                            GroundCameraStatus.STARTING -> R.string.camera_starting
                            GroundCameraStatus.ACTIVE -> R.string.camera_active
                            GroundCameraStatus.UNAVAILABLE -> R.string.camera_unavailable
                        }
                    )

                    binding.accelX.metricValue.text = telemetry.accelerometerX
                    binding.accelY.metricValue.text = telemetry.accelerometerY
                    binding.accelZ.metricValue.text = telemetry.accelerometerZ

                    telemetry.leftMotorActive?.let { bindMotorStatus(binding.motorLeft.motorStatus, it) }
                    telemetry.rightMotorActive?.let { bindMotorStatus(binding.motorRight.motorStatus, it) }

                    binding.phoneLocationAccuracy.text = state.coordinate?.let { "±${it.accuracyMeters.toInt()} m" } ?: "—"
                    binding.locationSyncStatus.text = if (state.coordinate == null) {
                        if (state.hasLocationPermission) getString(R.string.location_pending)
                        else getString(R.string.location_permission_needed)
                    } else {
                        "Son senkronizasyon: ${telemetry.secondsSinceUpdate} sn önce"
                    }
                }
            }
        }
    }

    private fun setupInitialViews() {
        binding.leftSensorCard.sensorName.text = "Sol mesafe"
        binding.leftSensorCard.sensorModel.text = "HC-SR04"
        binding.leftSensorCard.sensorValue.text = "—"
        binding.leftSensorCard.sensorBadge.text = "Bekleniyor"

        binding.rightSensorCard.sensorName.text = "Sağ mesafe"
        binding.rightSensorCard.sensorModel.text = "HC-SR04"
        binding.rightSensorCard.sensorValue.text = "—"
        binding.rightSensorCard.sensorBadge.text = "Bekleniyor"

        binding.frontSensorCard.sensorName.text = "Ön mesafe"
        binding.frontSensorCard.sensorModel.text = "VL53L1X"
        binding.frontSensorCard.sensorValue.text = "—"
        binding.frontSensorCard.sensorBadge.text = "Bekleniyor"

        binding.groundSensorCard.sensorName.text = "Zemin / çukur"
        binding.groundSensorCard.sensorModel.text = "VL53L0X"
        binding.groundSensorCard.sensorValue.text = "—"

        binding.accelX.metricLabel.text = "İvme X"
        binding.accelY.metricLabel.text = "İvme Y"
        binding.accelZ.metricLabel.text = "İvme Z"

        binding.motorLeft.motorName.text = "Sol"
        binding.motorFront.motorName.text = "Ön"
        binding.motorRight.motorName.text = "Sağ"
    }

    private fun updateSensorCard(card: com.example.safevision.databinding.ViewSensorCardBinding, reading: com.example.safevision.data.ObstacleReading) {
        card.sensorValue.text = reading.distanceCm?.let { "$it cm" } ?: "—"
        card.sensorBadge.text = reading.state
        card.sensorBadge.setBackgroundResource(badgeBackground(reading.state))
        card.sensorBadge.setTextColor(ContextCompat.getColor(requireContext(), badgeColor(reading.state)))
    }

    private fun badgeBackground(state: String): Int = when (state) {
        "Kritik" -> R.drawable.bg_badge_critical
        "Uyarı" -> R.drawable.bg_badge_warning
        "Güvenli" -> R.drawable.bg_badge_safe
        else -> R.drawable.bg_badge_teal
    }

    private fun badgeColor(state: String): Int = when (state) {
        "Kritik" -> R.color.critical
        "Uyarı" -> R.color.warning
        "Güvenli" -> R.color.safe
        else -> R.color.teal
    }

    private fun groundStatusLabel(status: String): String = when (status) {
        "normal" -> "Normal"
        "possible_drop" -> "Olası çukur"
        "possible_rise" -> "Olası basamak"
        "calibrating" -> "Kalibrasyon"
        else -> "Bilinmiyor"
    }

    private fun bindMotorStatus(statusView: android.widget.TextView, active: Boolean) {
        statusView.text = if (active) "Açık" else "Kapalı"
        statusView.setBackgroundResource(if (active) R.drawable.bg_badge_warning else R.drawable.bg_badge_safe)
        statusView.setTextColor(ContextCompat.getColor(requireContext(), if (active) R.color.warning else R.color.safe))
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
