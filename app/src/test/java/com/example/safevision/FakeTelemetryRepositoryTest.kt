package com.example.safevision

import com.example.safevision.data.FakeTelemetryRepository
import com.example.safevision.data.SosStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeTelemetryRepositoryTest {
    @Test
    fun testButtonTogglesBetweenNormalAndSosTelemetry() {
        val repository = FakeTelemetryRepository()

        assertNull(repository.telemetry.value.sosStatus)
        repository.toggleTestScenario()
        assertEquals(SosStatus.NEW, repository.telemetry.value.sosStatus)
        assertEquals(28, repository.telemetry.value.obstacles.first().distanceCm)

        repository.toggleTestScenario()
        assertNull(repository.telemetry.value.sosStatus)
        assertEquals(120, repository.telemetry.value.obstacles.first().distanceCm)
    }

    @Test
    fun sosProgressionCanBeClosedAndRestoresSafeReadings() {
        val repository = FakeTelemetryRepository()
        repository.toggleTestScenario()

        repository.advanceSos()
        assertEquals(SosStatus.SEEN, repository.telemetry.value.sosStatus)
        repository.advanceSos()
        assertEquals(SosStatus.CONTACTED, repository.telemetry.value.sosStatus)
        repository.advanceSos()

        assertEquals(SosStatus.CLOSED, repository.telemetry.value.sosStatus)
        assertFalse(repository.telemetry.value.sosStatus!!.isActive)
        assertTrue(repository.telemetry.value.obstacles.all { it.state != "Kritik" })
    }
}
