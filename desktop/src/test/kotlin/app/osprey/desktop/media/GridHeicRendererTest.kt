package app.osprey.desktop.media

import app.osprey.desktop.testing.TimedTest
import java.nio.file.Path
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GridHeicRendererTest : TimedTest() {

    private val photo = Path.of("photo.heic")
    private val whole = byteArrayOf(1, 2, 3)
    private val composed = byteArrayOf(9, 9)
    private val gridJson = """{"stream_groups": [{"type": "Tile Grid", "components": [{"width": 100, "height": 50,
        "subcomponents": [{"stream_index": 2, "tile_horizontal_offset": 0, "tile_vertical_offset": 0}]}]}]}"""

    private class Calls {
        val commands = mutableListOf<List<String>>()
        val probed = mutableListOf<Path>()
    }

    private fun renderer(
        calls: Calls,
        probe: String?,
        turns: Int = 0,
        run: (List<String>) -> ByteArray?,
    ) = GridHeicRenderer(
        probe = { path -> calls.probed.add(path); probe },
        run = { command -> calls.commands.add(command); run(command) },
        turns = { turns },
    )

    private fun isComposed(command: List<String>) = "-filter_complex" in command

    @Test
    fun `a photo with no tile grid is rendered by the plain command alone`() {
        val calls = Calls()

        val png = renderer(calls, probe = """{"stream_groups": []}""") { whole }.render(photo)

        assertArrayEquals(whole, png)
        assertEquals(listOf(heicRenderCommand(photo, HeicOutput.PNG)), calls.commands)
        assertEquals(listOf(photo), calls.probed)
    }

    @Test
    fun `a photo that cannot be probed is rendered by the plain command alone`() {
        val calls = Calls()

        renderer(calls, probe = null) { whole }.render(photo)

        assertEquals(listOf(heicRenderCommand(photo, HeicOutput.PNG)), calls.commands)
    }

    @Test
    fun `a tile grid is composed with its tiles and its turn, and nothing else is run`() {
        val calls = Calls()

        val png = renderer(calls, probe = gridJson, turns = 3) { if (isComposed(it)) composed else whole }.render(
            photo,
        )

        assertArrayEquals(composed, png)
        assertEquals(1, calls.commands.size)
        assertEquals(heicGridCommand(photo, parseHeicGrid(gridJson)!!, 3, HeicOutput.PNG), calls.commands.single())
    }

    @Test
    fun `when the composed picture cannot be made the plain command is tried`() {
        val calls = Calls()

        val png = renderer(calls, probe = gridJson) { if (isComposed(it)) null else whole }.render(photo)

        assertArrayEquals(whole, png)
        assertEquals(listOf(true, false), calls.commands.map(::isComposed))
    }

    @Test
    fun `an 8-bit picture is asked for as BMP, composed and plain alike`() {
        val eightBit = gridJson.replace(""""type": "Tile Grid",""",
            """"type": "Tile Grid", "streams": [{"pix_fmt": "yuvj420p"}],""")
        val calls = Calls()

        renderer(calls, probe = eightBit) { null }.render(photo)

        assertEquals(
            listOf(
                heicGridCommand(photo, parseHeicGrid(eightBit)!!, 0, HeicOutput.BMP),
                heicRenderCommand(photo, HeicOutput.BMP),
            ),
            calls.commands,
        )
    }

    @Test
    fun `the size of the picture is told once, after the probe and before ffmpeg runs`() {
        val sized = gridJson.replace(""""width": 100, "height": 50,""", """"width": 4000, "height": 3000,""")
        val seen = mutableListOf<String>()
        val renderer = GridHeicRenderer(
            probe = { seen.add("probe"); sized },
            run = { seen.add("run"); null },
            turns = { 0 },
        )

        renderer.render(photo) { pixels -> seen.add("sized $pixels") }

        assertEquals(listOf("probe", "sized 12000000", "run", "run"), seen)
    }

    @Test
    fun `nothing renders when every command fails`() {
        assertNull(renderer(Calls(), probe = gridJson) { null }.render(photo))
    }
}
