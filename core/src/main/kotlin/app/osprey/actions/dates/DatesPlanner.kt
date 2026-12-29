package app.osprey.actions.dates

import app.osprey.text.Message
import app.osprey.actions.DateResolution
import app.osprey.actions.displayName
import app.osprey.actions.MissingToolCollector
import app.osprey.actions.logLinesOf
import app.osprey.actions.resolveDate
import app.osprey.filesystem.FileEntry
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.filesystem.FileTimestamps
import app.osprey.history.stateOf
import app.osprey.jobs.JobControl
import app.osprey.jobs.NoJobControl
import app.osprey.jobs.applyToFile
import app.osprey.jobs.forEachUntilStopped
import app.osprey.media.MediaDateSource
import app.osprey.media.MediaMetadataReader
import java.time.ZoneId

/**
 * Resolves the best-known capture datetime for every file directly inside `root`: EXIF/video-
 * container metadata first (via [MediaMetadataReader]), a date parsed from the filename
 * otherwise. A straight re-platform of the POC's `plan_dates`/`describe_dates` — applying the
 * resolved date to the actual filesystem (including Windows' separate Created-time) is
 * explicitly deferred to `:desktop`/`:android`'s real `FileSystemRepository.writeTimestamps`.
 */
class DatesPlanner(
    private val fs: FileSystemRepository,
    private val mediaMetadataReader: MediaMetadataReader,
) {

    /**
     * Scans `root`'s immediate files — subfolders are never touched, since
     * they simply aren't files. Each file's date is resolved via [resolveDate]; one that
     * resolves neither way ends up in [DatesPlan.unfixable], one that cannot be read in [DatesPlan.unreadable].
     */
    fun plan(root: FileHandle, control: JobControl = NoJobControl): DatesPlan {
        val fixes = mutableListOf<DatesFix>()
        val unfixable = mutableListOf<FileEntry>()
        val unreadable = mutableListOf<FileEntry>()
        val waiting = MissingToolCollector()
        control.forEachUntilStopped(fs.list(root).filterNot { it.isDirectory }, FileEntry::name) { entry ->
            when (val resolution = resolveDate(fs, entry.handle, entry.name, mediaMetadataReader)) {
                is DateResolution.Dated -> with(resolution.date) {
                    fixes += DatesFix(entry.handle, entry.name, dateTime, source, entry.sizeBytes)
                }
                DateResolution.Undated -> unfixable += entry
                DateResolution.Unreadable -> unreadable += entry
                is DateResolution.ToolMissing -> waiting.add(resolution.tool, entry.name)
            }
        }
        return DatesPlan(fixes, unfixable, unreadable, waiting.result())
    }

    /**
     * Sets the created and modified time of every file in [plan] to its resolved date, read as local time in
     * [zone], and returns how many it set. [control] can stop it between two files. A platform that cannot write
     * timestamps (Android's file system) ignores the call, so the count is then the files it asked about and the
     * recorded "after" dates are the unchanged ones. A file the file system refuses is recorded as failed and the
     * next one still gets its date (#79).
     */
    fun apply(plan: DatesPlan, zone: ZoneId = ZoneId.systemDefault(), control: JobControl = NoJobControl): Int {
        var fixed = 0
        control.forEachUntilStopped(plan.fixes, DatesFix::name) { fix ->
            val worked = control.applyToFile(fix.name) {
                before = fs.stateOf(fix.entry, fix.name, fix.sizeBytes)
                val instant = fix.dateTime.atZone(zone).toInstant()
                fs.writeTimestamps(fix.entry, FileTimestamps(created = instant, modified = instant))
                after = fs.stateOf(fix.entry, fix.name, fix.sizeBytes)
            }
            if (worked) fixed++
        }
        return fixed
    }

    /**
     * Logs an `UNREADABLE` line per file that could not be read, an `UNFIXABLE` line per unresolved file, then a
     * `SET` line per fix.
     * Returns (fixed-from-metadata count, fixed-from-filename count), matching the POC's summary split.
     */
    fun describe(plan: DatesPlan, log: (Message) -> Unit): Pair<Int, Int> {
        logLinesOf(plan.missingTool).forEach(log)
        for (entry in plan.unreadable) {
            log(Message.of("line.unreadable", entry.name))
        }
        for (entry in plan.unfixable) {
            log(Message.of("line.unfixable", entry.name))
        }
        for (fix in plan.fixes) {
            log(Message.of("line.set", fix.name, fix.dateTime.toString(), displayName(fix.source)))
        }
        val fixedFromMetadata = plan.fixes.count { it.source != MediaDateSource.FILENAME }
        val fixedFromFilename = plan.fixes.count { it.source == MediaDateSource.FILENAME }
        return fixedFromMetadata to fixedFromFilename
    }
}
