package com.luma.core.model.media

/**
 * 根据待分享文件列表的 MIME 类型计算适用于 Android Share Intent 的聚合 MIME 类型。
 */
object ShareMime {
    // 归并多个文件的 mimeTypes：空列表默认 "image/*"，单一类型原样返回，同大类合并为 "<type>/*"，跨大类回退为 "*/*"。
    fun of(mimeTypes: List<String>): String {
        val distinct = mimeTypes.distinct()
        return when {
            distinct.isEmpty() -> "image/*"
            distinct.size == 1 -> distinct[0]
            distinct.map { it.substringBefore('/') }.distinct().size == 1 -> distinct[0].substringBefore('/') + "/*"
            else -> "*/*"
        }
    }
}
