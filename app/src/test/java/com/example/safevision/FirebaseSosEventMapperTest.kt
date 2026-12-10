package com.example.safevision

import com.example.safevision.data.FirebaseSosEventMapper
import com.example.safevision.data.FirebaseTelemetryPaths
import com.example.safevision.data.SosEvent
import com.example.safevision.data.SosWriteState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FirebaseSosEventMapperTest {
    @Test
    fun mapsSosLocationAndEventMetadata() {
        val event = FirebaseSosEventMapper.map(
            mapOf(
                "lat" to "37.7749",
                "lng" to -122.4194,
                "accuracy_m" to 8.5,
                "source" to "phone_fused",
                "reason" to "ground_pit",
                "triggered_at" to "2026-12-10T12:00:00Z",
                "updated_at" to "2026-12-10T12:00:01Z"
            )
        )

        assertEquals(37.7749, event?.lat)
        assertEquals(-122.4194, event?.lng)
        assertEquals(8.5f, event?.accuracyM)
        assertEquals("phone_fused", event?.source)
        assertEquals("ground_pit", event?.reason)
        assertEquals("2026-12-10T12:00:00Z", event?.triggeredAt)
        assertEquals("2026-12-10T12:00:01Z", event?.updatedAt)
        assertEquals(SosWriteState.SAVED, event?.writeState)
    }

    @Test
    fun malformedCoordinatesStayNullAndMissingTriggerTimeIsRejected() {
        val event = FirebaseSosEventMapper.map(
            mapOf(
                "lat" to 145.0,
                "lng" to -122.0,
                "accuracy_m" to -1.0,
                "updated_at" to "2026-12-10T12:00:00Z"
            )
        )

        assertNull(event?.lat)
        assertEquals(-122.0, event?.lng)
        assertNull(event?.accuracyM)
        assertEquals("emergency", event?.reason)
        assertNull(FirebaseSosEventMapper.map(mapOf("reason" to "emergency")))
    }

    @Test
    fun serializesExpectedFirebaseFieldsAndAllowsMissingCoordinates() {
        val event = SosEvent(
            reason = "emergency",
            triggeredAt = "2026-12-10T12:00:00Z"
        )
        val value = FirebaseSosEventMapper.toDatabaseValue(event)
        val locatedValue = FirebaseSosEventMapper.toDatabaseValue(
            event.copy(lat = 37.5, lng = -122.5, accuracyM = 6f)
        )

        assertEquals("devices/SV-001/sos", FirebaseTelemetryPaths.sos("SV-001"))
        assertNull(value["lat"])
        assertNull(value["lng"])
        assertNull(value["accuracy_m"])
        assertEquals("phone_fused", value["source"])
        assertEquals("emergency", value["reason"])
        assertEquals(event.triggeredAt, value["triggered_at"])
        assertEquals(event.updatedAt, value["updated_at"])
        assertEquals(37.5, locatedValue["lat"])
        assertEquals(-122.5, locatedValue["lng"])
        assertEquals(6f, locatedValue["accuracy_m"])
        val invalidValue = FirebaseSosEventMapper.toDatabaseValue(
            event.copy(lat = Double.NaN, lng = -122.5, accuracyM = 6f)
        )
        assertNull(invalidValue["lat"])
        assertNull(invalidValue["lng"])
        assertNull(invalidValue["accuracy_m"])
    }
}
