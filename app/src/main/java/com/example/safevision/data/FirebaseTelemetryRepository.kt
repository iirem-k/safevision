package com.example.safevision.data

import android.util.Log
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseException
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object FirebaseTelemetryPaths {
    const val DEVICES = "devices"
    const val TELEMETRY = "telemetry"
    const val SOS = "sos"
    const val DEFAULT_DEVICE_ID = "SV-001"

    fun telemetry(deviceId: String): String = "$DEVICES/$deviceId/$TELEMETRY"
    fun sos(deviceId: String): String = "$DEVICES/$deviceId/$SOS"
}

internal object FirebaseTelemetryMapper {
    private val defaults = TelemetrySnapshot()

    fun map(value: Any?, deviceId: String): TelemetrySnapshot {
        val telemetry = value.asMap()
        val distance = telemetry.child("distance")
        val ground = telemetry.child("ground")
        val acceleration = telemetry.child("acceleration")
        val motors = telemetry.child("motors")
        val battery = telemetry.child("battery")
        val gps = telemetry.child("gps")
        val sos = telemetry.child("sos")
        val sampleAgeMs = telemetry.long("sample_age_ms")?.coerceAtLeast(0L)

        return TelemetrySnapshot(
            deviceId = deviceId,
            batteryStatus = battery.string("status"),
            wifiDbm = telemetry.int("wifi_rssi") ?: defaults.wifiDbm,
            secondsSinceUpdate = sampleAgeMs?.div(1_000L)
                ?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt()
                ?: defaults.secondsSinceUpdate,
            sampleAgeMs = sampleAgeMs,
            updatedAt = telemetry.stringValue("updated_at"),
            obstacles = listOf(
                ObstacleReading(
                    direction = "Sol",
                    distanceCm = distance.int("left_cm")?.coerceAtLeast(0),
                    state = distance.status("left_status", defaults.obstacles[0].state)
                ),
                ObstacleReading(
                    direction = "Ön",
                    distanceCm = null,
                    state = distance.status("front_status", defaults.obstacles[1].state)
                ),
                ObstacleReading(
                    direction = "Sağ",
                    distanceCm = null,
                    state = distance.status("right_status", defaults.obstacles[2].state)
                )
            ),
            groundDistanceCm = ground.int("distance_cm")?.coerceAtLeast(0),
            groundCalibrated = ground.boolean("calibrated"),
            groundStatus = ground.string("status")?.let(::normalizeStatus),
            leftMotorActive = motors.boolean("left"),
            rightMotorActive = motors.boolean("right"),
            gpsValid = gps.boolean("valid"),
            gpsReceivedChars = gps.int("received_chars")?.coerceAtLeast(0),
            sosAvailable = sos.boolean("available"),
            accelerometerX = acceleration.axis("x", defaults.accelerometerX),
            accelerometerY = acceleration.axis("y", defaults.accelerometerY),
            accelerometerZ = acceleration.axis("z", defaults.accelerometerZ)
        )
    }

    private fun Any?.asMap(): Map<*, *> = this as? Map<*, *> ?: emptyMap<Any, Any>()

    private fun Map<*, *>.child(key: String): Map<*, *> =
        this[key].asMap()

    private fun Map<*, *>.stringValue(key: String): String? =
        when (val value = this[key]) {
            is String -> value
            is Number -> value.toString()
            else -> null
        }

    private fun Map<*, *>.string(key: String): String? =
        stringValue(key)

    private fun Map<*, *>.long(key: String): Long? =
        when (val value = this[key]) {
            is Number -> value.toLong()
            is String -> value.toLongOrNull()
            else -> null
        }

    private fun Map<*, *>.int(key: String): Int? =
        long(key)?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()

    private fun Map<*, *>.boolean(key: String): Boolean? =
        when (val value = this[key]) {
            is Boolean -> value
            is Number -> value.toInt().let { if (it == 0) false else if (it == 1) true else null }
            is String -> when (value.trim().lowercase()) {
                "true", "1", "on", "active", "valid", "available" -> true
                "false", "0", "off", "inactive", "invalid", "unavailable" -> false
                else -> null
            }
            else -> null
        }

    private fun Map<*, *>.status(key: String, default: String): String =
        string(key)?.let(::normalizeStatus) ?: default

