package app.osprey.desktop.media

import java.io.IOException
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

private const val READER_NAME = "osprey-process-output"

/**
 * The programs being waited for. Quitting the app ends its threads without their `finally`, so they are destroyed as
 * the app goes down: a hung `ffmpeg` would otherwise stay behind for good (#87).
 */
private val running: MutableSet<Process> = ConcurrentHashMap.newKeySet<Process>().also { live ->
    Runtime.getRuntime().addShutdownHook(Thread { live.forEach(::destroyTree) })
}

/**
 * Stdout of [command] when it exits with 0 and wrote something within [timeout], else null. The output is read on a
 * thread of its own, so a hung program cannot block the caller and concurrent calls never queue behind each other.
 * A program still running at the end, or when the app quits, is destroyed, with everything it started.
 */
@Suppress("SwallowedException") // a missing binary means "nothing", never a crash
internal fun processOutput(command: List<String>, timeout: Duration): ByteArray? {
    val process = try {
        ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    } catch (e: IOException) {
        return null
    }
    running.add(process)
    return try {
        process.outputStream.close()
        collect(process, timeout)
    } finally {
        if (process.isAlive) destroyTree(process)
        running.remove(process)
    }
}

@Suppress("SwallowedException") // a timeout or a broken pipe means "nothing"
private fun collect(process: Process, timeout: Duration): ByteArray? {
    val deadline = System.nanoTime() + timeout.toNanos()
    val output = FutureTask { process.inputStream.readBytes() }
    Thread(output, READER_NAME).apply { isDaemon = true }.start()
    return try {
        val bytes = output.get(timeout.toNanos(), TimeUnit.NANOSECONDS)
        val ended = process.waitFor(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)
        bytes.takeIf { ended && process.exitValue() == 0 && it.isNotEmpty() }
    } catch (e: TimeoutException) {
        null
    } catch (e: ExecutionException) {
        null
    }
}

/** The children first: once the parent is gone they can no longer be found, and they hold its output open. */
private fun destroyTree(process: Process) {
    process.descendants().forEach { it.destroyForcibly() }
    process.destroyForcibly()
}
