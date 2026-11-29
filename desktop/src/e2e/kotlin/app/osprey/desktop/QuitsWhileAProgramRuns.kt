package app.osprey.desktop

import app.osprey.desktop.media.runFfmpeg
import java.nio.file.Files
import java.nio.file.Path
import kotlin.concurrent.thread
import kotlin.system.exitProcess

private const val LOOK_EVERY_MS = 100L

/**
 * A process for [ClosedWhileDecodingEndToEndTest] (#87): runs the command in `args[1]` onwards the way the app runs
 * `ffmpeg`, and quits the way closing the window does once the program has written the file `args[0]`.
 */
fun main(args: Array<String>) {
    val ready = Path.of(args[0])
    thread { runFfmpeg(args.drop(1)) }
    while (!Files.exists(ready)) Thread.sleep(LOOK_EVERY_MS)
    exitProcess(0)
}
