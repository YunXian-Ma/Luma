package com.luma.core.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class OrphanFilesTest {
    @Test
    fun assetFilesAreNotOrphans() {
        val stored = listOf("assets/a.png", "outputs/x.jpg")
        val orphans = OrphanFiles.select(stored, knownMedia = emptySet(), knownAssets = setOf("assets/a.png"))
        assertEquals(listOf("outputs/x.jpg"), orphans)
    }

    @Test
    fun unknownFilesAreOrphans() {
        val stored = listOf("assets/a.png", "outputs/x.jpg", "originals/y.jpg")
        val orphans = OrphanFiles.select(
            stored,
            knownMedia = setOf("originals/y.jpg"),
            knownAssets = setOf("assets/a.png"),
        )
        assertEquals(listOf("outputs/x.jpg"), orphans)
    }
}
