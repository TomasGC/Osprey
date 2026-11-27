package app.osprey.desktop.media

import app.osprey.desktop.testing.TimedTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeicPictureSizeTest : TimedTest() {

    private val grid = """{"stream_groups": [{"type": "Tile Grid", "components": [{"width": 4000, "height": 3000,
        "subcomponents": [{"stream_index": 0}]}]}], "streams": [{"width": 512, "height": 512}]}"""

    @Test
    fun `a tile grid gives the size of the whole picture, not of a tile`() {
        assertEquals(12_000_000L, heicPixels(grid))
    }

    @Test
    fun `without a grid the largest stream is the picture`() {
        val probe = """{"stream_groups": [], "streams": [{"width": 320, "height": 240},
            {"width": 16320, "height": 12240}, {"codec_type": "data"}]}"""

        assertEquals(199_756_800L, heicPixels(probe))
    }

    @Test
    fun `a probe that tells no size gives none`() {
        for (probe in listOf(null, "", "not json", "{}", """{"streams": []}""", """{"streams": [{}]}""",
            """{"streams": [1]}""")) {
            assertNull("$probe", heicPixels(probe))
        }
    }
}
