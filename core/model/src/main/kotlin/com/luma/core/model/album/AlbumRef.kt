package com.luma.core.model.album

/**
 * 画廊当前展示的相册引用：全部照片集、最近活跃照片集，或指定的用户自定义相册。
 */
sealed interface AlbumRef {
    /** 全部照片集虚拟相册。 */
    data object All : AlbumRef
    /** 最近活跃照片集虚拟相册（时间窗口由 [RecentWindow] 定义）。 */
    data object Recent : AlbumRef
    /** 用户创建的实体相册，[id] 对应数据库中的相册主键。 */
    data class User(val id: Long) : AlbumRef

    /** 转换为导航路由参数：`"all"`、`"recent"` 或相册 `id` 字符串。 */
    fun routeArg(): String = when (this) {
        All -> "all"
        Recent -> "recent"
        is User -> id.toString()
    }

    companion object {
        /** 解析导航路由参数；未知或非法输入统一回退到 [All]。 */
        fun parse(arg: String?): AlbumRef = when (arg) {
            null, "all" -> All
            "recent" -> Recent
            else -> arg.toLongOrNull()?.takeIf { it > 0 }?.let(::User) ?: All
        }
    }
}
