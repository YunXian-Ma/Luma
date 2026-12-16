package com.luma.core.data.repository

/**
 * 清理逻辑共用的孤立文件筛选器：只要磁盘文件仍被媒体库（[knownMedia]）或工作流资源表（[knownAssets]）
 * 中的任意记录引用，即予保留；其余文件均视为写入/删除中断遗留的孤立文件。
 */
object OrphanFiles {
    /** 从已存储文件路径列表中筛选出未被任何已知集合引用的路径。 */
    fun select(stored: List<String>, knownMedia: Set<String>, knownAssets: Set<String>): List<String> =
        stored.filterNot { it in knownMedia || it in knownAssets }
}
