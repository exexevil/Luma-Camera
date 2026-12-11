package com.example.camera

import android.graphics.Bitmap
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.view.Surface
import java.io.File

class TimeLapseRecorder(
    private val outputFile: File,
    private val width: Int = 1080,
    private val height: Int = 1920,
    private val outputFps: Int = 30
) {
    private var codec: MediaCodec? = null
    private var inputSurface: Surface? = null
    private var muxer: MediaMuxer? = null
    private var trackIndex: Int = -1
    private var muxerStarted: Boolean = false
    private var frameCount: Long = 0L
    private val bufferInfo = MediaCodec.BufferInfo()

    @Volatile
    var isStarted: Boolean = false
        private set

    fun start() {
        val alignedW = (width / 16) * 16
        val alignedH = (height / 16) * 16
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, alignedW, alignedH).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 6_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, outputFps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        enc.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surface = enc.createInputSurface()
        enc.start()

        val mx = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        codec = enc
        inputSurface = surface
        muxer = mx
        trackIndex = -1
        muxerStarted = false
        frameCount = 0L
        isStarted = true
    }

    fun appendFrame(bitmap: Bitmap) {
        if (!isStarted) return
        val surface = inputSurface ?: return
        val alignedW = (width / 16) * 16
        val alignedH = (height / 16) * 16

        runCatching {
            val canvas = surface.lockCanvas(null)
            try {
                canvas.drawBitmap(
                    bitmap,
                    null,
                    RectF(0f, 0f, alignedW.toFloat(), alignedH.toFloat()),
                    null
                )
            } finally {
                surface.unlockCanvasAndPost(canvas)
            }
            frameCount++
            drainEncoder(endOfStream = false)
        }
    }

    fun stop(): Boolean {
        if (!isStarted) return false
        isStarted = false
        return runCatching {
            codec?.signalEndOfInputStream()
            drainEncoder(endOfStream = true)
            codec?.stop()
            codec?.release()
            inputSurface?.release()
            if (muxerStarted) {
                muxer?.stop()
            }
            muxer?.release()
            codec = null
            inputSurface = null
            muxer = null
            frameCount > 0
        }.getOrDefault(false)
    }

    private fun drainEncoder(endOfStream: Boolean) {
        val enc = codec ?: return
        val mx = muxer ?: return
        val timeoutUs = 10_000L

        while (true) {
            val outIndex = enc.dequeueOutputBuffer(bufferInfo, timeoutUs)
            when {
                outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        trackIndex = mx.addTrack(enc.outputFormat)
                        mx.start()
                        muxerStarted = true
                    }
                }
                outIndex >= 0 -> {
                    val encodedData = enc.getOutputBuffer(outIndex)
                    if (encodedData != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0) {
                        if (muxerStarted) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            // Stamp synthetic constant FPS presentation time for smooth time-lapse playback
                            val ptsUs = (frameCount * 1_000_000L) / outputFps
                            bufferInfo.presentationTimeUs = ptsUs
                            mx.writeSampleData(trackIndex, encodedData, bufferInfo)
                        }
                    }
                    enc.releaseOutputBuffer(outIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }
    }
}
