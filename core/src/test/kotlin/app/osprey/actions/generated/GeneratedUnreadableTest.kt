package app.osprey.actions.generated

import app.osprey.actions.dates.DatesPlanner
import app.osprey.actions.reorg.ReorgPlanner
import app.osprey.actions.reorg.ReorgSource
import app.osprey.actions.standardize.StandardizePlanner
import app.osprey.filesystem.FaultyFileSystemRepository
import app.osprey.settings.InputMode
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

private const val LOCKED_EVERY = 3

/**
 * Generated mixes in which some files cannot be read (#192). A locked file is one no date comes from inside: a reader
 * that gave one has read the file.
 */
class GeneratedUnreadableTest {

    private class Locked(mix: List<FileSpec>) {
        val lib = MixedFolder()
        val camera = lib.fs.addFolder(lib.root, "Camera")
        val handles = mix.associate { it.id to lib.add(camera, it) }
        private val unread = mix.filter { it.id % LOCKED_EVERY == 0 && it.metadata == SpecMetadata.None }
            .filterNot { it.name.endsWith(".txt") }
        private val lockedHandles = unread.map { handles.getValue(it.id) }.toSet()
        val fs = FaultyFileSystemRepository(lib.fs).apply {
            failRead = { if (it in lockedHandles) IOException("gone") else null }
        }
        val names = unread.map { it.name }.toSet()

        fun stillThere(): Set<String> = lib.fs.list(camera).map { it.name }.toSet().intersect(names)
    }

    @Test
    fun `Dates never fixes a file that cannot be read`() = GeneratedMixes.check { mix ->
        val run = Locked(mix)

        val plan = DatesPlanner(run.fs, run.lib.reader).plan(run.camera)

        assertEquals(run.names, plan.unreadable.map { it.name }.toSet())
        val planned = plan.fixes.map { it.name } + plan.unfixable.map { it.name }
        assertEquals(emptySet<String>(), planned intersect run.names)
    }

    @Test
    fun `Standardize never renames a file that cannot be read, on the first run or the next`() =
        GeneratedMixes.check { mix ->
            val run = Locked(mix)
            val planner = StandardizePlanner(run.fs, run.lib.reader)

            planner.apply(planner.plan(run.camera))
            run.lib.readMetadataFromContent(mix)
            val second = planner.plan(run.camera)

            assertEquals(run.names, run.stillThere())
            assertEquals(run.names, second.unreadable.map { it.name }.toSet())
            assertEquals(emptyList<String>(), second.renames.map { it.sourceName })
        }

    @Test
    fun `Reorg never moves a file that cannot be read, on the first run or the next`() =
        GeneratedMixes.check { mix ->
            val run = Locked(mix)
            val output = run.lib.fs.addFolder(run.lib.root, "Library")
            val sources = listOf(ReorgSource(run.camera, "Camera", InputMode.MOVE))
            val planner = ReorgPlanner(run.fs, run.lib.reader)

            planner.apply(planner.plan(output, sources), output)
            run.lib.readMetadataFromContent(mix)
            val second = planner.plan(output, sources)

            assertEquals(run.names, run.stillThere())
            assertEquals(run.names.map { "Camera/$it" }.toSet(), second.unreadable.toSet())
            assertEquals(emptyList<String>(), second.items.map { it.label })
        }
}
