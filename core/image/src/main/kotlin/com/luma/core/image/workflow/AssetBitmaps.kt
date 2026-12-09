package com.luma.core.image.workflow

import android.graphics.Bitmap

/** 工作流合成专用的静态资源位图加载接口；文件缺失或不可读时实现类应抛出 `LumaException(READ_FAILED)`。 */
fun interface AssetBitmaps {
    /** 按最长边不超过 [maxSide] 解码指定资源 ID 对应的位图。 */
    fun load(assetId: Long, maxSide: Int): Bitmap
}
