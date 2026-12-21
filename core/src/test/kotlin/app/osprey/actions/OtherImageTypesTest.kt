package app.osprey.actions

import app.osprey.actions.reorg.ReorgPlanner
import app.osprey.actions.reorg.ReorgSource
import app.osprey.actions.standardize.StandardizePlanner
import app.osprey.actions.trash.TrashLocation
import app.osprey.actions.visual.moveUncheckedToTrash
import app.osprey.actions.visual.VisualDupePlanner
import app.osprey.actions.visual.noisePixelBuffer
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.media.MediaDate
import app.osprey.media.MediaDateSource
import app.osprey.settings.InputMode
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

private val NEWER_TYPES = listOf(".webp", ".avif", ".tif", ".tiff", ".WEBP", ".Tiff")
private val CAPTURED = MediaDate(LocalDateTime.of(2018, 6, 15, 12, 30, 45), MediaDateSource.EXIF)

private fun captured(second: Int) = MediaDate(LocalDateTime.of(2018, 6, 15, 12, 30, second), MediaDateSource.EXIF)

/** What each action does with a WebP, an AVIF and a TIFF photo: the same as with a JPEG (#62). */
class OtherImageTypesTest {

    private val fs = FakeFileSystemRepository()
    private val reader = FakeMediaMetadataReader()

    @Test
    fun `Reorg files each type under the year of its capture date`() {
        val output = fs.addFolder(fs.root, "Library")
        val camera = fs.addFolder(fs.root, "Camera")
        val names = NEWER_TYPES.mapIndexed { index, type -> "photo$index$type" }
        names.forEach { reader.setCaptureDateTime(fs.addFile(camera, it, it.toByteArray()), CAPTURED) }

        val items = ReorgPlanner(fs, reader).plan(output, listOf(ReorgSource(camera, "Camera", InputMode.COPY))).items

        assertEquals(names.toSet(), items.map { it.destName }.toSet())
        assertEquals(setOf(2018), items.map { it.year }.toSet())
    }

    @Test
    fun `Standardize names each type after its capture date, with the IMG prefix and its own extension`() {
        NEWER_TYPES.forEachIndexed { index, extension ->
            reader.setCaptureDateTime(fs.addFile(fs.root, "photo$extension"), captured(second = index))
        }

        val renames = StandardizePlanner(fs, reader).plan(fs.root).renames

        assertEquals(
            NEWER_TYPES.mapIndexed { index, extension -> "IMG_2018-06-15_12-30-0$index$extension" },
            renames.sortedBy { it.dateTime }.map { it.targetName },
        )
        assertEquals(setOf(MediaDateSource.EXIF), renames.map { it.source }.toSet())
    }

    @Test
    fun `Visual Dupes compares each type, so the same picture saved in two types is one group`() {
        val frame = noisePixelBuffer(seed = 1)
        listOf("a.webp", "b.avif", "c.tif", "d.TIFF").forEach { reader.setFrame(fs.addFile(fs.root, it), frame) }
        reader.setFrame(fs.addFile(fs.root, "other.webp"), noisePixelBuffer(seed = 2))

        val plan = VisualDupePlanner(fs, reader).plan(fs.root)

        assertEquals(setOf("a.webp", "b.avif", "c.tif", "d.TIFF"), plan.groups.single().map { it.name }.toSet())
    }

    @Test
    fun `Visual Dupes lists a type whose picture cannot be decoded as unreadable and still compares the others`() {
        val frame = noisePixelBuffer(seed = 1)
        reader.setFrame(fs.addFile(fs.root, "a.jpg"), frame)
        reader.setFrame(fs.addFile(fs.root, "b.webp"), frame)
        fs.addFile(fs.root, "c.avif")

        val plan = VisualDupePlanner(fs, reader).plan(fs.root)

        assertEquals(listOf("c.avif"), plan.unreadable)
        assertEquals(setOf("a.jpg", "b.webp"), plan.groups.single().map { it.name }.toSet())
    }

    @Test
    fun `Visual Dupes leaves a photo it could not decode where it is when the others are moved`() {
        val frame = noisePixelBuffer(seed = 1)
        reader.setFrame(fs.addFile(fs.root, "a.jpg"), frame)
        reader.setFrame(fs.addFile(fs.root, "b.webp"), frame)
        fs.addFile(fs.root, "c.avif")
        val group = VisualDupePlanner(fs, reader).plan(fs.root).groups.single()

        moveUncheckedToTrash(fs, TrashLocation(fs.root, "2019"), fs.root, group, setOf("a.jpg"))

        assertEquals(setOf("a.jpg", "c.avif", "Trash"), fs.list(fs.root).map { it.name }.toSet())
    }
}