    private fun normalizeStatus(value: String): String = when (value.trim().lowercase()) {
        "safe", "ok", "normal", "güvenli" -> "Güvenli"
        "warning", "warn", "uyarı" -> "Uyarı"
        "critical", "danger", "kritik" -> "Kritik"
        else -> value
    }

    private fun Map<*, *>.axis(key: String, default: String): String =
        stringValue(key)?.let { value ->
            if (value.endsWith("g", ignoreCase = true)) value else "${value}g"
        } ?: default
}

internal object FirebaseSosEventMapper {
    fun toDatabaseValue(event: SosEvent): Map<String, Any?> {
        val hasValidLocation = event.lat?.isFinite() == true &&
            event.lat in -90.0..90.0 &&
            event.lng?.isFinite() == true &&
            event.lng in -180.0..180.0 &&
            event.accuracyM?.isFinite() == true &&
            event.accuracyM >= 0f

        return mapOf(
            "lat" to event.lat.takeIf { hasValidLocation },
            "lng" to event.lng.takeIf { hasValidLocation },
            "accuracy_m" to event.accuracyM.takeIf { hasValidLocation },
            "source" to event.source,
            "reason" to event.reason,
            "triggered_at" to event.triggeredAt,
            "updated_at" to event.updatedAt
        )
    }

    fun map(value: Any?): SosEvent? {
        val event = value as? Map<*, *> ?: return null
        if (event.isEmpty()) return null

        val lat = event.double("lat")?.takeIf { it in -90.0..90.0 }
        val lng = event.double("lng")?.takeIf { it in -180.0..180.0 }
        val accuracy = event.double("accuracy_m")
            ?.takeIf { it <= Float.MAX_VALUE && it >= 0f }?.toFloat()
        val triggeredAt = event.string("triggered_at")
            ?: event.string("updated_at")
            ?: return null

        return SosEvent(
            lat = lat,
            lng = lng,
            accuracyM = accuracy,
            source = event.string("source") ?: "phone_fused",
            reason = event.string("reason") ?: "emergency",
            triggeredAt = triggeredAt,
            updatedAt = event.string("updated_at") ?: triggeredAt,
            writeState = SosWriteState.SAVED
        )
    }

    private fun Map<*, *>.double(key: String): Double? =
        when (val value = this[key]) {
            is Number -> value.toDouble().takeIf(Double::isFinite)
            is String -> value.toDoubleOrNull()?.takeIf(Double::isFinite)
            else -> null
        }

    private fun Map<*, *>.string(key: String): String? =
        this[key] as? String
}

