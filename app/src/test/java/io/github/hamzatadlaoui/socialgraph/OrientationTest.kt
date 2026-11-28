package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.data.DocumentTagEntity
import io.github.hamzatadlaoui.socialgraph.model.CropBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrientationTest {

    private fun assertBox(expected: CropBox, actual: CropBox) {
        assertEquals(expected.left, actual.left, 1e-5f)
        assertEquals(expected.top, actual.top, 1e-5f)
        assertEquals(expected.right, actual.right, 1e-5f)
        assertEquals(expected.bottom, actual.bottom, 1e-5f)
    }

    @Test
    fun `a photo stored sideways puts the stored top left at the upright top right`() {
        // EXIF 6: the camera wrote the pixels a quarter turn anticlockwise of how they are seen.
        assertEquals(1f to 0f, CropBox.uprightPoint(CropBox.ORIENTATION_ROTATE_90, 0f, 0f))
        assertEquals(1f to 1f, CropBox.uprightPoint(CropBox.ORIENTATION_ROTATE_90, 1f, 0f))
        assertEquals(0f to 1f, CropBox.uprightPoint(CropBox.ORIENTATION_ROTATE_270, 0f, 0f))
    }

    @Test
    fun `a box in the stored top left lands in the upright top right after a quarter turn`() {
        val stored = CropBox(0.0f, 0.0f, 0.2f, 0.4f)
        assertBox(CropBox(0.6f, 0.0f, 1.0f, 0.2f), stored.upright(CropBox.ORIENTATION_ROTATE_90))
    }

    @Test
    fun `every orientation comes back to where it started`() {
        val box = CropBox(0.1f, 0.2f, 0.45f, 0.9f)
        for (orientation in 1..8) {
            assertBox(box, box.upright(orientation).stored(orientation))
            assertBox(box, box.stored(orientation).upright(orientation))
        }
    }

    @Test
    fun `quarter turns swap the sides, mirrors and half turns do not`() {
        assertEquals(listOf(5, 6, 7, 8), (1..8).filter { CropBox.swapsSides(it) })
    }

    @Test
    fun `a whole-document tag is not moved by turning the picture`() {
        val whole = DocumentTagEntity(documentId = "d", personId = "p")
        assertEquals(whole, whole.upright(CropBox.ORIENTATION_ROTATE_90))
        assertEquals(whole, whole.stored(CropBox.ORIENTATION_ROTATE_90))
    }

    @Test
    fun `a framing square is square in pixels, whatever shape the photo`() {
        val box = CropBox.square(0.5f, 0.5f, 0.5f, imageWidth = 4000, imageHeight = 3000)
        assertEquals(box.width * 4000, box.height * 3000, 0.5f)
        assertEquals(1500f, box.height * 3000, 0.5f)
    }

    @Test
    fun `a framing square stays inside the photo when pushed past an edge`() {
        val box = CropBox.square(0.0f, 1.2f, 0.6f, imageWidth = 3000, imageHeight = 4000)
        assertTrue(box.left >= 0f && box.top >= 0f && box.right <= 1f && box.bottom <= 1f)
        assertEquals(0f, box.left, 1e-5f)
        assertEquals(1f, box.bottom, 1e-5f)
    }

    @Test
    fun `a framing square is never smaller than the minimum or bigger than the photo`() {
        val tiny = CropBox.square(0.5f, 0.5f, 0.01f, 1000, 1000)
        assertEquals(CropBox.MIN_SQUARE, tiny.width, 1e-5f)
        val huge = CropBox.square(0.5f, 0.5f, 3f, 1000, 2000)
        assertEquals(1f, huge.width, 1e-5f)
        assertEquals(0.5f, huge.height, 1e-5f)
    }
}
