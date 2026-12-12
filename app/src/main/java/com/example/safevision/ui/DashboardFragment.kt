package com.example.safevision.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.util.Size
import android.view.View
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.example.safevision.R
import com.example.safevision.camera.GroundCameraAnalyzer
import com.example.safevision.data.GroundCameraCue
import com.example.safevision.data.GroundCameraState
import com.example.safevision.data.GroundCameraStatus
import com.example.safevision.data.GroundValidationLevel
import com.example.safevision.data.ObstacleReading
import com.example.safevision.data.SosEvent
import com.example.safevision.data.SosStatus
import com.example.safevision.databinding.FragmentDashboardBinding
import com.example.safevision.location.PhoneCoordinate
import kotlinx.coroutines.launch
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class DashboardFragment : Fragment(R.layout.fragment_dashboard) {
    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = requireNotNull(_binding)
    private lateinit var viewModel: AppViewModel
    @Volatile
    private var cameraOptedIn = false
    @Volatile
    private var cameraAnalysisActive = false
    private var cameraProvider: ProcessCameraProvider? = null
    private var cameraExecutor: ExecutorService? = null

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            viewModel.setLocationPermissionGranted(results.values.any { it } && hasLocationPermission())
        }

    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted && cameraOptedIn) {
                startGroundCamera()
            } else {
                cameraOptedIn = false
                saveCameraPreference(false)
                viewModel.setGroundCameraState(
                    GroundCameraState(status = GroundCameraStatus.PERMISSION_REQUIRED)
                )
                Log.i(TAG, "Camera permission denied; using ToF telemetry only")
                renderCameraControls()
            }
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentDashboardBinding.bind(view)
        viewModel = ViewModelProvider(requireActivity())[AppViewModel::class.java]
        cameraOptedIn = cameraPreferences().getBoolean(PREF_CAMERA_ENABLED, false)

        SafeVisionImages.load(requireContext(), binding.safeStatusIcon, "ic_status_safe.svg")
        SafeVisionImages.load(requireContext(), binding.locationStatusIcon, "ic_status_teal.svg")
        SafeVisionImages.load(requireContext(), binding.locationMarker, "ic_location_marker.svg")

        binding.testButton.setOnClickListener { viewModel.toggleTestScenario() }
        binding.logoutButton.setOnClickListener {
            viewModel.signOut()
            findNavController().navigate(R.id.action_dashboard_to_login)
        }
        binding.sosActionButton.setOnClickListener { viewModel.advanceSos() }
        binding.openMapsButton.setOnClickListener { openCurrentLocation() }
        binding.groundCameraToggle.setOnClickListener { toggleGroundCamera() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.dashboardState.collect(::render)
            }
        }
        renderCameraControls()
        if (cameraOptedIn) {
            if (!hasCameraHardware()) {
                cameraOptedIn = false
                saveCameraPreference(false)
                viewModel.setGroundCameraState(
                    GroundCameraState(status = GroundCameraStatus.UNAVAILABLE)
                )
                Log.w(TAG, "No camera hardware; using ToF telemetry only")
            } else if (hasCameraPermission()) {
                startGroundCamera()
            } else {
                cameraOptedIn = false
                saveCameraPreference(false)
                viewModel.setGroundCameraState(
                    GroundCameraState(status = GroundCameraStatus.PERMISSION_REQUIRED)
                )
            }
        }
        renderCameraControls()
        requestLocationIfNeeded()
    }

    private fun requestLocationIfNeeded() {
        if (!hasLocationPermission()) {
            locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        } else {
            viewModel.setLocationPermissionGranted(true)
        }
    }

    private fun hasLocationPermission(): Boolean = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun render(state: DashboardUiState) {
        val telemetry = state.telemetry
        val activeSos = telemetry.sosStatus?.isActive == true

        binding.accountEmail.text = state.userEmail
        binding.deviceId.text = telemetry.deviceId
        binding.lastUpdateMetric.metricValue.text = "${telemetry.secondsSinceUpdate} sn önce"
        binding.batteryMetric.metricValue.text = telemetry.batteryStatus ?: "%${telemetry.batteryPercent}"
        binding.wifiMetric.metricValue.text = "${telemetry.wifiDbm} dBm"

        // Sensör barlarını gerçek verilere göre bağlıyoruz
        bindDistance(binding.leftDistance, binding.leftDistanceFill, binding.leftDistanceValue, telemetry.obstacles[0])
        bindDistance(binding.frontDistance, binding.frontDistanceFill, binding.frontDistanceValue, telemetry.obstacles[1])
        bindDistance(binding.rightDistance, binding.rightDistanceFill, binding.rightDistanceValue, telemetry.obstacles[2])

        binding.deviceStatusLabel.text = if (activeSos) "SOS gönderildi" else "Çevrimiçi"
        binding.deviceStatusBadge.setBackgroundResource(if (activeSos) R.drawable.bg_badge_critical else R.drawable.bg_badge_safe)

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
        binding.groundCameraPreview.isVisible =
            state.groundCamera.enabled && state.groundCamera.status == GroundCameraStatus.ACTIVE
        val alert = when (state.groundValidation.level) {
            GroundValidationLevel.CONFIRMED ->
                R.string.ground_alert_confirmed to R.drawable.bg_badge_critical
            GroundValidationLevel.UNVERIFIED ->
                R.string.ground_alert_unverified to R.drawable.bg_badge_warning
            GroundValidationLevel.CALIBRATING ->
                R.string.ground_alert_calibrating to R.drawable.bg_badge_warning
            GroundValidationLevel.NORMAL ->
                R.string.no_active_alerts to R.drawable.bg_badge_safe
            GroundValidationLevel.UNKNOWN ->
                R.string.ground_alert_unknown to R.drawable.bg_badge_teal
        }
        binding.activeAlertStatus.text = getString(alert.first)
        binding.activeAlertStatus.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                when (state.groundValidation.level) {
                    GroundValidationLevel.CONFIRMED -> R.color.critical
                    GroundValidationLevel.UNVERIFIED,
                    GroundValidationLevel.CALIBRATING -> R.color.warning
                    GroundValidationLevel.NORMAL -> R.color.safe
                    GroundValidationLevel.UNKNOWN -> R.color.teal
                }
            )
        )
        binding.activeAlertBadge.setBackgroundResource(alert.second)
        renderCameraControls()

        renderLocation(state.coordinate, state.hasLocationPermission, state.locationUnavailable)
    }

    private fun toggleGroundCamera() {
        if (cameraOptedIn) {
            cameraOptedIn = false
            saveCameraPreference(false)
            stopGroundCamera()
            viewModel.setGroundCameraState(GroundCameraState())
            Log.i(TAG, "Ground camera confirmation disabled; using ToF telemetry only")
            renderCameraControls()
            return
        }

        if (!hasCameraHardware()) {
            viewModel.setGroundCameraState(
                GroundCameraState(status = GroundCameraStatus.UNAVAILABLE)
            )
            Log.w(TAG, "No camera hardware; using ToF telemetry only")
            renderCameraControls()
            return
        }

        cameraOptedIn = true
        saveCameraPreference(true)
        if (hasCameraPermission()) {
            startGroundCamera()
        } else {
            viewModel.setGroundCameraState(
                GroundCameraState(status = GroundCameraStatus.PERMISSION_REQUIRED)
            )
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
        renderCameraControls()
    }

    private fun startGroundCamera() {
        if (_binding == null || !cameraOptedIn) return
        viewModel.setGroundCameraState(
            GroundCameraState(status = GroundCameraStatus.STARTING)
        )
        val providerFuture = try {
            ProcessCameraProvider.getInstance(requireContext())
        } catch (error: RuntimeException) {
            cameraUnavailable(error)
            return
        }
        providerFuture.addListener({
            if (_binding == null || !cameraOptedIn) return@addListener
            try {
                val provider = providerFuture.get()
                val cameraPreview = Preview.Builder().build().also {
                    it.setSurfaceProvider(binding.groundCameraPreview.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                ResolutionStrategy(
                                    Size(640, 480),
                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                                )
                            )
                            .build()
                    )
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                val executor = Executors.newSingleThreadExecutor()
                cameraExecutor = executor
                analysis.setAnalyzer(executor, GroundCameraAnalyzer { cue ->
                    if (cameraAnalysisActive) {
                        viewModel.setGroundCameraState(
                            GroundCameraState(
                                enabled = true,
                                status = GroundCameraStatus.ACTIVE,
                                cue = cue,
                                cueAtNanos = System.nanoTime()
                            )
                        )
                    }
                })
                provider.unbindAll()
                cameraProvider = provider
                provider.bindToLifecycle(
                    viewLifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    cameraPreview,
                    analysis
                )
                cameraAnalysisActive = true
                viewModel.setGroundCameraState(
                    GroundCameraState(
                        enabled = true,
                        status = GroundCameraStatus.ACTIVE,
                        cue = GroundCameraCue.NONE
                    )
                )
                binding.groundCameraPreview.isVisible = true
                Log.i(TAG, "Ground camera analysis started at a throttled 3 fps")
            } catch (error: ExecutionException) {
                cameraUnavailable(error)
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
                cameraUnavailable(error)
            } catch (error: RuntimeException) {
                cameraUnavailable(error)
            }
        }, ContextCompat.getMainExecutor(requireContext()))
    }

    private fun cameraUnavailable(error: Exception) {
        Log.w(TAG, "Unable to start ground camera; falling back to ToF", error)
        cameraOptedIn = false
        saveCameraPreference(false)
        stopGroundCamera()
        viewModel.setGroundCameraState(
            GroundCameraState(status = GroundCameraStatus.UNAVAILABLE)
        )
        if (_binding != null) renderCameraControls()
    }

    private fun stopGroundCamera() {
        cameraAnalysisActive = false
        cameraProvider?.unbindAll()
        cameraProvider = null
        cameraExecutor?.shutdown()
        cameraExecutor = null
        _binding?.groundCameraPreview?.isVisible = false
    }

    private fun renderCameraControls() {
        _binding?.groundCameraToggle?.text = getString(
            if (cameraOptedIn) R.string.camera_disable else R.string.camera_enable
        )
    }

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasCameraHardware(): Boolean =
        requireContext().packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

    private fun cameraPreferences() =
        requireContext().getSharedPreferences(PREFS_CAMERA, android.content.Context.MODE_PRIVATE)

    private fun saveCameraPreference(enabled: Boolean) {
        cameraPreferences().edit().putBoolean(PREF_CAMERA_ENABLED, enabled).apply()
    }

    private fun bindDistance(name: TextView, fill: View, value: TextView, obstacle: ObstacleReading) {
        name.text = obstacle.direction
        val distance = obstacle.distanceCm
        value.text = distance?.let { "$it cm · ${obstacle.state}" } ?: "— · ${obstacle.state}"

        val color = when (obstacle.state) {
            "Kritik" -> R.color.critical
            "Uyarı" -> R.color.warning
            else -> R.color.safe
        }
        value.setTextColor(ContextCompat.getColor(requireContext(), color))

        // Yanıltıcı veriyi önlemek için bar genişliğini dinamik yapıyoruz
        if (distance == null) {
            fill.visibility = View.INVISIBLE
        } else {
            fill.visibility = View.VISIBLE
            fill.setBackgroundResource(when (obstacle.state) {
                "Kritik" -> R.drawable.bg_progress_critical
                "Uyarı" -> R.drawable.bg_progress_warning
                else -> R.drawable.bg_progress_safe
            })

            // Maksimum 200cm üzerinden genişlik hesaplama (Örnek: 40cm -> %20 doluluk)
            val maxWidth = 155 // dp
            val calculatedWidth = (distance.coerceAtMost(200) / 200f * maxWidth).toInt()
            fill.layoutParams = fill.layoutParams.apply {
                width = (calculatedWidth * resources.displayMetrics.density).toInt()
            }
        }
    }

    private fun renderLocation(coordinate: PhoneCoordinate?, hasPermission: Boolean, unavailable: Boolean) {
        binding.locationStatus.text = if (coordinate != null) "Telefon konumu aktif" else if (!hasPermission) "İzin bekleniyor" else "Konum alınamıyor"
        binding.locationCoordinates.text = coordinate?.let { "${it.latitude}, ${it.longitude}" } ?: "—"
    }

    private fun openCurrentLocation() {
        SafeLocationMap.open(this, viewModel.dashboardState.value.coordinate)
    }

    override fun onDestroyView() {
        stopGroundCamera()
        if (::viewModel.isInitialized) viewModel.setGroundCameraState(GroundCameraState())
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val TAG = "GroundCamera"
        const val PREFS_CAMERA = "ground_camera_preferences"
        const val PREF_CAMERA_ENABLED = "enabled"
    }
}
