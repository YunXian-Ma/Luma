package com.luma.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GenieMathTest {
    private val from = GenieBox(0f, 0f, 1080f, 2400f)
    private val to = GenieBox(36f, 100f, 122f, 122f)

    private fun row(mesh: FloatArray, r: Int, cols: Int = GenieMath.COLS): List<Pair<Float, Float>> =
        (0..cols).map { c -> val i = (r * (cols + 1) + c) * 2; mesh[i] to mesh[i + 1] }

    @Test
    fun startsAsTheSourceRectangle() {
        val mesh = GenieMath.mesh(0f, from, to)
        assertEquals(0f to 0f, row(mesh, 0).first())
        assertEquals(1080f to 2400f, row(mesh, GenieMath.ROWS).last())
    }

    @Test
    fun endsInsideTheTargetIcon() {
        val mesh = GenieMath.mesh(1f, from, to)
        for (i in mesh.indices step 2) {
            assertTrue(mesh[i] in 35.9f..158.1f)
            assertTrue(mesh[i + 1] in 99.9f..222.1f)
        }
    }

    @Test
    fun narrowsTheEdgeNearTheTargetFirst() {
        val mesh = GenieMath.mesh(0.45f, from, to)
        val top = row(mesh, 0).let { it.last().first - it.first().first }
        val bottom = row(mesh, GenieMath.ROWS).let { it.last().first - it.first().first }
        assertTrue("top $top should be narrower than bottom $bottom", top < bottom)
    }
}
