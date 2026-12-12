package com.example.safevision.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeTelemetryRepository : TelemetryRepository {
    private val _telemetry = MutableStateFlow(TelemetrySnapshot())
    override val telemetry: StateFlow<TelemetrySnapshot> = _telemetry.asStateFlow()
    private val _latestSosEvent = MutableStateFlow<SosEvent?>(null)
    override val latestSosEvent: StateFlow<SosEvent?> = _latestSosEvent.asStateFlow()
    private val normalObstacles = listOf(
        ObstacleReading("Sol", 120, "Güvenli"),
        ObstacleReading("Ön", 85, "Uyarı"),
        ObstacleReading("Sağ", 150, "Güvenli")
    )

    override fun toggleTestScenario() {
        val current = _telemetry.value
        val activateSos = current.sosStatus?.isActive != true
        _telemetry.value = current.copy(
            obstacles = if (activateSos) {
                listOf(
                    ObstacleReading("Sol", 28, "Kritik"),
                    ObstacleReading("Ön", 85, "Uyarı"),
                    ObstacleReading("Sağ", 150, "Güvenli")
                )
            } else {
                normalObstacles
            },
            sosStatus = if (activateSos) SosStatus.NEW else null
        )
    }

    override fun beginSos() {
        _telemetry.value = _telemetry.value.copy(sosStatus = SosStatus.NEW)
    }

    override fun advanceSos() {
        val status = _telemetry.value.sosStatus ?: return
        val nextStatus = status.next()
        _telemetry.value = _telemetry.value.copy(
            obstacles = if (nextStatus == SosStatus.CLOSED) normalObstacles else _telemetry.value.obstacles,
            sosStatus = nextStatus
        )
    }

    override fun recordSosEvent(event: SosEvent) {
        _latestSosEvent.value = event
    }

    override fun refreshAuthentication() = Unit
}
