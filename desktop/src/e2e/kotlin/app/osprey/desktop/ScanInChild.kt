package app.osprey.desktop

import app.osprey.actions.trash.TrashLocation
import app.osprey.controllers.VisualDupesController
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.filesystem.PathHandle
import app.osprey.desktop.media.uprightDesktopMediaMetadataReader
import app.osprey.history.RunRecorder
import app.osprey.history.openHistory
import app.osprey.jobs.JobQueue
import app.osprey.jobs.JobState
import java.io.File
import java.nio.file.Path
import kotlin.system.exitProcess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * A process for tests that need the scan alone in a JVM they set up (#87): it scans `args[0]`'s 2021 with the app's
 * real reader, controller, queue and file history in `args[1]`, then ends.
 */
fun main(args: Array<String>) {
    val library = Path.of(args[0])
    val jobs = JobQueue(CoroutineScope(SupervisorJob() + Dispatchers.IO), RunRecorder(openHistory(File(args[1]))))
    val visual = VisualDupesController(
        DesktopFileSystemRepository(),
        uprightDesktopMediaMetadataReader(),
        jobs,
        { library.toString() },
        scanWorkers = scanWorkers(),
    ) { TrashLocation(PathHandle(library), "2021") }
    visual.onScan(PathHandle(library.resolve("2021")), "2021")
    runBlocking { jobs.entries.first { all -> all.isNotEmpty() && all.all { it.state is JobState.Finished } } }
    exitProcess(0)
}
