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
import com.example.safevision.data.SosEvent
import com.example.safevision.databinding.FragmentHistoryBinding
import kotlinx.coroutines.launch

class HistoryFragment : Fragment(R.layout.fragment_history) {
    private var _binding: FragmentHistoryBinding? = null
    private val binding get() = requireNotNull(_binding)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentHistoryBinding.bind(view)
        val viewModel = ViewModelProvider(requireActivity())[AppViewModel::class.java]
        binding.historyEventLocation.setOnClickListener {
            SafeLocationMap.open(
                this,
                SafeLocationMap.coordinate(viewModel.dashboardState.value.sosEvent),
                R.string.sos_location_unavailable
            )
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.dashboardState.collect { state ->
                    binding.historyGroundStatus.text = state.groundValidation.label
                    binding.historyGroundStatus.setTextColor(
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
                    binding.historyCameraStatus.text = getString(
                        when (state.groundCamera.status) {
                            GroundCameraStatus.OFF -> R.string.camera_off_tof_only
                            GroundCameraStatus.PERMISSION_REQUIRED -> R.string.camera_permission_required
                            GroundCameraStatus.STARTING -> R.string.camera_starting
                            GroundCameraStatus.ACTIVE -> R.string.camera_active
                            GroundCameraStatus.UNAVAILABLE -> R.string.camera_unavailable
                        }
                    )
                    renderEvent(state.sosEvent)
                }
            }
        }
    }

    private fun renderEvent(event: SosEvent?) {
        binding.historyEmptyCard.visibility = if (event == null) View.VISIBLE else View.GONE
        binding.historyEventCard.visibility = if (event == null) View.GONE else View.VISIBLE
        if (event == null) return

        binding.historyEventReason.text = "Neden: ${SafeLocationMap.formatReason(event.reason)}"
        binding.historyEventTime.text =
            "Tetiklenme zamanı: ${SafeLocationMap.formatTimestamp(event.triggeredAt)} · " +
                SafeLocationMap.formatWriteState(event.writeState)
        val coordinate = SafeLocationMap.coordinate(event)
        binding.historyEventLocation.text = coordinate?.let {
            "Telefon konumu: ${SafeLocationMap.formatCoordinate(it)} " +
                "(±${it.accuracyMeters.toInt()} m) · Haritada aç"
        } ?: getString(R.string.sos_location_unavailable)
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
