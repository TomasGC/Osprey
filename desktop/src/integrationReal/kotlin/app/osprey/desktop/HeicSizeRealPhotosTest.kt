package app.osprey.desktop

import app.osprey.desktop.media.heicPixels
import app.osprey.desktop.media.probeHeicGroups
import app.osprey.desktop.testing.TimedTest
import app.osprey.fixtures.Photos
import org.junit.Assert.assertEquals
import org.junit.Test

/** The size the memory gate reads from a real `ffprobe` of the real HEICs, all of 4000 x 3000 (#87). */
class HeicSizeRealPhotosTest : TimedTest() {

    @Test
    fun `every real HEIC is known to have twelve million pixels before it is decoded`() {
        for (photo in Photos.heic(Photos.need())) {
            assertEquals("${photo.fileName}", 12_000_000L, heicPixels(probeHeicGroups(photo)))
        }
    }
}
