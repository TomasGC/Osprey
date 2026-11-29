package app.osprey.desktop.media

import java.nio.file.Path

/**
 * A [HeicRenderer] that composes the tile grid of a photo itself when it has one, so that an ffmpeg which decodes only
 * the first tile still shows the whole picture. A photo with no grid, or whose composition fails, goes to the plain
 * command, as before. [probe] answers ffprobe's stream groups, [run] runs an ffmpeg command and [turns] gives the
 * photo's `irot`: seams, so that each decision can be tested without a binary.
 */
class GridHeicRenderer(
    private val probe: (Path) -> String?,
    private val run: (List<String>) -> ByteArray?,
    private val turns: (Path) -> Int,
) : HeicRenderer {

    override fun render(path: Path): ByteArray? = render(path) {}

    override fun render(path: Path, sized: (pixels: Long?) -> Unit): ByteArray? {
        val probed = probe(path)
        sized(heicPixels(probed))
        val output = heicOutputFor(probed)
        val composed = probed?.let(::parseHeicGrid)?.let { run(heicGridCommand(path, it, turns(path), output)) }
        return composed ?: run(heicRenderCommand(path, output))
    }
}
