package com.example.safevision.data

data class ObstacleReading(
    val direction: String,
    val distanceCm: Int,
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
    val deviceId: String = "BELT-01",
    val batteryPercent: Int = 82,
    val wifiDbm: Int = -52,
    val secondsSinceUpdate: Int = 2,
    val obstacles: List<ObstacleReading> = listOf(
        ObstacleReading("Sol", 120, "Güvenli"),
        ObstacleReading("Ön", 85, "Uyarı"),
        ObstacleReading("Sağ", 150, "Güvenli")
    ),
    val sosStatus: SosStatus? = null,
    val accelerometerX: String = "0.02g",
    val accelerometerY: String = "-0.98g",
    val accelerometerZ: String = "0.12g"
)

interface TelemetryRepository {
    val telemetry: kotlinx.coroutines.flow.StateFlow<TelemetrySnapshot>
    fun toggleTestScenario()
    fun advanceSos()
}
