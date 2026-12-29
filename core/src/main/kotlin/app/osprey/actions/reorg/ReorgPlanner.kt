package app.osprey.actions.reorg

import app.osprey.actions.DateResolution
import app.osprey.actions.MissingToolCollector
import app.osprey.actions.logLinesOf
import app.osprey.actions.resolveDate
import app.osprey.filesystem.FileEntry
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.filesystem.failureReason
import app.osprey.jobs.JobControl
import app.osprey.jobs.NoJobControl
import app.osprey.jobs.forEachUntilStopped
import app.osprey.jobs.recordResult
import app.osprey.media.MediaMetadataReader
import app.osprey.settings.InputMode
import app.osprey.text.Message
import java.time.LocalDateTime

/**
 * Gathers the images and videos of the input folders, and the misfiled ones of the output, into
 * `<output>/<year>/`. The year comes from [resolveDate], the resolution every action shares.
 * Move is copy, verify, delete: a source is deleted only once the copy has the same size and the
 * same content, so an interruption can leave a file twice but never zero times.
 */
class ReorgPlanner(
    private val fs: FileSystemRepository,
    private val mediaMetadataReader: MediaMetadataReader,
) {

    /**
     * Reads [output] and every reachable input; nothing on disk changes. An input with no folder
     * is listed as unreachable and skipped. An input file whose content is already in the output,
     * or already planned from an earlier input, is listed and skipped. A file that cannot be read, or whose content
     * cannot be read to be compared (#195), is listed and neither planned nor compared. [control] is told which file is
     * next and asked between two files whether to stop; a stopped scan returns what it had so far.
     */
    fun plan(
        output: FileHandle,
        sources: List<ReorgSource>,
        control: JobControl = NoJobControl,
    ): ReorgPlan {
        val outputFiles = scanMedia(fs, output)
        val reachable = sources.mapNotNull { s -> s.folder?.let { s to it } }
        val visits = outputFiles.map { Visit(it, null) } +
            reachable.flatMap { (source, folder) -> scanMedia(fs, folder).map { Visit(it, source) } }
        // Filled as the output's files are visited, before any input, so that one that cannot be read is never hashed.
        val known = ContentIndex(fs)
        val library = outputFiles.associateBy { it.entry.handle }
        val names = DestinationNames(fs, output)
        val items = mutableListOf<ReorgItem>()
        val alreadyInOutput = mutableListOf<String>()
        val duplicates = mutableListOf<ReorgDuplicate>()
        val undated = mutableListOf<String>()
        val unreadable = mutableListOf<String>()
        val waiting = MissingToolCollector()

        control.forEachUntilStopped(visits, Visit::label) { visit ->
            val resolution = resolve(visit.file.entry)
            if (resolution == DateResolution.Unreadable) {
                unreadable += visit.label
                return@forEachUntilStopped
            }
            if (resolution is DateResolution.ToolMissing) {
                waiting.add(resolution.tool, visit.label)
                return@forEachUntilStopped
            }
            val year = resolution.dateTime?.year
            val source = visit.source
            if (source == null) known.add(visit.file.entry)
            val twin = if (source == null) null else known.firstMatch(visit.file.entry)
            if (visit.file.entry.handle in known.unhashable) return@forEachUntilStopped
            val moveTwin = moveTwin(source, twin, library)
            when {
                moveTwin != null ->
                    duplicates += ReorgDuplicate(
                        source = moveTwin.first.label,
                        input = visit.file.asSide(visit.label, year?.toString().orEmpty(), resolution.dateTime),
                        library = moveTwin.second.asSide(
                            moveTwin.second.relativePath,
                            moveTwin.second.folders.firstOrNull().orEmpty(),
                            dateOf(moveTwin.second.entry),
                        ),
                    )
                twin != null -> alreadyInOutput += visit.label
                year == null -> undated += visit.label
                source != null -> {
                    known.add(visit.file.entry)
                    val operation = if (source.mode == InputMode.MOVE) ReorgOperation.MOVE else ReorgOperation.COPY
                    items += item(visit.file, visit.label, operation, year, names)
                }
                visit.file.folders != listOf(year.toString()) ->
                    items += item(visit.file, visit.label, ReorgOperation.REFILE, year, names)
            }
        }
        settleUnhashable(known, visits.associate { it.file.entry.handle to it.label }, items, unreadable)
        val unreachable = sources.filter { it.folder == null }.map { it.label }
        return ReorgPlan(items, alreadyInOutput, duplicates, undated, unreachable, unreadable, waiting.result())
    }

    private fun resolve(entry: FileEntry): DateResolution =
        resolveDate(fs, entry.handle, entry.name, mediaMetadataReader)

    private fun dateOf(entry: FileEntry): LocalDateTime? = resolve(entry).dateTime

    private fun item(
        file: ScannedFile,
        label: String,
        operation: ReorgOperation,
        year: Int,
        names: DestinationNames,
    ): ReorgItem {
        val destName = names.reserve(year, file.entry.name)
        val note = if (destName != file.entry.name) "(renamed, name collision)" else ""
        return ReorgItem(file.entry.handle, label, file.entry.sizeBytes, operation, year, destName, note)
    }

    /**
     * Logs one line per item (`COPY`, `MOVE` or `REFILE`), then the files skipped, left undated or unreadable and
     * the inputs that could not be read. Returns the item count.
     */
    fun describe(plan: ReorgPlan, log: (Message) -> Unit): Int {
        for (item in plan.items) {
            val suffix = if (item.note.isNotEmpty()) Message.of("line.collision") else Message.Text("")
            log(Message.of("line.reorg", item.operation.word, item.label, item.year.toString(), item.destName, suffix))
        }
        plan.duplicates.forEach {
            log(Message.of("line.duplicate", it.input.label, it.library.label))
        }
        plan.alreadyInOutput.forEach { log(Message.of("line.skipInOutput", it)) }
        plan.undated.forEach { log(Message.of("line.undated", it)) }
        logLinesOf(plan.missingTool).forEach(log)
        plan.unreadable.forEach { log(Message.of("line.unreadable", it)) }
        plan.unreachable.forEach { log(Message.of("line.unreachable", it)) }
        return plan.items.size
    }

    /**
     * Performs exactly [plan]. A file that fails is left as it was and reported; the rest carry on.
     * [control] is asked before each file, so stopping never interrupts one in the middle.
     */
    fun apply(plan: ReorgPlan, output: FileHandle, control: JobControl = NoJobControl): ReorgResult {
        val counts = mutableMapOf<ReorgOperation, Int>()
        val failures = mutableListOf<ReorgFailure>()
        val yearFolders = mutableMapOf<Int, FileHandle>()
        val finished = control.forEachUntilStopped(plan.items, ReorgItem::label) { item ->
            val failure = attempt(item) {
                perform(item, yearFolders.getOrPut(item.year) { fs.createFolder(output, item.year.toString()) })
            }
            control.recordResult(item.label, failure?.reason, item.doneMessage())
            if (failure == null) counts.merge(item.operation, 1, Int::plus) else failures += failure
        }
        return ReorgResult(
            copied = counts[ReorgOperation.COPY] ?: 0,
            moved = counts[ReorgOperation.MOVE] ?: 0,
            refiled = counts[ReorgOperation.REFILE] ?: 0,
            trashed = 0,
            failures = failures,
            cancelled = !finished,
        )
    }

    /**
     * [apply] for [plan], then the Trash side of [choices]: every unticked file of a duplicate pair (#91). A planned
     * refile of a library file that goes to the Trash is dropped, so it can never fail on a file that moved away.
     */
    fun apply(
        plan: ReorgPlan,
        output: FileHandle,
        choices: List<DuplicateChoice>,
        control: JobControl,
    ): ReorgResult {
        val trashedLibrary = choices.filterNot { it.keepLibrary }.map { it.duplicate.library.handle }.toSet()
        val (dropped, kept) = plan.items.partition {
            it.operation == ReorgOperation.REFILE && it.source in trashedLibrary
        }
        val base = apply(plan.copy(items = kept), output, control)
        if (base.cancelled) return base
        val outcome = DuplicateTrasher(fs, output).trash(choices, dropped.map { it.source }.toSet(), control)
        return base.copy(
            trashed = outcome.trashed,
            failures = base.failures + outcome.failures,
            cancelled = !outcome.finished,
        )
    }

    private fun ReorgItem.doneMessage(): Message {
        val key = when (operation) {
            ReorgOperation.COPY -> "reorg.copied"
            ReorgOperation.MOVE -> "reorg.moved"
            ReorgOperation.REFILE -> "reorg.refiled"
        }
        return Message.of(key, year.toString(), destName)
    }

    private fun perform(item: ReorgItem, dest: FileHandle) {
        when (item.operation) {
            ReorgOperation.REFILE -> fs.move(item.source, dest, item.destName)
            ReorgOperation.COPY -> fs.copyTo(item.source, dest, item.destName)
            ReorgOperation.MOVE -> fs.moveVerified(item.source, item.sizeBytes, dest, item.destName)
        }
    }

    private fun attempt(item: ReorgItem, action: () -> Unit): ReorgFailure? =
        failureReason(action)?.let { ReorgFailure(item.label, it) }

    /** A file found while planning: [source] is the input it came from, or null for a file of the output. */
    private class Visit(val file: ScannedFile, val source: ReorgSource?) {
        val label: String get() = if (source == null) file.relativePath else "${source.label}/${file.relativePath}"
    }
}

/** The pair for the user to settle: a Move input whose file is already in the library. */
private fun moveTwin(
    source: ReorgSource?,
    twin: FileHandle?,
    library: Map<FileHandle, ScannedFile>,
): Pair<ReorgSource, ScannedFile>? =
    source?.takeIf { it.mode == InputMode.MOVE }?.let { move -> twin?.let { library[it] }?.let { move to it } }

/**
 * A file whose content could not be read to be compared is listed as unreadable, once, and nothing stays planned for
 * it, not even the refile of a library file found earlier (#195).
 */
private fun settleUnhashable(
    known: ContentIndex,
    labels: Map<FileHandle, String>,
    items: MutableList<ReorgItem>,
    unreadable: MutableList<String>,
) {
    unreadable += known.unhashable.map { labels.getValue(it) }.filterNot(unreadable::contains)
    items.removeAll { it.source in known.unhashable }
}
