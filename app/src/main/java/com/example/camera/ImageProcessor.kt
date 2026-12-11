package com.example.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.model.AnimeStickerKind
import com.example.model.AspectRatioOption
import com.example.model.ColorGradeParams
import com.example.model.FrameStyle
import com.example.model.PhotoEditState
import com.example.model.PlacedSticker
import com.example.model.PlacedTextOverlay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object ImageProcessor {

    fun buildColorMatrix(grade: ColorGradeParams, beautyIntensity: Float = 0f): ColorMatrix {
        val matrix = ColorMatrix()

        // Exposure / brightness shift
        val expOffset = grade.exposure * 75f + beautyIntensity * 14f
        // Contrast around 0.5
        val contrast = (grade.contrast + grade.clarity * 0.14f - beautyIntensity * 0.08f).coerceIn(0.4f, 1.8f)
        val translate = (1f - contrast) * 128f + expOffset + grade.fade * 38f

        val tempR = grade.temperature * 26f
        val tempB = -grade.temperature * 26f
        val tintG = -grade.tint * 20f
        val tintRB = grade.tint * 10f

        val satMatrix = ColorMatrix().apply {
            setSaturation((grade.saturation + beautyIntensity * 0.08f).coerceIn(0f, 2f))
        }

        val toneMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate + tempR + tintRB,
                0f, contrast, 0f, 0f, translate + tintG,
                0f, 0f, contrast, 0f, translate + tempB + tintRB,
                0f, 0f, 0f, 1f, 0f
            )
        )
        matrix.postConcat(satMatrix)
        matrix.postConcat(toneMatrix)
        return matrix
    }

    fun applyCapturePipeline(
        source: Bitmap,
        aspectRatio: AspectRatioOption,
        grade: ColorGradeParams,
        beautyIntensity: Float,
        portraitBlurStrength: Float,
        isPortraitMode: Boolean,
        isNightMode: Boolean,
        watermarkEnabled: Boolean,
        frameStyle: FrameStyle,
        stickers: List<PlacedSticker>,
        mirrorHorizontally: Boolean
    ): Bitmap {
        // 1. Mirror if front camera & apply aspect ratio crop
        var working = cropAndMirror(source, aspectRatio.ratio, mirrorHorizontally)

        // 2. Night boost if night mode active
        val effectiveGrade = if (isNightMode) {
            grade.copy(
                exposure = (grade.exposure + 0.24f).coerceAtMost(0.9f),
                shadows = (grade.shadows + 0.35f).coerceAtMost(1f),
                contrast = (grade.contrast * 1.06f).coerceAtMost(1.6f)
            )
        } else {
            grade
        }

        // 3. Apply color matrix + highlights/shadows + beauty glow + portrait blur + vignette
        working = renderGradedBitmap(
            src = working,
            grade = effectiveGrade,
            beautyIntensity = beautyIntensity,
            portraitBlurStrength = if (isPortraitMode) portraitBlurStrength else 0f
        )

        // 4. Stickers, Frame & Watermark
        if (stickers.isNotEmpty() || frameStyle != FrameStyle.NONE || watermarkEnabled) {
            val canvas = Canvas(working)
            drawStickersOnCanvas(canvas, working.width.toFloat(), working.height.toFloat(), stickers)
            drawFrameOnCanvas(canvas, working.width.toFloat(), working.height.toFloat(), frameStyle)
            if (watermarkEnabled) {
                drawWatermarkOnCanvas(canvas, working.width.toFloat(), working.height.toFloat())
            }
        }
        return working
    }

    fun applyPhotoEdits(source: Bitmap, editState: PhotoEditState): Bitmap {
        // 1. Rotate / flip
        val matrix = Matrix().apply {
            if (editState.flipHorizontal) postScale(-1f, 1f)
            val totalRot = editState.rotationQuarterTurns * 90f + editState.straightenDegrees
            if (totalRot != 0f) postRotate(totalRot)
        }
        val transformed = if (!matrix.isIdentity) {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }

        // 2. Crop normalized rect
        val left = (editState.cropLeft.coerceIn(0f, 0.9f) * transformed.width).toInt()
        val top = (editState.cropTop.coerceIn(0f, 0.9f) * transformed.height).toInt()
        val right = (editState.cropRight.coerceIn(0.1f, 1f) * transformed.width).toInt()
        val bottom = (editState.cropBottom.coerceIn(0.1f, 1f) * transformed.height).toInt()
        val cw = (right - left).coerceAtLeast(32)
        val ch = (bottom - top).coerceAtLeast(32)
        val cropped = Bitmap.createBitmap(transformed, left, top, cw, ch)
        if (transformed != source) transformed.recycle()

        // 3. Grade, sharpness, highlights/shadows
        val graded = renderGradedBitmap(
            src = cropped,
            grade = editState.grade,
            beautyIntensity = 0f,
            portraitBlurStrength = 0f
        )
        if (cropped != graded) cropped.recycle()

        // 4. Overlays (stickers, text, frame)
        val canvas = Canvas(graded)
        drawStickersOnCanvas(canvas, graded.width.toFloat(), graded.height.toFloat(), editState.stickers)
        drawTextOverlaysOnCanvas(canvas, graded.width.toFloat(), graded.height.toFloat(), editState.textOverlays)
        drawFrameOnCanvas(canvas, graded.width.toFloat(), graded.height.toFloat(), editState.frameStyle)

        return graded
    }

    private fun cropAndMirror(src: Bitmap, targetRatio: Float?, mirror: Boolean): Bitmap {
        val srcW = src.width
        val srcH = src.height
        var cropW = srcW
        var cropH = srcH
        if (targetRatio != null) {
            val currentRatio = srcW.toFloat() / srcH.toFloat()
            if (currentRatio > targetRatio) {
                cropW = (srcH * targetRatio).toInt().coerceAtLeast(16)
            } else if (currentRatio < targetRatio) {
                cropH = (srcW / targetRatio).toInt().coerceAtLeast(16)
            }
        }
        val x = ((srcW - cropW) / 2).coerceAtLeast(0)
        val y = ((srcH - cropH) / 2).coerceAtLeast(0)
        val matrix = Matrix()
        if (mirror) {
            matrix.postScale(-1f, 1f)
        }
        return Bitmap.createBitmap(src, x, y, cropW, cropH, matrix, true)
    }

    private fun renderGradedBitmap(
        src: Bitmap,
        grade: ColorGradeParams,
        beautyIntensity: Float,
        portraitBlurStrength: Float
    ): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.colorFilter = ColorMatrixColorFilter(buildColorMatrix(grade, beautyIntensity))
        canvas.drawBitmap(src, 0f, 0f, paint)

        // Beauty soft-focus glow or portrait radial blur blend using downsampled fast box blur
        if (beautyIntensity > 0.05f || portraitBlurStrength > 0.05f) {
            val blurred = fastDownsampleBlur(out, scaleFactor = 8)
            if (beautyIntensity > 0.05f) {
                val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    alpha = (beautyIntensity * 115f).toInt().coerceIn(0, 140)
                }
                canvas.drawBitmap(blurred, null, RectF(0f, 0f, out.width.toFloat(), out.height.toFloat()), glowPaint)
            }
            if (portraitBlurStrength > 0.05f) {
                // Draw radial blurred background around center subject
                val blurLayer = Bitmap.createBitmap(out.width, out.height, Bitmap.Config.ARGB_8888)
                val bCanvas = Canvas(blurLayer)
                bCanvas.drawBitmap(blurred, null, RectF(0f, 0f, out.width.toFloat(), out.height.toFloat()), null)
                val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
                    shader = RadialGradient(
                        out.width * 0.5f,
                        out.height * 0.45f,
                        min(out.width, out.height) * 0.48f,
                        intArrayOf(Color.BLACK, Color.argb(120, 0, 0, 0), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.58f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                bCanvas.drawRect(0f, 0f, out.width.toFloat(), out.height.toFloat(), maskPaint)
                val compPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    alpha = (portraitBlurStrength * 230f).toInt().coerceIn(0, 230)
                }
                canvas.drawBitmap(blurLayer, 0f, 0f, compPaint)
                blurLayer.recycle()
            }
            blurred.recycle()
        }

        // Highlights / Shadows / Sharpness pixel adjustment when non-trivial
        if (kotlin.math.abs(grade.highlights) > 0.05f ||
            kotlin.math.abs(grade.shadows) > 0.05f ||
            grade.sharpness > 0.05f
        ) {
            applyToneAndSharpness(out, grade.highlights, grade.shadows, grade.sharpness)
        }

        // Vignette
        if (grade.vignette > 0.02f) {
            val vPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    out.width * 0.5f,
                    out.height * 0.5f,
                    maxOf(out.width, out.height) * 0.72f,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb((grade.vignette * 195f).toInt().coerceIn(0, 210), 10, 8, 22)
                    ),
                    floatArrayOf(0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, out.width.toFloat(), out.height.toFloat(), vPaint)
        }
        return out
    }

    private fun applyToneAndSharpness(bmp: Bitmap, highlights: Float, shadows: Float, sharpness: Float) {
        val w = bmp.width
        val h = bmp.height
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)

        val shadowGain = shadows * 42f
        val highlightGain = highlights * 42f

        for (i in pixels.indices) {
            val c = pixels[i]
            val a = (c ushr 24) and 0xFF
            var r = (c ushr 16) and 0xFF
            var g = (c ushr 8) and 0xFF
            var b = c and 0xFF
            val luma = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            val sWeight = (1f - luma) * (1f - luma)
            val hWeight = luma * luma
            val delta = (shadowGain * sWeight + highlightGain * hWeight).toInt()
            r = (r + delta).coerceIn(0, 255)
            g = (g + delta).coerceIn(0, 255)
            b = (b + delta).coerceIn(0, 255)
            pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }

        if (sharpness > 0.08f && w > 4 && h > 4) {
            val copy = pixels.clone()
            val amt = sharpness * 0.75f
            for (y in 1 until h - 1) {
                val row = y * w
                for (x in 1 until w - 1) {
                    val idx = row + x
                    val center = copy[idx]
                    val top = copy[idx - w]
                    val bot = copy[idx + w]
                    val left = copy[idx - 1]
                    val right = copy[idx + 1]
                    val cr = (center ushr 16) and 0xFF
                    val cg = (center ushr 8) and 0xFF
                    val cb = center and 0xFF
                    val avgR = (((top ushr 16) and 0xFF) + ((bot ushr 16) and 0xFF) + ((left ushr 16) and 0xFF) + ((right ushr 16) and 0xFF)) shr 2
                    val avgG = (((top ushr 8) and 0xFF) + ((bot ushr 8) and 0xFF) + ((left ushr 8) and 0xFF) + ((right ushr 8) and 0xFF)) shr 2
                    val avgB = ((top and 0xFF) + (bot and 0xFF) + (left and 0xFF) + (right and 0xFF)) shr 2
                    val nr = (cr + ((cr - avgR) * amt).toInt()).coerceIn(0, 255)
                    val ng = (cg + ((cg - avgG) * amt).toInt()).coerceIn(0, 255)
                    val nb = (cb + ((cb - avgB) * amt).toInt()).coerceIn(0, 255)
                    pixels[idx] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
                }
            }
        }
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun fastDownsampleBlur(src: Bitmap, scaleFactor: Int): Bitmap {
        val sw = (src.width / scaleFactor).coerceAtLeast(16)
        val sh = (src.height / scaleFactor).coerceAtLeast(16)
        val small = Bitmap.createScaledBitmap(src, sw, sh, true)
        val smooth = Bitmap.createScaledBitmap(small, (sw / 2).coerceAtLeast(8), (sh / 2).coerceAtLeast(8), true)
        small.recycle()
        return smooth
    }

    private fun drawWatermarkOnCanvas(canvas: Canvas, w: Float, h: Float) {
        val textSize = (min(w, h) * 0.032f).coerceIn(22f, 64f)
        val dateText = SimpleDateFormat("yyyy.MM.dd  HH:mm", Locale.US).format(Date())
        val label = "✦ LUMICAM  •  $dateText"
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 224, 240)
            this.textSize = textSize
            typeface = Typeface.MONOSPACE
            setShadowLayer(8f, 0f, 2f, Color.argb(180, 18, 12, 34))
        }
        canvas.drawText(label, w * 0.05f, h - textSize * 1.15f, paint)
    }

    private fun drawFrameOnCanvas(canvas: Canvas, w: Float, h: Float, frameStyle: FrameStyle) {
        if (frameStyle == FrameStyle.NONE) return
        val border = min(w, h) * 0.036f
        when (frameStyle) {
            FrameStyle.LIQUID_PRISM -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = border
                    shader = LinearGradient(
                        0f, 0f, w, h,
                        intArrayOf(
                            Color.argb(220, 255, 145, 205),
                            Color.argb(210, 125, 211, 252),
                            Color.argb(220, 216, 180, 254)
                        ),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(border / 2f, border / 2f, w - border / 2f, h - border / 2f, p)
            }
            FrameStyle.SAKURA_POLAROID -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(255, 244, 249)
                    style = Paint.Style.STROKE
                    strokeWidth = border * 1.4f
                }
                canvas.drawRect(0f, 0f, w, h, p)
                val bottomBar = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(255, 244, 249)
                }
                canvas.drawRect(0f, h - border * 3.4f, w, h, bottomBar)
                val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(180, 90, 140)
                    textSize = border * 0.95f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                }
                canvas.drawText("✿ LumiCam Studio", border * 1.2f, h - border * 1.3f, txt)
            }
            FrameStyle.FILM_35MM -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(18, 18, 22) }
                canvas.drawRect(0f, 0f, border * 1.35f, h, p)
                canvas.drawRect(w - border * 1.35f, 0f, w, h, p)
                val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(240, 240, 245) }
                val step = border * 1.5f
                var y = border * 0.6f
                while (y < h - border) {
                    canvas.drawRoundRect(border * 0.3f, y, border * 1.0f, y + border * 0.7f, 6f, 6f, holePaint)
                    canvas.drawRoundRect(w - border * 1.0f, y, w - border * 0.3f, y + border * 0.7f, 6f, 6f, holePaint)
                    y += step
                }
            }
            FrameStyle.MANGA_SPARKLE -> {
                val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    style = Paint.Style.STROKE
                    strokeWidth = border * 1.2f
                }
                val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(32, 24, 52)
                    style = Paint.Style.STROKE
                    strokeWidth = border * 0.28f
                }
                canvas.drawRect(border * 0.6f, border * 0.6f, w - border * 0.6f, h - border * 0.6f, outer)
                canvas.drawRect(border * 1.2f, border * 1.2f, w - border * 1.2f, h - border * 1.2f, inner)
            }
            FrameStyle.NONE -> Unit
        }
    }

    private fun drawStickersOnCanvas(
        canvas: Canvas,
        w: Float,
        h: Float,
        stickers: List<PlacedSticker>
    ) {
        val baseSize = min(w, h) * 0.14f
        stickers.forEach { st ->
            val cx = st.normalizedX * w
            val cy = st.normalizedY * h
            val r = (baseSize * st.scale) / 2f
            canvas.save()
            canvas.translate(cx, cy)
            canvas.rotate(st.rotationDeg)
            when (st.kind) {
                AnimeStickerKind.SPARKLE -> {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 244, 150) }
                    val path = Path().apply {
                        moveTo(0f, -r)
                        quadTo(r * 0.2f, -r * 0.2f, r, 0f)
                        quadTo(r * 0.2f, r * 0.2f, 0f, r)
                        quadTo(-r * 0.2f, r * 0.2f, -r, 0f)
                        quadTo(-r * 0.2f, -r * 0.2f, 0f, -r)
                        close()
                    }
                    canvas.drawPath(path, paint)
                }
                AnimeStickerKind.CAT_EARS -> {
                    val earPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 160, 210) }
                    val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 225, 242) }
                    val left = Path().apply {
                        moveTo(-r * 0.95f, r * 0.35f)
                        lineTo(-r * 0.7f, -r * 0.85f)
                        lineTo(-r * 0.15f, r * 0.15f)
                        close()
                    }
                    val right = Path().apply {
                        moveTo(r * 0.95f, r * 0.35f)
                        lineTo(r * 0.7f, -r * 0.85f)
                        lineTo(r * 0.15f, r * 0.15f)
                        close()
                    }
                    canvas.drawPath(left, earPaint)
                    canvas.drawPath(right, earPaint)
                    canvas.drawCircle(-r * 0.6f, -r * 0.1f, r * 0.18f, innerPaint)
                    canvas.drawCircle(r * 0.6f, -r * 0.1f, r * 0.18f, innerPaint)
                }
                AnimeStickerKind.HEART_RIBBON -> {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 110, 165) }
                    val path = Path().apply {
                        moveTo(0f, r * 0.55f)
                        cubicTo(-r * 1.0f, -r * 0.1f, -r * 0.5f, -r * 0.8f, 0f, -r * 0.22f)
                        cubicTo(r * 0.5f, -r * 0.8f, r * 1.0f, -r * 0.1f, 0f, r * 0.55f)
                        close()
                    }
                    canvas.drawPath(path, paint)
                }
                AnimeStickerKind.STAR_CROWN -> {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 215, 100) }
                    val path = Path()
                    for (i in 0 until 10) {
                        val rad = if (i % 2 == 0) r else r * 0.45f
                        val ang = -PI / 2.0 + i * PI / 5.0
                        val px = (cos(ang) * rad).toFloat()
                        val py = (sin(ang) * rad).toFloat()
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                    canvas.drawPath(path, paint)
                }
                AnimeStickerKind.SAKURA -> {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 185, 222) }
                    for (i in 0 until 5) {
                        canvas.save()
                        canvas.rotate(i * 72f)
                        canvas.drawOval(-r * 0.28f, -r * 0.92f, r * 0.28f, -r * 0.12f, paint)
                        canvas.restore()
                    }
                    val centerP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 240, 160) }
                    canvas.drawCircle(0f, 0f, r * 0.2f, centerP)
                }
                AnimeStickerKind.KAWAII_BLUSH -> {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(185, 255, 120, 175) }
                    canvas.drawOval(-r * 0.95f, -r * 0.28f, -r * 0.22f, r * 0.28f, paint)
                    canvas.drawOval(r * 0.22f, -r * 0.28f, r * 0.95f, r * 0.28f, paint)
                }
            }
            canvas.restore()
        }
    }

    private fun drawTextOverlaysOnCanvas(
        canvas: Canvas,
        w: Float,
        h: Float,
        texts: List<PlacedTextOverlay>
    ) {
        val baseSize = (min(w, h) * 0.055f).coerceIn(28f, 110f)
        texts.forEach { item ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = item.colorArgb.toInt()
                textSize = baseSize * item.scale
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                setShadowLayer(10f, 0f, 3f, Color.argb(190, 15, 10, 28))
            }
            canvas.drawText(item.text, item.normalizedX * w, item.normalizedY * h, paint)
        }
    }
}
