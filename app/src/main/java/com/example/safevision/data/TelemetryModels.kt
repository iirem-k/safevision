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
    val batteryPercent: Int = 82,
    val batteryStatus: String? = null,
    val wifiDbm: Int = -52,
    val secondsSinceUpdate: Int = 2,
    val sampleAgeMs: Long? = null,
    val updatedAt: String? = null,
    val obstacles: List<ObstacleReading> = listOf(
        ObstacleReading("Sol", 120, "Güvenli"),
        ObstacleReading("Ön", 85, "Uyarı"),
        ObstacleReading("Sağ", 150, "Güvenli")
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
    val accelerometerX: String = "0.02g",
    val accelerometerY: String = "-0.98g",
    val accelerometerZ: String = "0.12g"
)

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
}
