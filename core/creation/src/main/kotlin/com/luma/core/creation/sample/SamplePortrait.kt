package com.luma.core.creation.sample

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Shader

/**
 * A deterministic stand-in photo used to trial a camera design before the user has captured
 * anything: a sky-gradient background with a simple head-and-shoulders silhouette. [matte] is
 * transparent everywhere except the silhouette, where alpha is 255 — the same shape a
 * [com.luma.core.image.workflow.SubjectSegmenter] would return for [photo].
 */
class SamplePortrait(width: Int, height: Int) {
    val photo: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val matte: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

    init {
        val silhouette = silhouettePath(width, height)

        val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, height.toFloat(), SKY_TOP, SKY_BOTTOM, Shader.TileMode.CLAMP)
        }
        val personPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PERSON_COLOR }
        Canvas(photo).apply {
            drawRect(0f, 0f, width.toFloat(), height.toFloat(), skyPaint)
            drawPath(silhouette, personPaint)
        }

        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        Canvas(matte).apply {
            drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            drawPath(silhouette, maskPaint)
        }
    }

    /** A circular head above trapezoidal shoulders, centered in the frame. */
    private fun silhouettePath(width: Int, height: Int): Path {
        val cx = width / 2f
        val headRadius = width * 0.16f
        val headCenterY = height * 0.3f
        val shoulderTop = headCenterY + headRadius * 0.9f
        val shoulderHalfWidth = width * 0.32f
        return Path().apply {
            addOval(
                RectF(cx - headRadius, headCenterY - headRadius, cx + headRadius, headCenterY + headRadius),
                Path.Direction.CW,
            )
            moveTo(cx - shoulderHalfWidth * 0.3f, shoulderTop)
            lineTo(cx + shoulderHalfWidth * 0.3f, shoulderTop)
            lineTo(cx + shoulderHalfWidth, height.toFloat())
            lineTo(cx - shoulderHalfWidth, height.toFloat())
            close()
        }
    }

    private companion object {
        const val SKY_TOP = 0xFF87CEEB.toInt()
        const val SKY_BOTTOM = 0xFFFFDFBA.toInt()
        const val PERSON_COLOR = 0xFF3C322D.toInt()
    }
}
