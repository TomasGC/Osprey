package app.osprey.controllers

/** The actions, in the order both apps list them. */
enum class ActionTab(val label: String) {
    REORG("Reorg"),
    FLATTEN("Flatten"),
    RENAME("Rename"),
    DEDUPE("Dedupe"),
    VISUAL("Visual Dupes"),
    DATES("Dates"),
    STANDARDIZE("Standardize"),
}
