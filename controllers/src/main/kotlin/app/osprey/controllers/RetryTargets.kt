package app.osprey.controllers

import app.osprey.actions.dates.DatesPlan
import app.osprey.actions.dedupe.DedupePlan
import app.osprey.actions.flatten.FlattenPlan
import app.osprey.actions.rename.RenamePlan
import app.osprey.actions.standardize.StandardizePlan
import app.osprey.filesystem.FileHandle

/**
 * What retrying a run from the History needs of an app's state (#83): the library and the year selected now, and the
 * controller of each action. Each app's state implements it, so the dispatch to the right action exists once.
 */
interface RetryTargets {
    /** Names the selected library the way a run's origin does; empty until one is chosen. */
    val libraryLabel: String
    val selectedYear: String?
    val flatten: SimpleActionController<FlattenPlan>
    val rename: SimpleActionController<RenamePlan>
    val dedupe: SimpleActionController<DedupePlan>
    val dates: SimpleActionController<DatesPlan>
    val standardize: SimpleActionController<StandardizePlan>
    val reorg: ReorgController
    val trashRetry: TrashRetryController
    val visual: VisualDupesController

    /** The library folder, or null until one is chosen. */
    fun libraryHandle(): FileHandle?

    /** The selected year's folder, or null until a library and a year are both chosen. */
    fun yearHandle(): FileHandle?
}
