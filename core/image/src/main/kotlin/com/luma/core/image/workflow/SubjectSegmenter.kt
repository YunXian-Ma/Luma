package com.luma.core.image.workflow

import android.graphics.Bitmap

/** 主体/人像分割器接口：从照片中识别人物前景；未检测到人物时抛出 `LumaException(NO_PERSON)`。 */
fun interface SubjectSegmenter {
    /** 返回与 [photo] 同尺寸的 ARGB 位图，其 Alpha 通道即为主体前景遮罩。 */
    fun matte(photo: Bitmap): Bitmap
}
