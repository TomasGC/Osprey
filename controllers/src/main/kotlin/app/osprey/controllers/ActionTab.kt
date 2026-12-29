package app.osprey.controllers

import app.osprey.text.Message

/** The actions, in the order both apps list them. [key] names the action in the texts. */
enum class ActionTab(val key: String) {
    REORG("action.reorg"),
    FLATTEN("action.flatten"),
    RENAME("action.rename"),
    DEDUPE("action.dedupe"),
    VISUAL("action.visual"),
    DATES("action.dates"),
    STANDARDIZE("action.standardize"),
    ;

    /** The action's name, written in the language chosen. */
    val title: Message get() = Message.of(key)
}
