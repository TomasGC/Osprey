package app.osprey.controllers

import app.osprey.actions.dates.DATES_RETRY
import app.osprey.actions.dates.DatesPlan
import app.osprey.actions.dates.DatesPlanner
import app.osprey.actions.dates.datesSummary
import app.osprey.actions.dedupe.DEDUPE_RETRY
import app.osprey.actions.dedupe.DedupePlan
import app.osprey.actions.dedupe.DedupePlanner
import app.osprey.actions.dedupe.dedupeSummary
import app.osprey.actions.flatten.FLATTEN_RETRY
import app.osprey.actions.flatten.FlattenPlan
import app.osprey.actions.flatten.FlattenPlanner
import app.osprey.actions.rename.RENAME_RETRY
import app.osprey.actions.rename.RenamePlan
import app.osprey.actions.rename.RenamePlanner
import app.osprey.actions.standardize.STANDARDIZE_RETRY
import app.osprey.actions.standardize.StandardizePlan
import app.osprey.actions.standardize.StandardizePlanner
import app.osprey.actions.standardize.standardizeSummary
import app.osprey.actions.trash.TrashLocation
import app.osprey.filesystem.FileSystemRepository
import app.osprey.jobs.JobQueue
import app.osprey.media.MediaMetadataReader
import app.osprey.text.Message

fun flattenController(
    fs: FileSystemRepository,
    jobs: JobQueue,
    library: () -> String,
) = SimpleActionController<FlattenPlan>(
    name = Message.of("action.flatten"),
    jobs = jobs,
    scan = { yearDir, control ->
        val planner = FlattenPlanner(fs)
        val plan = planner.plan(yearDir, control)
        val lines = mutableListOf<String>()
        val count = planner.describe(plan, lines::add)
        ScanResult(plan, Message.Text("count=$count"), lines, count)
    },
    apply = { yearDir, plan, control -> FlattenPlanner(fs).apply(plan, yearDir, control) {} },
    retry = RetryWiring("flatten", library, FLATTEN_RETRY),
)

fun renameController(
    fs: FileSystemRepository,
    jobs: JobQueue,
    library: () -> String,
) = SimpleActionController<RenamePlan>(
    name = Message.of("action.rename"),
    jobs = jobs,
    scan = { yearDir, control ->
        val planner = RenamePlanner(fs)
        val plan = planner.plan(yearDir, control)
        val lines = mutableListOf<String>()
        val count = planner.describe(plan, lines::add)
        ScanResult(plan, Message.Text("count=$count  skipped=${plan.skips.size}"), lines, count)
    },
    apply = { _, plan, control -> RenamePlanner(fs).apply(plan, control) },
    retry = RetryWiring("rename", library, RENAME_RETRY),
)

fun dedupeController(
    fs: FileSystemRepository,
    jobs: JobQueue,
    trashLocation: () -> TrashLocation,
    library: () -> String,
) = SimpleActionController<DedupePlan>(
    name = Message.of("action.dedupe"),
    jobs = jobs,
    scan = { yearDir, control ->
        val planner = DedupePlanner(fs)
        val plan = planner.plan(yearDir, trashLocation(), control)
        val lines = mutableListOf<String>()
        val count = planner.describe(plan, lines::add)
        ScanResult(plan, Message.Text(dedupeSummary(plan)), lines, count, plan.unreadable)
    },
    apply = { _, plan, control -> DedupePlanner(fs).apply(plan, trashLocation(), control = control) },
    retry = RetryWiring("dedupe", library, DEDUPE_RETRY),
)

/**
 * Deciding what a file's timestamp should be is [DatesPlanner]'s job and so is applying it: both created and
 * modified are set, matching the POC's `apply_dates` (portable `os.utime` for both, plus Windows Created-time).
 */
fun datesController(
    fs: FileSystemRepository,
    mediaMetadataReader: MediaMetadataReader,
    jobs: JobQueue,
    library: () -> String,
) = SimpleActionController<DatesPlan>(
    name = Message.of("action.dates"),
    jobs = jobs,
    scan = { yearDir, control ->
        val planner = DatesPlanner(fs, mediaMetadataReader)
        val plan = planner.plan(yearDir, control)
        val lines = mutableListOf<String>()
        planner.describe(plan, lines::add)
        ScanResult(plan, datesSummary(plan), lines, plan.fixes.size, plan.unreadable.map { it.name }, plan.missingTool)
    },
    apply = { _, plan, control -> DatesPlanner(fs, mediaMetadataReader).apply(plan, control = control) },
    retry = RetryWiring("dates", library, DATES_RETRY),
)

fun standardizeController(
    fs: FileSystemRepository,
    mediaMetadataReader: MediaMetadataReader,
    jobs: JobQueue,
    library: () -> String,
) = SimpleActionController<StandardizePlan>(
    name = Message.of("action.standardize"),
    jobs = jobs,
    scan = { yearDir, control ->
        val planner = StandardizePlanner(fs, mediaMetadataReader)
        val plan = planner.plan(yearDir, control)
        val lines = mutableListOf<String>()
        val count = planner.describe(plan, lines::add)
        ScanResult(plan, standardizeSummary(plan), lines, count, plan.unreadable.map { it.name }, plan.missingTool)
    },
    apply = { _, plan, control -> StandardizePlanner(fs, mediaMetadataReader).apply(plan, control) },
    retry = RetryWiring("standardize", library, STANDARDIZE_RETRY),
)
