package app.osprey.actions.reorg

import app.osprey.actions.MissingTool
/**
 * The result of [ReorgPlanner.plan]: nothing has moved yet.
 *
 * @property items Files to copy, move or refile.
 * @property alreadyInOutput Labels of input files skipped because their content is already in the output
 * (or planned from another input).
 * @property duplicates Input files of a Move input whose content is already in the library, for the user to settle.
 * @property undated Labels of files with no resolvable capture date; they stay where they are.
 * @property unreachable Labels of input folders that could not be read; the rest still ran.
 * @property unreadable Labels of files that could not be read; nothing is planned for them (#192).
 */
data class ReorgPlan(
    val items: List<ReorgItem>,
    val alreadyInOutput: List<String>,
    val duplicates: List<ReorgDuplicate>,
    val undated: List<String>,
    val unreachable: List<String>,
    val unreadable: List<String> = emptyList(),
    val missingTool: MissingTool? = null,
)
