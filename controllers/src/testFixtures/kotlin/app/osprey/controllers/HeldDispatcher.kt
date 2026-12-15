package app.osprey.controllers

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher

/** Runs nothing until told to, so a test can look at a job that is still waiting. */
class HeldDispatcher : CoroutineDispatcher() {

    private val held = ArrayDeque<Runnable>()

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        held.addLast(block)
    }

    fun runAll() {
        while (held.isNotEmpty()) held.removeFirst().run()
    }
}
