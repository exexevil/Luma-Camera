package com.example.camera

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.model.HistogramData
import kotlin.math.abs

class FrameAnalyzer(
    private val onAnalysisResult: (HistogramData, Bitmap?, Bitmap?) -> Unit
) : ImageAnalysis.Analyzer {

    @Volatile
    var computeHistogram: Boolean = true

    @Volatile
    var computeFocusPeaking: Boolean = false

    @Volatile
    var computeZebra: Boolean = false

    private var lastAnalyzedMs = 0L

    override fun analyze(image: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        if ((!computeHistogram && !computeFocusPeaking && !computeZebra) || (now - lastAnalyzedMs < 110L)) {
            image.close()
            return
        }
        lastAnalyzedMs = now

        try {
            val yPlane = image.planes[0]
            val uPlane = image.planes.getOrNull(1)
            val vPlane = image.planes.getOrNull(2)

            val w = image.width
            val h = image.height
            val yBuf = yPlane.buffer
            val yRowStride = yPlane.rowStride
            val yPixelStride = yPlane.pixelStride

            val lumaBins = IntArray(48)
            val redBins = IntArray(48)
            val greenBins = IntArray(48)
            val blueBins = IntArray(48)

            // Sample grid for histogram
            if (computeHistogram) {
                val uBuf = uPlane?.buffer
                val vBuf = vPlane?.buffer
                val uRowStride = uPlane?.rowStride ?: 0
                val uPixStride = uPlane?.pixelStride ?: 1
                val vRowStride = vPlane?.rowStride ?: 0
                val vPixStride = vPlane?.pixelStride ?: 1

                val step = 4
                for (y in 0 until h step step) {
                    val yRowOffset = y * yRowStride
                    val uvRow = y shr 1
                    for (x in 0 until w step step) {
                        val yIdx = yRowOffset + x * yPixelStride
                        if (yIdx >= yBuf.limit()) continue
                        val yVal = yBuf.get(yIdx).toInt() and 0xFF
                        val bin = ((yVal * 47) / 255).coerceIn(0, 47)
                        lumaBins[bin]++

                        if (uBuf != null && vBuf != null) {
                            val uvCol = x shr 1
                            val uIdx = uvRow * uRowStride + uvCol * uPixStride
                            val vIdx = uvRow * vRowStride + uvCol * vPixStride
                            if (uIdx < uBuf.limit() && vIdx < vBuf.limit()) {
                                val u = (uBuf.get(uIdx).toInt() and 0xFF) - 128
                                val v = (vBuf.get(vIdx).toInt() and 0xFF) - 128
                                val r = (yVal + (1.402f * v)).toInt().coerceIn(0, 255)
                                val g = (yVal - (0.344136f * u) - (0.714136f * v)).toInt().coerceIn(0, 255)
                                val b = (yVal + (1.772f * u)).toInt().coerceIn(0, 255)
                                redBins[((r * 47) / 255).coerceIn(0, 47)]++
                                greenBins[((g * 47) / 255).coerceIn(0, 47)]++
                                blueBins[((b * 47) / 255).coerceIn(0, 47)]++
                            }
                        }
                    }
                }
            }

            // Downsampled overlay bitmaps for Focus Peaking & Zebra (rotated to portrait-friendly view)
            val dsW = (w / 4).coerceAtLeast(32)
            val dsH = (h / 4).coerceAtLeast(32)

            var peakingBmp: Bitmap? = null
            var zebraBmp: Bitmap? = null

            if (computeFocusPeaking || computeZebra) {
                val peakPixels = if (computeFocusPeaking) IntArray(dsW * dsH) else null
                val zebraPixels = if (computeZebra) IntArray(dsW * dsH) else null
                val rotation = image.imageInfo.rotationDegrees

                for (dy in 1 until dsH - 1) {
                    val sy = dy * 4
                    val rowOff = sy * yRowStride
                    val prevOff = (sy - 2).coerceAtLeast(0) * yRowStride
                    val nextOff = (sy + 2).coerceAtMost(h - 1) * yRowStride
                    for (dx in 1 until dsW - 1) {
                        val sx = dx * 4
                        val idx = rowOff + sx * yPixelStride
                        if (idx >= yBuf.limit()) continue
                        val c = yBuf.get(idx).toInt() and 0xFF
                        val outIdx = dy * dsW + dx

                        if (peakPixels != null) {
                            val leftIdx = rowOff + (sx - 2).coerceAtLeast(0) * yPixelStride
                            val rightIdx = rowOff + (sx + 2).coerceAtMost(w - 1) * yPixelStride
                            val topIdx = prevOff + sx * yPixelStride
                            val botIdx = nextOff + sx * yPixelStride
                            if (leftIdx < yBuf.limit() && rightIdx < yBuf.limit() && topIdx < yBuf.limit() && botIdx < yBuf.limit()) {
                                val gx = abs((yBuf.get(rightIdx).toInt() and 0xFF) - (yBuf.get(leftIdx).toInt() and 0xFF))
                                val gy = abs((yBuf.get(botIdx).toInt() and 0xFF) - (yBuf.get(topIdx).toInt() and 0xFF))
                                val edge = gx + gy
                                if (edge > 52) {
                                    peakPixels[outIdx] = Color.argb(215, 92, 225, 255)
                                }
                            }
                        }

                        if (zebraPixels != null && c >= 234) {
                            if (((dx + dy) % 6) < 3) {
                                zebraPixels[outIdx] = Color.argb(190, 255, 90, 145)
                            }
                        }
                    }
                }

                if (peakPixels != null) {
                    val raw = Bitmap.createBitmap(peakPixels, dsW, dsH, Bitmap.Config.ARGB_8888)
                    peakingBmp = rotateIfNeeded(raw, rotation)
                }
                if (zebraPixels != null) {
                    val raw = Bitmap.createBitmap(zebraPixels, dsW, dsH, Bitmap.Config.ARGB_8888)
                    zebraBmp = rotateIfNeeded(raw, rotation)
                }
            }

            val maxBin = maxOf(
                lumaBins.maxOrNull() ?: 1,
                redBins.maxOrNull() ?: 1,
                greenBins.maxOrNull() ?: 1,
                blueBins.maxOrNull() ?: 1,
                1
            ).toFloat()

            val hist = HistogramData(
                lumaBins = lumaBins.map { (it / maxBin).coerceIn(0f, 1f) },
                redBins = redBins.map { (it / maxBin).coerceIn(0f, 1f) },
                greenBins = greenBins.map { (it / maxBin).coerceIn(0f, 1f) },
                blueBins = blueBins.map { (it / maxBin).coerceIn(0f, 1f) }
            )

            onAnalysisResult(hist, peakingBmp, zebraBmp)
        } finally {
            image.close()
        }
    }

    private fun rotateIfNeeded(src: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return src
        val m = android.graphics.Matrix().apply { postRotate(degrees.toFloat()) }
        val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, false)
        if (rotated != src) src.recycle()
        return rotated
    }
}
