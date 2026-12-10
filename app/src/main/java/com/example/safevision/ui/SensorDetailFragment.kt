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
import com.example.safevision.databinding.FragmentSensorDetailBinding
import kotlinx.coroutines.launch

class SensorDetailFragment : Fragment(R.layout.fragment_sensor_detail) {
    private var _binding: FragmentSensorDetailBinding? = null
    private val binding get() = requireNotNull(_binding)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentSensorDetailBinding.bind(view)
        val viewModel = ViewModelProvider(requireActivity())[AppViewModel::class.java]

        binding.leftSensorCard.sensorName.text = "Sol mesafe"
        binding.leftSensorCard.sensorModel.text = "HC-SR04"
        binding.leftSensorCard.sensorValue.text = "120 cm"
        binding.leftSensorCard.sensorBadge.text = "Güvenli"
        binding.rightSensorCard.sensorName.text = "Sağ mesafe"
        binding.rightSensorCard.sensorModel.text = "HC-SR04"
        binding.rightSensorCard.sensorValue.text = "150 cm"
        binding.rightSensorCard.sensorBadge.text = "Güvenli"
        binding.frontSensorCard.sensorName.text = "Ön mesafe"
        binding.frontSensorCard.sensorModel.text = "VL53L1X"
        binding.frontSensorCard.sensorValue.text = "85 cm"
        binding.frontSensorCard.sensorBadge.text = "Uyarı"
        binding.frontSensorCard.sensorBadge.setBackgroundResource(R.drawable.bg_badge_warning)
        binding.frontSensorCard.sensorBadge.setTextColor(
            ContextCompat.getColor(requireContext(), R.color.warning)
        )
        binding.groundSensorCard.sensorName.text = "Zemin / çukur"
        binding.groundSensorCard.sensorModel.text = "VL53L0X"
        binding.accelX.metricLabel.text = "İvme X"
        binding.accelY.metricLabel.text = "İvme Y"
        binding.accelZ.metricLabel.text = "İvme Z"

        binding.motorLeft.motorName.text = "Sol"
        binding.motorFront.motorName.text = "Ön"
        binding.motorFront.motorStatus.text = "—"
        binding.motorRight.motorName.text = "Sağ"

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.dashboardState.collect { state ->
                    state.telemetry.obstacles.forEach { reading ->
                        when (reading.direction) {
                            "Sol" -> {
                                binding.leftSensorCard.sensorValue.text =
                                    reading.distanceCm?.let { "$it cm" } ?: "—"
                                binding.leftSensorCard.sensorBadge.text = reading.state
                                binding.leftSensorCard.sensorBadge.setBackgroundResource(
                                    badgeBackground(reading.state)
                                )
                                binding.leftSensorCard.sensorBadge.setTextColor(
                                    ContextCompat.getColor(requireContext(), badgeColor(reading.state))
                                )
                            }
                            "Ön" -> {
                                binding.frontSensorCard.sensorValue.text =
                                    reading.distanceCm?.let { "$it cm" } ?: "—"
                                binding.frontSensorCard.sensorBadge.text = reading.state
                                binding.frontSensorCard.sensorBadge.setBackgroundResource(
                                    badgeBackground(reading.state)
                                )
                                binding.frontSensorCard.sensorBadge.setTextColor(
                                    ContextCompat.getColor(requireContext(), badgeColor(reading.state))
                                )
                            }
                            "Sağ" -> {
                                binding.rightSensorCard.sensorValue.text =
                                    reading.distanceCm?.let { "$it cm" } ?: "—"
                                binding.rightSensorCard.sensorBadge.text = reading.state
                                binding.rightSensorCard.sensorBadge.setBackgroundResource(
                                    badgeBackground(reading.state)
                                )
                                binding.rightSensorCard.sensorBadge.setTextColor(
                                    ContextCompat.getColor(requireContext(), badgeColor(reading.state))
                                )
                            }
                        }
                    }
                    val telemetry = state.telemetry
                    binding.deviceTelemetryTitle.text = "${telemetry.deviceId} · canlı telemetri"
                    telemetry.groundDistanceCm?.let {
                        binding.groundSensorCard.sensorValue.text = "$it cm"
                    } ?: run {
                        binding.groundSensorCard.sensorValue.text = "—"
                    }
                    val groundStatus = telemetry.groundStatus
                        ?: if (telemetry.groundCalibrated == true) "Kalibre" else null
                    binding.groundSensorCard.sensorBadge.text =
                        listOfNotNull(telemetry.groundCalibrated?.let {
                            if (it) "Kalibre" else "Kalibre değil"
                        }, groundStatus).distinct().joinToString(" · ").ifBlank { "—" }

                    binding.accelX.metricValue.text = telemetry.accelerometerX
                    binding.accelY.metricValue.text = telemetry.accelerometerY
                    binding.accelZ.metricValue.text = telemetry.accelerometerZ
                    telemetry.leftMotorActive?.let {
                        bindMotorStatus(binding.motorLeft.motorStatus, it)
                    }
                    telemetry.rightMotorActive?.let {
                        bindMotorStatus(binding.motorRight.motorStatus, it)
                    }
                    binding.phoneLocationAccuracy.text = state.coordinate?.let {
                        "±${it.accuracyMeters.toInt()} m"
                    } ?: "—"
                    binding.locationSyncStatus.text = if (state.coordinate == null) {
                        if (state.hasLocationPermission) {
                            getString(R.string.location_pending)
                        } else {
                            getString(R.string.location_permission_needed)
                        }
                    } else {
                        "Son senkronizasyon: ${state.telemetry.secondsSinceUpdate} sn önce"
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private fun badgeBackground(state: String): Int = when (state) {
        "Kritik" -> R.drawable.bg_badge_critical
        "Uyarı" -> R.drawable.bg_badge_warning
        else -> R.drawable.bg_badge_safe
    }

    private fun badgeColor(state: String): Int = when (state) {
        "Kritik" -> R.color.critical
        "Uyarı" -> R.color.warning
        else -> R.color.safe
    }

    private fun bindMotorStatus(statusView: android.widget.TextView, active: Boolean) {
        val status = if (active) "Açık" else "Kapalı"
        statusView.text = status
        statusView.setBackgroundResource(
            if (active) R.drawable.bg_badge_warning else R.drawable.bg_badge_safe
        )
        statusView.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (active) R.color.warning else R.color.safe
            )
        )
    }
}
