package com.luma.core.model.album

import org.junit.Assert.assertEquals
import org.junit.Test

class AlbumRefTest {
    @Test
    fun routeArgsRoundTrip() {
        for (ref in listOf(AlbumRef.All, AlbumRef.Recent, AlbumRef.User(42))) {
            assertEquals(ref, AlbumRef.parse(ref.routeArg()))
        }
    }

    @Test
    fun malformedArgumentsFallBackToAll() {
        for (arg in listOf(null, "", "0", "-3", "abc", "recent ", " 5", "1.5", "9223372036854775808")) {
            assertEquals("arg=$arg", AlbumRef.All, AlbumRef.parse(arg))
        }
    }

    @Test
    fun numericArgumentIsAUserAlbum() {
        assertEquals(AlbumRef.User(7), AlbumRef.parse("7"))
    }
}
