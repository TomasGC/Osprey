package app.osprey.actions.reorg

import app.osprey.text.Message

/** What Reorg does to one file. */
enum class ReorgOperation {
    /** Copy an input file into the output; the source stays. */
    COPY,

    /** Copy an input file into the output, verify it, then delete the source. */
    MOVE,

    /** Move a misfiled file to the right year folder inside the output. */
    REFILE,
    ;

    /** The word the scan lines start with, in the language chosen. */
    val word: Message get() = Message.of("op.${name.lowercase()}")
}
