package com.example.safevision.ui

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.safevision.R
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
