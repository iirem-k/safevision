package com.example.safevision

import com.example.safevision.data.FirebaseTelemetryMapper
import com.example.safevision.data.FirebaseTelemetryPaths
import com.example.safevision.data.TelemetrySnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseTelemetryMapperTest {
    @Test
    fun nullTelemetryRootUsesSafeSnapshotDefaults() {
        val telemetry = FirebaseTelemetryMapper.map(null, "SV-001")

        assertEquals("SV-001", telemetry.deviceId)
        assertEquals(3, telemetry.obstacles.size)
        assertEquals(TelemetrySnapshot().secondsSinceUpdate, telemetry.secondsSinceUpdate)
    }

    @Test
    fun mapsRealtimeDatabaseSchemaToTelemetryModel() {
        val telemetry = FirebaseTelemetryMapper.map(
            mapOf(
                "distance" to mapOf(
                    "left_cm" to 45,
                    "left_status" to "warning",
                    "front_status" to "critical",
                    "right_status" to "safe"
                ),
                "ground" to mapOf(
                    "distance_cm" to 12,
                    "calibrated" to true,
                    "status" to "safe"
                ),
                "acceleration" to mapOf("x" to 0.25, "y" to -0.98, "z" to "0.12g"),
                "motors" to mapOf("left" to true, "right" to "off"),
                "battery" to mapOf("status" to "good"),
                "gps" to mapOf("valid" to "true", "received_chars" to "128"),
                "sos" to mapOf("available" to false),
                "sample_age_ms" to 4_500L,
                "updated_at" to "2026-12-10T12:00:00Z",
                "wifi_rssi" to -61
            ),
            "SV-001"
        )

        assertEquals(45, telemetry.obstacles[0].distanceCm)
        assertEquals("Uyarı", telemetry.obstacles[0].state)
        assertEquals("Kritik", telemetry.obstacles[1].state)
        assertEquals("Güvenli", telemetry.obstacles[2].state)
        assertEquals(12, telemetry.groundDistanceCm)
        assertTrue(telemetry.groundCalibrated!!)
        assertEquals("normal", telemetry.groundStatus)
        assertNull(telemetry.obstacles[1].distanceCm)
        assertNull(telemetry.obstacles[2].distanceCm)
        assertEquals("0.25g", telemetry.accelerometerX)
        assertEquals("-0.98g", telemetry.accelerometerY)
        assertEquals("0.12g", telemetry.accelerometerZ)
        assertTrue(telemetry.leftMotorActive!!)
        assertFalse(telemetry.rightMotorActive!!)
        assertEquals("good", telemetry.batteryStatus)
        assertTrue(telemetry.gpsValid!!)
        assertEquals(128, telemetry.gpsReceivedChars)
        assertFalse(telemetry.sosAvailable!!)
        assertEquals(4_500L, telemetry.sampleAgeMs)
        assertEquals(4, telemetry.secondsSinceUpdate)
        assertEquals("2026-12-10T12:00:00Z", telemetry.updatedAt)
        assertEquals(-61, telemetry.wifiDbm)
        assertEquals("SV-001", telemetry.deviceId)
    }

    @Test
    fun malformedAndMissingFieldsUseNullableOrSafeDefaults() {
        val telemetry = FirebaseTelemetryMapper.map(
            mapOf(
                "distance" to mapOf("left_cm" to "not a distance", "front_status" to "unknown"),
                "ground" to mapOf("distance_cm" to -4, "calibrated" to "maybe"),
                "acceleration" to mapOf("x" to null),
                "motors" to mapOf("left" to "unknown"),
                "gps" to mapOf("received_chars" to -1),
                "sos" to mapOf("available" to "unknown"),
                "sample_age_ms" to -3,
                "wifi_rssi" to "not a number"
            ),
            "SV-002"
        )

        assertNull(telemetry.obstacles[0].distanceCm)
        assertEquals("unknown", telemetry.obstacles[1].state)
        assertEquals(0, telemetry.groundDistanceCm)
        assertNull(telemetry.groundCalibrated)
        assertNull(telemetry.leftMotorActive)
        assertNull(telemetry.gpsValid)
        assertEquals(0, telemetry.gpsReceivedChars)
        assertNull(telemetry.sosAvailable)
        assertEquals(0L, telemetry.sampleAgeMs)
        assertEquals(TelemetrySnapshot().wifiDbm, telemetry.wifiDbm)
        assertEquals("SV-002", telemetry.deviceId)
    }

    @Test
    fun deviceTelemetryPathIsBuiltFromTheRequestedDeviceId() {
        assertEquals("devices/SV-001/telemetry", FirebaseTelemetryPaths.telemetry("SV-001"))
    }

    @Test
    fun groundStatusVariantsRemainAvailableForHybridValidation() {
        val telemetry = FirebaseTelemetryMapper.map(
            mapOf(
                "ground" to mapOf(
                    "calibrated" to false,
                    "status" to "possible_rise"
                )
            ),
            "SV-001"
        )

        assertEquals("possible_rise", telemetry.groundStatus)
        assertFalse(telemetry.groundCalibrated!!)

        val calibrating = FirebaseTelemetryMapper.map(
            mapOf("ground" to mapOf("status" to "calibrating")),
            "SV-001"
        )
        assertEquals("calibrating", calibrating.groundStatus)
    }
}
