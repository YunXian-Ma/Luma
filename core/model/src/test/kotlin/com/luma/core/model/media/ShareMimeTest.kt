package com.luma.core.model.media

import org.junit.Assert.assertEquals
import org.junit.Test

class ShareMimeTest {
    @Test
    fun emptyDefaultsToImages() = assertEquals("image/*", ShareMime.of(emptyList()))

    @Test
    fun singleTypeIsKept() = assertEquals("image/gif", ShareMime.of(listOf("image/gif", "image/gif")))

    @Test
    fun sameFamilyBecomesWildcard() = assertEquals("image/*", ShareMime.of(listOf("image/jpeg", "image/png", "image/gif")))

    @Test
    fun mixedFamiliesShareAnything() = assertEquals("*/*", ShareMime.of(listOf("image/jpeg", "video/mp4")))
}
