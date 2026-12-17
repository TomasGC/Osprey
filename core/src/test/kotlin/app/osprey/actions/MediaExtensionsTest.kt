package app.osprey.actions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaExtensionsTest {

    @Test
    fun `a HEIC photo is a heic or a heif file`() {
        assertEquals(setOf(".heic", ".heif"), heicExtensions)
    }

    @Test
    fun `the image extensions are jpg, jpeg, png, webp, avif, tif, tiff and the HEIC ones`() {
        assertEquals(
            setOf(".jpg", ".jpeg", ".png", ".webp", ".avif", ".tif", ".tiff", ".heic", ".heif"),
            imageExtensions,
        )
    }

    @Test
    fun `a WebP, an AVIF and a TIFF photo are not HEIC ones`() {
        assertTrue(heicExtensions.intersect(setOf(".webp", ".avif", ".tif", ".tiff")).isEmpty())
    }

    @Test
    fun `no image extension is also a video extension`() {
        assertTrue(imageExtensions.intersect(videoExtensions).isEmpty())
    }
}
