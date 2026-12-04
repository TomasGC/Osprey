package app.osprey.actions.trash

/**
 * How settling conflicts went. [settled] files had the choice applied (with Keep library copy, that is leaving them as
 * they are); [notHandled] were never reached because the run was [cancelled], and are still in the Trash.
 */
data class TrashResolveResult(
    val settled: Int,
    val failures: List<TrashFailure>,
    val prunedFolders: Int,
    val notHandled: Int = 0,
) {
    val cancelled: Boolean get() = notHandled > 0
}
