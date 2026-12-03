package com.luma.core.image.workflow

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import com.luma.core.image.EffectRenderer
import com.luma.core.workflow.AssetFit
import com.luma.core.workflow.AssetNode
import com.luma.core.workflow.BlendMode
import com.luma.core.workflow.BlendNode
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.GlowNode
import com.luma.core.workflow.GradeNode
import com.luma.core.workflow.PHOTO
import com.luma.core.workflow.Placement
import com.luma.core.workflow.SubjectNode
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Composites a [CameraWorkflow] over a captured photo using [android.graphics.Canvas]. Every
 * intermediate layer (and the returned bitmap) is `ARGB_8888` and the size of [render]'s `photo`
 * argument.
 */
class WorkflowEngine(private val segmenter: SubjectSegmenter, private val assets: AssetBitmaps) {

    fun render(photo: Bitmap, workflow: CameraWorkflow): Bitmap {
        val w = photo.width
        val h = photo.height
        val shortSide = min(w, h)
        val layers = mutableMapOf(PHOTO to photo)
        val nodesById = workflow.nodes.associateBy { it.id }
        var firstSubjectBounds: RectF? = null

        for (node in workflow.nodes) {
            layers[node.id] = when (node) {
                is SubjectNode -> {
                    val mask = segmenter.matte(photo)
                    if (firstSubjectBounds == null) firstSubjectBounds = boundingBox(mask, threshold = 127)
                    maskedCopy(photo, mask)
                }

                is AssetNode -> fitAsset(assets.load(node.assetId, max(w, h)), w, h, node.fit)

                is GlowNode -> renderGlow(layers.getValue(node.inputs[0]), node, shortSide)

                is BlendNode -> renderBlend(
                    base = layers.getValue(node.inputs[0]),
                    top = layers.getValue(node.inputs[1]),
                    node = node,
                    subjectBounds = firstSubjectBounds,
                    topIsSubject = nodesById[node.inputs[1]] is SubjectNode,
                )

                is GradeNode -> EffectRenderer.apply(layers.getValue(node.inputs[0]), node.effect)
            }
        }

        val outputLayer = layers.getValue(workflow.output)
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.BLACK)
        canvas.drawBitmap(outputLayer, 0f, 0f, null)
        return result
    }

    /** Copies [photo]'s colors with [mask]'s alpha channel, producing the subject cutout layer. */
    private fun maskedCopy(photo: Bitmap, mask: Bitmap): Bitmap {
        val w = photo.width
        val h = photo.height
        val photoPixels = IntArray(w * h)
        photo.getPixels(photoPixels, 0, w, 0, 0, w, h)
        val maskPixels = IntArray(w * h)
        mask.getPixels(maskPixels, 0, w, 0, 0, w, h)
        val out = IntArray(w * h) { i -> (maskPixels[i] and 0xFF.shl(24)) or (photoPixels[i] and 0x00FFFFFF) }
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(out, 0, w, 0, 0, w, h)
        return bitmap
    }

    /** Pixel bounding box (inclusive) of pixels whose alpha is above [threshold], as a [RectF]. */
    private fun boundingBox(bitmap: Bitmap, threshold: Int): RectF {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            for (x in 0 until w) {
                val alpha = (pixels[y * w + x] ushr 24) and 0xFF
                if (alpha > threshold) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        return if (maxX < minX) {
            RectF(0f, 0f, w.toFloat(), h.toFloat())
        } else {
            RectF(minX.toFloat(), minY.toFloat(), (maxX + 1).toFloat(), (maxY + 1).toFloat())
        }
    }

    private fun fitAsset(loaded: Bitmap, w: Int, h: Int, fit: AssetFit): Bitmap = when (fit) {
        AssetFit.STRETCH -> Bitmap.createScaledBitmap(loaded, w, h, true)

        AssetFit.COVER -> {
            val scale = max(w.toFloat() / loaded.width, h.toFloat() / loaded.height)
            val scaledW = ceil(loaded.width * scale).toInt().coerceAtLeast(w)
            val scaledH = ceil(loaded.height * scale).toInt().coerceAtLeast(h)
            val scaled = Bitmap.createScaledBitmap(loaded, scaledW, scaledH, true)
            val left = ((scaledW - w) / 2f).roundToInt().coerceIn(0, scaledW - w)
            val top = ((scaledH - h) / 2f).roundToInt().coerceIn(0, scaledH - h)
            Bitmap.createBitmap(scaled, left, top, w, h)
        }

        AssetFit.CONTAIN -> {
            val scale = min(w.toFloat() / loaded.width, h.toFloat() / loaded.height)
            val scaledW = (loaded.width * scale).roundToInt().coerceAtLeast(1)
            val scaledH = (loaded.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(loaded, scaledW, scaledH, true)
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            Canvas(out).drawBitmap(scaled, (w - scaledW) / 2f, (h - scaledH) / 2f, null)
            out
        }
    }

    /** The subject mask blurred by `radius × shortSide`, tinted [GlowNode.color], alpha × [GlowNode.strength]. */
    private fun renderGlow(subjectLayer: Bitmap, node: GlowNode, shortSide: Int): Bitmap {
        val w = subjectLayer.width
        val h = subjectLayer.height
        val maskPixels = IntArray(w * h)
        subjectLayer.getPixels(maskPixels, 0, w, 0, 0, w, h)
        val coloredPixels = IntArray(w * h) { i ->
            ((maskPixels[i] ushr 24 and 0xFF) shl 24) or (node.color and 0x00FFFFFF)
        }
        val colored = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        colored.setPixels(coloredPixels, 0, w, 0, 0, w, h)

        val radiusPx = (node.radius * shortSide).roundToInt().coerceAtLeast(1)
        val blurred = boxBlur(colored, radiusPx)
        val blurredPixels = IntArray(w * h)
        blurred.getPixels(blurredPixels, 0, w, 0, 0, w, h)

        val glowPixels = IntArray(w * h) { i ->
            val alpha = (((blurredPixels[i] ushr 24) and 0xFF) * node.strength).roundToInt().coerceIn(0, 255)
            (alpha shl 24) or (node.color and 0x00FFFFFF)
        }
        val glow = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        glow.setPixels(glowPixels, 0, w, 0, 0, w, h)
        return glow
    }

    /** Approximate box blur by downsampling and upsampling with bilinear filtering. */
    private fun boxBlur(bitmap: Bitmap, radiusPx: Int): Bitmap {
        val kernel = 2 * radiusPx + 1
        val smallW = max(1, bitmap.width / kernel)
        val smallH = max(1, bitmap.height / kernel)
        val small = Bitmap.createScaledBitmap(bitmap, smallW, smallH, true)
        return Bitmap.createScaledBitmap(small, bitmap.width, bitmap.height, true)
    }

    /**
     * Scales [top] by [BlendNode.scale] (about its own center) and rotates by
     * [BlendNode.rotationDeg], then moves that center onto the resolved anchor point before
     * drawing it onto a copy of [base] with [BlendNode.mode] and [BlendNode.opacity].
     */
    private fun renderBlend(base: Bitmap, top: Bitmap, node: BlendNode, subjectBounds: RectF?, topIsSubject: Boolean): Bitmap {
        val w = base.width
        val h = base.height
        val anchorRect = if (node.placement == Placement.SUBJECT) {
            subjectBounds ?: RectF(0f, 0f, w.toFloat(), h.toFloat())
        } else {
            RectF(0f, 0f, w.toFloat(), h.toFloat())
        }
        val anchorX = anchorRect.left + node.anchorX * anchorRect.width()
        val anchorY = anchorRect.top + node.anchorY * anchorRect.height()

        val matrix = Matrix().apply {
            postTranslate(-w / 2f, -h / 2f)
            postScale(node.scale, node.scale)
            postRotate(node.rotationDeg)
            postTranslate(anchorX, anchorY)
        }
        if (topIsSubject && node.harmonize && node.mode == BlendMode.NORMAL) {
            val placed = if (matrix.isIdentity) {
                top
            } else {
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(top, matrix, Paint(Paint.FILTER_BITMAP_FLAG)) }
            }
            return NaturalComposite.composite(base, placed, node.opacity).also { if (placed !== top) placed.recycle() }
        }
        val result = base.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)
        if (node.mode == BlendMode.MULTIPLY) {
            val neutralTop = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
            val topPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_OVER)
                alpha = (node.opacity.coerceIn(0f, 1f) * 255).roundToInt()
            }
            Canvas(neutralTop).drawBitmap(top, matrix, topPaint)
            val multiplyPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
            }
            canvas.drawBitmap(neutralTop, 0f, 0f, multiplyPaint)
            neutralTop.recycle()
        } else {
            val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                xfermode = PorterDuffXfermode(node.mode.toPorterDuffMode())
                alpha = (node.opacity.coerceIn(0f, 1f) * 255).roundToInt()
            }
            canvas.drawBitmap(top, matrix, paint)
        }
        return result
    }

    private fun BlendMode.toPorterDuffMode(): PorterDuff.Mode = when (this) {
        BlendMode.NORMAL -> PorterDuff.Mode.SRC_OVER
        BlendMode.SCREEN -> PorterDuff.Mode.SCREEN
        BlendMode.ADD -> PorterDuff.Mode.ADD
        BlendMode.MULTIPLY -> PorterDuff.Mode.MULTIPLY
    }
}
