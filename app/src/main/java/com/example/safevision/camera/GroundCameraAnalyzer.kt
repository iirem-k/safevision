package com.example.safevision.camera

import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.safevision.data.GroundCameraCue
import java.util.ArrayDeque

internal object GroundLumaEdgeDetector {
    fun detect(pixels: IntArray, width: Int, height: Int): GroundCameraCue {
        if (width < 2 || height < 4 || pixels.size < width * height) {
            return GroundCameraCue.NONE
        }

        val firstColumn = (width * 0.15f).toInt()
        val lastColumn = (width * 0.85f).toInt()
        val firstRow = (height * 0.52f).toInt().coerceAtLeast(1)
        val lastRow = (height * 0.9f).toInt().coerceAtMost(height - 1)
        val columnCount = lastColumn - firstColumn
        if (columnCount < 2) return GroundCameraCue.NONE

        var bestContrast = 0f
        var bestCoverage = 0f
        var bestCue = GroundCameraCue.NONE

        for (row in firstRow..lastRow) {
            var brighterAbove = 0
            var brighterBelow = 0
            var contrastTotal = 0
            for (column in firstColumn until lastColumn) {
                val difference = pixels[(row - 1) * width + column] -
                    pixels[row * width + column]
                if (difference > 18) {
                    brighterAbove++
                    contrastTotal += difference
                } else if (difference < -18) {
                    brighterBelow++
                    contrastTotal -= difference
                }
            }

            val directionalCount = maxOf(brighterAbove, brighterBelow)
            val coverage = directionalCount.toFloat() / columnCount
            val contrast = contrastTotal.toFloat() / columnCount
            if (coverage >= 0.6f && contrast >= 26f && contrast > bestContrast) {
                bestContrast = contrast
                bestCoverage = coverage
                bestCue = if (brighterAbove > brighterBelow) {
                    GroundCameraCue.DROP_EDGE
                } else {
                    GroundCameraCue.RISE_EDGE
                }
            }
        }

        return if (bestCoverage >= 0.6f) bestCue else GroundCameraCue.NONE
    }
}

internal class GroundCameraAnalyzer(
    private val onCue: (GroundCameraCue) -> Unit
) : ImageAnalysis.Analyzer {
    private val recentCues = ArrayDeque<GroundCameraCue>()
    private var lastAnalysisAtMs = 0L

    override fun analyze(image: ImageProxy) {
        try {
            val now = SystemClock.elapsedRealtime()
            if (now - lastAnalysisAtMs < ANALYSIS_INTERVAL_MS) return
            lastAnalysisAtMs = now

            val lumaPlane = image.planes.firstOrNull() ?: return
            val buffer = lumaPlane.buffer
            val sourceWidth = image.width
            val sourceHeight = image.height
            val sampleWidth = SAMPLE_WIDTH.coerceAtMost(sourceWidth)
            val sampleHeight = SAMPLE_HEIGHT.coerceAtMost(sourceHeight)
            val sampledPixels = IntArray(sampleWidth * sampleHeight)
            for (sampleY in 0 until sampleHeight) {
                val sourceY = sampleY * sourceHeight / sampleHeight
                for (sampleX in 0 until sampleWidth) {
                    val sourceX = sampleX * sourceWidth / sampleWidth
                    val index = sourceY * lumaPlane.rowStride +
                        sourceX * lumaPlane.pixelStride
                    sampledPixels[sampleY * sampleWidth + sampleX] =
                        buffer.get(index).toInt() and 0xff
                }
            }

            onCue(smooth(GroundLumaEdgeDetector.detect(sampledPixels, sampleWidth, sampleHeight)))
        } catch (error: RuntimeException) {
            Log.w(TAG, "Ground frame analysis failed; falling back to ToF", error)
            onCue(GroundCameraCue.NONE)
        } finally {
            image.close()
        }
    }

    private fun smooth(cue: GroundCameraCue): GroundCameraCue {
        recentCues.addLast(cue)
        while (recentCues.size > SMOOTHING_WINDOW) recentCues.removeFirst()
        if (cue == GroundCameraCue.NONE) return GroundCameraCue.NONE
        val matches = recentCues.count { it == cue }
        return if (matches >= REQUIRED_MATCHES) cue else GroundCameraCue.NONE
    }

    private companion object {
        const val TAG = "GroundCamera"
        const val ANALYSIS_INTERVAL_MS = 300L
        const val SAMPLE_WIDTH = 64
        const val SAMPLE_HEIGHT = 48
        const val SMOOTHING_WINDOW = 3
        const val REQUIRED_MATCHES = 2
    }
}
