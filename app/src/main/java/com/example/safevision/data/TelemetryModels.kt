package com.example.safevision.data

data class ObstacleReading(
    val direction: String,
    val distanceCm: Int?,
    val state: String
)

enum class SosStatus(val stepIndex: Int, val title: String, val isActive: Boolean = true) {
    NEW(0, "Yeni"),
    SEEN(1, "Görüldü"),
    CONTACTED(2, "İletişim kuruldu"),
    CLOSED(3, "Kapatıldı", isActive = false);

    fun next(): SosStatus = when (this) {
        NEW -> SEEN
        SEEN -> CONTACTED
        CONTACTED -> CLOSED
        CLOSED -> CLOSED
    }

    val nextAction: String
        get() = when (this) {
            NEW -> "Görüldü olarak işaretle"
            SEEN -> "İletişim kuruldu olarak işaretle"
            CONTACTED -> "Alarmı kapat"
            CLOSED -> "Alarm kapatıldı"
        }
}

data class TelemetrySnapshot(
    val deviceId: String = "SV-001",
    val batteryPercent: Int = 0,
    val batteryStatus: String? = null,
    val wifiDbm: Int = 0,
    val secondsSinceUpdate: Int = 0,
    val sampleAgeMs: Long? = null,
    val updatedAt: String? = null,
    val obstacles: List<ObstacleReading> = listOf(
        ObstacleReading("Sol", null, "Bilinmiyor"),
        ObstacleReading("Ön", null, "Bilinmiyor"),
        ObstacleReading("Sağ", null, "Bilinmiyor")
    ),
    val groundDistanceCm: Int? = null,
    val groundCalibrated: Boolean? = null,
    val groundStatus: String? = null,
    val leftMotorActive: Boolean? = null,
    val rightMotorActive: Boolean? = null,
    val gpsValid: Boolean? = null,
    val gpsReceivedChars: Int? = null,
    val sosAvailable: Boolean? = null,
    val sosStatus: SosStatus? = null,
    val accelerometerX: String = "0.0g",
    val accelerometerY: String = "0.0g",
    val accelerometerZ: String = "0.0g"
)

enum class GroundCameraCue {
    NONE,
    DROP_EDGE,
    RISE_EDGE
}

enum class GroundCameraStatus {
    OFF,
    PERMISSION_REQUIRED,
    STARTING,
    ACTIVE,
    UNAVAILABLE
}

data class GroundCameraState(
    val enabled: Boolean = false,
    val status: GroundCameraStatus = GroundCameraStatus.OFF,
    val cue: GroundCameraCue = GroundCameraCue.NONE,
    val cueAtNanos: Long = 0L
)

enum class GroundValidationLevel {
    NORMAL,
    UNVERIFIED,
    CONFIRMED,
    CALIBRATING,
    UNKNOWN
}

data class GroundValidation(
    val level: GroundValidationLevel,
    val label: String,
    val isConfirmed: Boolean = false
)

object GroundValidationRules {
    fun evaluate(
        sensorStatus: String?,
        calibrated: Boolean?,
        camera: GroundCameraState
    ): GroundValidation {
        val status = sensorStatus?.trim()?.lowercase()
        if (calibrated == false || status == "calibrating") {
            return GroundValidation(
                GroundValidationLevel.CALIBRATING,
                "Kalibrasyon/ölçüm kararsız · alarm doğrulanmıyor"
            )
        }
        if (status == "normal") {
            return GroundValidation(GroundValidationLevel.NORMAL, "Zemin normal")
        }

        val expectedCue = when (status) {
            "possible_drop" -> GroundCameraCue.DROP_EDGE
            "possible_rise" -> GroundCameraCue.RISE_EDGE
            else -> null
        } ?: return GroundValidation(
            GroundValidationLevel.UNKNOWN,
            "Zemin durumu bilinmiyor"
        )

        val hazard = if (status == "possible_drop") "Olası çukur" else "Olası basamak"
        val cueAgeNanos = System.nanoTime() - camera.cueAtNanos
        val cameraCueIsFresh = camera.cueAtNanos > 0L && cueAgeNanos in 0..CAMERA_CUE_FRESHNESS_NANOS
        if (
            camera.enabled &&
            camera.status == GroundCameraStatus.ACTIVE &&
            camera.cue == expectedCue &&
            cameraCueIsFresh
        ) {
            val confirmedHazard = if (status == "possible_drop") "Çukur" else "Basamak"
            return GroundValidation(
                GroundValidationLevel.CONFIRMED,
                "$confirmedHazard doğrulandı · Kamera + ToF",
                isConfirmed = true
            )
        }

        val qualifier = if (camera.enabled && camera.status == GroundCameraStatus.ACTIVE) {
            "Kamera teyidi yok"
        } else {
            "Yalnızca ToF"
        }
        return GroundValidation(
            GroundValidationLevel.UNVERIFIED,
            "$hazard · $qualifier, doğrulanmadı"
        )
    }

    private const val CAMERA_CUE_FRESHNESS_NANOS = 1_500_000_000L
}

data class SosEvent(
    val lat: Double? = null,
    val lng: Double? = null,
    val accuracyM: Float? = null,
    val source: String = "phone_fused",
    val reason: String,
    val triggeredAt: String,
    val updatedAt: String = triggeredAt,
    val writeState: SosWriteState = SosWriteState.LOCAL
)

enum class SosWriteState {
    LOCAL,
    PENDING,
    SAVED,
    FAILED
}

object SosReasons {
    const val EMERGENCY = "emergency"
    const val GROUND_PIT = "ground_pit"
    const val GROUND_RISE = "ground_rise"
}

internal object SosTriggerRules {
    fun isGroundPitAlert(status: String?): Boolean = when (status?.trim()?.lowercase()) {
        "pit", "pit detected", "pit_detected", "ground_pit",
        "hole", "hole detected", "hole_detected", "cliff", "drop",
        "unsafe", "danger", "critical", "kritik", "çukur" -> true
        else -> false
    }
}

interface TelemetryRepository {
    val telemetry: kotlinx.coroutines.flow.StateFlow<TelemetrySnapshot>
    val latestSosEvent: kotlinx.coroutines.flow.StateFlow<SosEvent?>
    fun toggleTestScenario()
    fun beginSos()
    fun advanceSos()
    fun recordSosEvent(event: SosEvent)
    fun refreshAuthentication()
}
