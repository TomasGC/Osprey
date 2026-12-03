package app.osprey.actions.reorg

import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.jobs.JobControl
import app.osprey.jobs.NoJobControl
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.media.MediaDate
import app.osprey.media.MediaDateSource
import app.osprey.settings.InputMode
import java.time.LocalDateTime

/** A library and a Move input holding duplicate pairs, with helpers to look at the library's Reorg Trash. */
class DuplicateCase(ignoreCase: Boolean = false) {

    val fs = FakeFileSystemRepository(ignoreCase)
    private val reader = FakeMediaMetadataReader()
    private val output = fs.addFolder(fs.root, "Library")
    private val camera = fs.addFolder(fs.root, "Camera")

    /** The same photo, taken in [year], in the library and in the input. */
    fun pair(year: Int, name: String) {
        val content = "$year $name".toByteArray()
        listOf(fs.createFolder(output, year.toString()), fs.createFolder(camera, year.toString())).forEach {
            val handle = fs.addFile(it, name, content)
            reader.setCaptureDateTime(handle, MediaDate(LocalDateTime.of(year, 6, 15, 12, 0), MediaDateSource.EXIF))
        }
    }

    fun plan(): ReorgPlan =
        ReorgPlanner(fs, reader).plan(output, listOf(ReorgSource(camera, "Camera", InputMode.MOVE)))

    /** Trashes the unticked sides of every pair through [using]: one side, unless both are unticked. */
    fun settle(
        plan: ReorgPlan,
        using: FileSystemRepository,
        keepInput: Boolean,
        control: JobControl = NoJobControl,
        keepLibrary: Boolean = !keepInput,
    ): ReorgResult {
        val choices = plan.duplicates.map { DuplicateChoice(it, keepInput, keepLibrary) }
        return ReorgPlanner(using, reader).apply(plan, output, choices, control)
    }

    fun trashNames(year: Int): Set<String> =
        reorgFolder(year)?.let { folder -> fs.list(folder).map { it.name }.toSet() }.orEmpty()

    fun trashText(year: Int, name: String): String =
        String(fs.readBytes(fs.list(checkNotNull(reorgFolder(year))).single { it.name == name }.handle))

    /** Another app drops [name] into the year's Reorg Trash. */
    fun intrude(year: Int, name: String) {
        fs.addFile(checkNotNull(reorgFolder(year)), name, ANOTHER_APP.toByteArray())
    }

    /** Another app empties the year's Reorg Trash and removes the folder. */
    fun deleteTrashFolder(year: Int) {
        val folder = checkNotNull(reorgFolder(year))
        fs.list(folder).forEach { fs.delete(it.handle) }
        fs.deleteEmptyFolder(folder)
    }

    private fun reorgFolder(year: Int): FileHandle? {
        var current = output
        for (segment in listOf("Trash", year.toString(), "Reorg")) {
            current = fs.list(current).firstOrNull { it.isDirectory && it.name == segment }?.handle ?: return null
        }
        return current
    }

    companion object {
        const val ANOTHER_APP = "another app"
    }
}
