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
 * 本地工作流节点合成引擎：使用 [android.graphics.Canvas] 按拓扑顺序将 [CameraWorkflow] 的各个节点
 * 合成到拍摄照片上。所有中间图层与最终返回的位图均为与输入 `photo` 等尺寸的 `ARGB_8888`。
 */
class WorkflowEngine(private val segmenter: SubjectSegmenter, private val assets: AssetBitmaps) {

    /** 依次求值工作流节点图，最终在黑色底板上绘制输出节点并返回结果位图。 */
    fun render(photo: Bitmap, workflow: CameraWorkflow): Bitmap {
        val w = photo.width
        val h = photo.height
        val shortSide = min(w, h)
        val layers = mutableMapOf(PHOTO to photo)
        val nodesById = workflow.nodes.associateBy { it.id }
        var firstSubjectBounds: RectF? = null

        val remainingUses = workflow.nodes.flatMap { it.inputs }.groupingBy { it }.eachCount().toMutableMap()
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
            for (input in node.inputs) {
                val count = remainingUses.getValue(input) - 1
                remainingUses[input] = count
                if (count == 0 && input != workflow.output) layers.remove(input)
            }
        }

        val outputLayer = layers.getValue(workflow.output)
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.BLACK)
        canvas.drawBitmap(outputLayer, 0f, 0f, null)
        return result
    }

    /** 将 [photo] 的 RGB 色彩与 [mask] 的 Alpha 通道合并，生成透明背景的主体抠图图层。 */
    private fun maskedCopy(photo: Bitmap, mask: Bitmap): Bitmap {
        val w = photo.width
        val h = photo.height
        val photoRow = IntArray(w)
        val maskRow = IntArray(w)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) {
            photo.getPixels(photoRow, 0, w, 0, y, w, 1)
            mask.getPixels(maskRow, 0, w, 0, y, w, 1)
            for (x in photoRow.indices) {
                photoRow[x] = (maskRow[x] and 0xFF000000.toInt()) or (photoRow[x] and 0x00FFFFFF)
            }
            bitmap.setPixels(photoRow, 0, w, 0, y, w, 1)
        }
        return bitmap
    }

    /** 计算 Alpha 值高于 [threshold] 的像素外接矩形（像素闭区间转半开区间 [RectF]）。 */
    private fun boundingBox(bitmap: Bitmap, threshold: Int): RectF {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            bitmap.getPixels(pixels, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                val alpha = (pixels[x] ushr 24) and 0xFF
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

    /** 按 [AssetFit] 策略（拉伸/铺满裁剪/居中留白）将素材图适配到目标画布尺寸 [w]×[h]。 */
    private fun fitAsset(loaded: Bitmap, w: Int, h: Int, fit: AssetFit): Bitmap = when (fit) {
        AssetFit.STRETCH -> Bitmap.createScaledBitmap(loaded, w, h, true)

        AssetFit.COVER -> {
            val scale = max(w.toFloat() / loaded.width, h.toFloat() / loaded.height)
            val scaledW = ceil(loaded.width * scale).toInt().coerceAtLeast(w)
            val scaledH = ceil(loaded.height * scale).toInt().coerceAtLeast(h)
            val left = -((scaledW - w) / 2f).roundToInt().toFloat()
            val top = -((scaledH - h) / 2f).roundToInt().toFloat()
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                Canvas(it).drawBitmap(loaded, null, RectF(left, top, left + scaledW, top + scaledH), Paint(Paint.FILTER_BITMAP_FLAG))
            }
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

    /** 对主体遮罩按 `radius × shortSide` 模糊并着以 [GlowNode.color]，再乘以 [GlowNode.strength] 生成发光层。 */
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

    /** 通过双线性降采样再放大实现轻量级近似盒式模糊。 */
    private fun boxBlur(bitmap: Bitmap, radiusPx: Int): Bitmap {
        val kernel = 2 * radiusPx + 1
        val smallW = max(1, bitmap.width / kernel)
        val smallH = max(1, bitmap.height / kernel)
        val small = Bitmap.createScaledBitmap(bitmap, smallW, smallH, true)
        return Bitmap.createScaledBitmap(small, bitmap.width, bitmap.height, true)
    }

    /**
     * 将 [top] 围绕自身中心缩放 [BlendNode.scale]、旋转 [BlendNode.rotationDeg]，再平移到锚点坐标上，
     * 并按 [BlendNode.mode] 与 [BlendNode.opacity] 混合到 [base] 的副本上（若启用自然融合则走 [NaturalComposite]）。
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
            // 正片叠底模式需先把透明区域垫白，避免透明区域与底图相乘变黑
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

    /** 将工作流混合模式枚举映射为 Android PorterDuff.Mode。 */
    private fun BlendMode.toPorterDuffMode(): PorterDuff.Mode = when (this) {
        BlendMode.NORMAL -> PorterDuff.Mode.SRC_OVER
        BlendMode.SCREEN -> PorterDuff.Mode.SCREEN
        BlendMode.ADD -> PorterDuff.Mode.ADD
        BlendMode.MULTIPLY -> PorterDuff.Mode.MULTIPLY
    }
}
