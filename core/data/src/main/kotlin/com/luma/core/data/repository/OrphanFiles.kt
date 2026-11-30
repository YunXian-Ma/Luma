package com.luma.core.data.repository

/**
 * Orphan file selection shared by cleanup: a stored file is kept when some record (media library
 * or camera_asset) still points to it; everything else is a leftover from an interrupted write.
 */
object OrphanFiles {
    fun select(stored: List<String>, knownMedia: Set<String>, knownAssets: Set<String>): List<String> =
        stored.filterNot { it in knownMedia || it in knownAssets }
}
