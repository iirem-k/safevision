package com.example.safevision

import com.example.safevision.camera.GroundLumaEdgeDetector
import com.example.safevision.data.GroundCameraCue
import com.example.safevision.data.GroundCameraState
import com.example.safevision.data.GroundCameraStatus
import com.example.safevision.data.GroundValidationLevel
import com.example.safevision.data.GroundValidationRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroundValidationRulesTest {
    @Test
    fun tofOnlyHazardRemainsAnUnverifiedWarning() {
        val result = GroundValidationRules.evaluate(
            "possible_drop",
            calibrated = true,
            camera = GroundCameraState()
        )

        assertEquals(GroundValidationLevel.UNVERIFIED, result.level)
        assertFalse(result.isConfirmed)
    }

    @Test
    fun matchingCameraCueConfirmsDropAndRiseButMismatchedCueDoesNot() {
        val activeCamera = GroundCameraState(
            enabled = true,
            status = GroundCameraStatus.ACTIVE,
            cue = GroundCameraCue.DROP_EDGE,
            cueAtNanos = System.nanoTime()
        )
        val drop = GroundValidationRules.evaluate("possible_drop", true, activeCamera)
        val rise = GroundValidationRules.evaluate(
            "possible_rise",
            true,
            activeCamera.copy(cue = GroundCameraCue.RISE_EDGE)
        )
        val mismatch = GroundValidationRules.evaluate(
            "possible_rise",
            true,
            activeCamera
        )
        val staleCue = GroundValidationRules.evaluate(
            "possible_drop",
            true,
            activeCamera.copy(cueAtNanos = System.nanoTime() - 2_000_000_000L)
        )

        assertEquals(GroundValidationLevel.CONFIRMED, drop.level)
        assertEquals(GroundValidationLevel.CONFIRMED, rise.level)
        assertTrue(drop.isConfirmed)
        assertTrue(rise.isConfirmed)
        assertEquals(GroundValidationLevel.UNVERIFIED, mismatch.level)
        assertFalse(mismatch.isConfirmed)
        assertEquals(GroundValidationLevel.UNVERIFIED, staleCue.level)
        assertFalse(staleCue.isConfirmed)
    }

    @Test
    fun calibrationFailureSuppressesCameraAndTofAlarmConfirmation() {
        val result = GroundValidationRules.evaluate(
            "possible_drop",
            calibrated = false,
            camera = GroundCameraState(
                enabled = true,
                status = GroundCameraStatus.ACTIVE,
                cue = GroundCameraCue.DROP_EDGE
            )
        )

        assertEquals(GroundValidationLevel.CALIBRATING, result.level)
        assertFalse(result.isConfirmed)
    }

    @Test
    fun lowerFrameHorizontalBrightnessTransitionProvidesDirectionalCue() {
        val brightAbove = IntArray(64 * 48) { index ->
            if (index / 64 < 32) 220 else 40
        }
        val brightBelow = IntArray(64 * 48) { index ->
            if (index / 64 < 32) 40 else 220
        }

        assertEquals(
            GroundCameraCue.DROP_EDGE,
            GroundLumaEdgeDetector.detect(brightAbove, width = 64, height = 48)
        )
        assertEquals(
            GroundCameraCue.RISE_EDGE,
            GroundLumaEdgeDetector.detect(brightBelow, width = 64, height = 48)
        )
        assertEquals(
            GroundCameraCue.NONE,
            GroundLumaEdgeDetector.detect(IntArray(64 * 48) { 120 }, width = 64, height = 48)
        )
    }
}