class FirebaseTelemetryRepository(
    private val deviceId: String = FirebaseTelemetryPaths.DEFAULT_DEVICE_ID
) : TelemetryRepository, AutoCloseable {
    private val _telemetry = MutableStateFlow(TelemetrySnapshot(deviceId = deviceId))
    override val telemetry: StateFlow<TelemetrySnapshot> = _telemetry.asStateFlow()
    private val _latestSosEvent = MutableStateFlow<SosEvent?>(null)
    override val latestSosEvent: StateFlow<SosEvent?> = _latestSosEvent.asStateFlow()

    private val reference: DatabaseReference? = try {
        FirebaseDatabase.getInstance().getReference(FirebaseTelemetryPaths.telemetry(deviceId))
    } catch (error: IllegalStateException) {
        Log.e(TAG, "Firebase is not initialized; using safe telemetry defaults", error)
        null
    } catch (error: DatabaseException) {
        Log.e(TAG, "Firebase telemetry is unavailable; using safe defaults", error)
        null
    }

    private val listener = object : ValueEventListener {
        override fun onDataChange(snapshot: DataSnapshot) {
            try {
                _telemetry.value = FirebaseTelemetryMapper.map(snapshot.value, deviceId)
            } catch (error: DatabaseException) {
                Log.e(TAG, "Unable to parse Firebase telemetry; using safe defaults", error)
                _telemetry.value = TelemetrySnapshot(deviceId = deviceId)
            }
        }

        override fun onCancelled(error: DatabaseError) {
            Log.e(TAG, "Firebase telemetry read was cancelled", error.toException())
            _telemetry.value = TelemetrySnapshot(deviceId = deviceId)
        }
    }

    private val sosReference: DatabaseReference? = try {
        FirebaseDatabase.getInstance().getReference(FirebaseTelemetryPaths.sos(deviceId))
    } catch (error: IllegalStateException) {
        Log.e(TAG, "Firebase SOS storage is unavailable", error)
        null
    } catch (error: DatabaseException) {
        Log.e(TAG, "Unable to initialize Firebase SOS storage", error)
        null
    }

    private val sosListener = object : ValueEventListener {
        override fun onDataChange(snapshot: DataSnapshot) {
            try {
                _latestSosEvent.value = FirebaseSosEventMapper.map(snapshot.value)
            } catch (error: DatabaseException) {
                Log.e(TAG, "Unable to parse the Firebase SOS event", error)
                _latestSosEvent.value = null
            }
        }

        override fun onCancelled(error: DatabaseError) {
            Log.e(TAG, "Firebase SOS event read was cancelled", error.toException())
        }
    }

    init {
        reference?.let {
            try {
                it.addValueEventListener(listener)
            } catch (error: DatabaseException) {
                Log.e(TAG, "Unable to listen for Firebase telemetry", error)
                _telemetry.value = TelemetrySnapshot(deviceId = deviceId)
            }
        }
        sosReference?.let {
            try {
                it.addValueEventListener(sosListener)
            } catch (error: DatabaseException) {
                Log.e(TAG, "Unable to listen for Firebase SOS events", error)
            }
        }
    }

    override fun toggleTestScenario() {
        val current = _telemetry.value
        val activateSos = current.sosStatus?.isActive != true
        _telemetry.value = current.copy(
            obstacles = if (activateSos) {
                listOf(
                    ObstacleReading("Sol", 28, "Kritik"),
                    current.obstacles[1],
                    current.obstacles[2]
                )
            } else {
                TelemetrySnapshot().obstacles
            },
            sosStatus = if (activateSos) SosStatus.NEW else null
        )
    }

    override fun advanceSos() {
        val status = _telemetry.value.sosStatus ?: return
        val nextStatus = status.next()
        _telemetry.value = _telemetry.value.copy(
            obstacles = if (nextStatus == SosStatus.CLOSED) {
                TelemetrySnapshot().obstacles
            } else {
                _telemetry.value.obstacles
            },
            sosStatus = nextStatus
        )
    }

    override fun beginSos() {
        _telemetry.value = _telemetry.value.copy(sosStatus = SosStatus.NEW)
    }

    override fun recordSosEvent(event: SosEvent) {
        val pendingEvent = event.copy(writeState = SosWriteState.PENDING)
        _latestSosEvent.value = pendingEvent
        val reference = sosReference
        if (reference == null) {
            Log.e(TAG, "SOS event could not be saved because Firebase is unavailable")
            updateSosWriteState(pendingEvent, SosWriteState.FAILED)
            return
        }
        try {
            reference.updateChildren(FirebaseSosEventMapper.toDatabaseValue(pendingEvent))
                .addOnSuccessListener {
                    updateSosWriteState(pendingEvent, SosWriteState.SAVED)
                    Log.i(
                        TAG,
                        "Saved SOS event to ${FirebaseTelemetryPaths.sos(deviceId)}; " +
                            "locationIncluded=${pendingEvent.lat != null && pendingEvent.lng != null}"
                    )
                }
                .addOnFailureListener { error ->
                    updateSosWriteState(pendingEvent, SosWriteState.FAILED)
                    Log.e(TAG, "Unable to save the Firebase SOS event", error)
                }
        } catch (error: DatabaseException) {
            updateSosWriteState(pendingEvent, SosWriteState.FAILED)
            Log.e(TAG, "Unable to save the Firebase SOS event", error)
        } catch (error: IllegalArgumentException) {
            updateSosWriteState(pendingEvent, SosWriteState.FAILED)
            Log.e(TAG, "Invalid SOS event data; event was not saved", error)
        }
    }

    private fun updateSosWriteState(event: SosEvent, state: SosWriteState) {
        val current = _latestSosEvent.value ?: return
        if (current.triggeredAt == event.triggeredAt && current.updatedAt == event.updatedAt) {
            _latestSosEvent.value = current.copy(writeState = state)
        }
    }

    override fun close() {
        reference?.removeEventListener(listener)
        sosReference?.removeEventListener(sosListener)
    }

    private companion object {
        const val TAG = "FirebaseTelemetryRepo"
    }
}
