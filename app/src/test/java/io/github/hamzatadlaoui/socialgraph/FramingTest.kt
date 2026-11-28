package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.model.CropBox
import io.github.hamzatadlaoui.socialgraph.model.Framing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FramingTest {

    private val delta = 1e-4f

    @Test
    fun `a wide picture fills the width`() {
        val (width, height) = Framing.fit(ratio = 2f, maxWidth = 400f, maxHeight = 500f)
        assertEquals(400f, width, delta)
        assertEquals(200f, height, delta)
    }

    @Test
    fun `a tall picture is capped in height and drawn narrower, keeping its shape`() {
        // A phone screenshot, 1080 by 2408, on a 400-wide page with 500 to spare.
        val ratio = 1080f / 2408f
        val (width, height) = Framing.fit(ratio, maxWidth = 400f, maxHeight = 500f)
        assertEquals(500f, height, delta)
        assertEquals(500f * ratio, width, delta)
        assertTrue(width < 400f)
    }

    @Test
    fun `nothing to fit into fits nothing`() {
        assertEquals(0f to 0f, Framing.fit(1f, 0f, 100f))
        assertEquals(0f to 0f, Framing.fit(0f, 100f, 100f))
    }

    @Test
    fun `framing a tag starts centred on it and holds all of it`() {
        // A tall tag round a face in a 1000 by 800 picture: 100 by 200 pixels.
        val tag = CropBox(0.2f, 0.25f, 0.3f, 0.5f)
        val start = Framing.around(tag, 1000, 800, room = 1f)
        assertEquals(0.25f, start.centreX, delta)
        assertEquals(0.375f, start.centreY, delta)
        // The longer side (200 px) as a share of the shorter side of the picture (800).
        assertEquals(0.25f, start.side, delta)

        val square = CropBox.square(start.centreX, start.centreY, start.side, 1000, 800)
        assertTrue(square.left <= tag.left + delta && square.right >= tag.right - delta)
        assertTrue(square.top <= tag.top + delta && square.bottom >= tag.bottom - delta)
    }

    @Test
    fun `a tag gets a little room round it by default`() {
        val tight = Framing.around(CropBox(0.4f, 0.4f, 0.6f, 0.6f), 1000, 1000, room = 1f)
        val roomy = Framing.around(CropBox(0.4f, 0.4f, 0.6f, 0.6f), 1000, 1000)
        assertTrue(roomy.side > tight.side)
    }

    @Test
    fun `a tiny tag still starts at the smallest square there is, a huge one at the whole picture`() {
        assertEquals(CropBox.MIN_SQUARE, Framing.around(CropBox(0.5f, 0.5f, 0.51f, 0.51f), 1000, 1000).side, delta)
        assertEquals(1f, Framing.around(CropBox(0f, 0f, 1f, 1f), 1000, 1000).side, delta)
    }

    @Test
    fun `an empty tag falls back to the usual start`() {
        assertEquals(Framing.DEFAULT, Framing.around(CropBox.EMPTY, 1000, 1000))
    }

    @Test
    fun `a face found starts the square on the face, a little below the eyes, head and all`() {
        // Eyes 60 px apart, between them at (300, 200), in a 600 by 900 portrait.
        val start = Framing.aroundFace(eyesX = 300f, eyesY = 200f, eyesDistance = 60f, imageWidth = 600, imageHeight = 900)
        assertEquals(0.5f, start.centreX, delta)
        assertTrue(start.centreY > 200f / 900f)
        // Four eye-distances (240 px) of a 600 px shorter side.
        assertEquals(0.4f, start.side, delta)
    }

    @Test
    fun `no face or no picture gives the usual start`() {
        assertEquals(Framing.DEFAULT, Framing.aroundFace(10f, 10f, 0f, 600, 900))
        assertEquals(Framing.DEFAULT, Framing.aroundFace(10f, 10f, 5f, 0, 900))
    }
}
