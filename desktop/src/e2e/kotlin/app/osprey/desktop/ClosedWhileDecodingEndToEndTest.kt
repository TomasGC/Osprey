package app.osprey.desktop

import app.osprey.desktop.testing.TimedTest
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val WAIT_SECONDS = 60L
private const val END_SECONDS = 15L

/**
 * A program that hangs, and starts one of its own that hangs too, as a shim in front of `ffmpeg` does. Each writes its
 * process id into the file it is given; the second file appears only once both are there.
 */
private val HUNG_PROGRAM = """
    import java.nio.file.*;

    public class Hung {
        public static void main(String[] args) throws Exception {
            if (args.length == 3) {
                String java = ProcessHandle.current().info().command().orElseThrow();
                new ProcessBuilder(java, args[2], args[1]).inheritIO().start();
                while (!Files.exists(Path.of(args[1]))) Thread.sleep(50);
            }
            Path file = Path.of(args[0]);
            Path part = Path.of(args[0] + ".part");
            Files.writeString(part, Long.toString(ProcessHandle.current().pid()));
            Files.move(part, file);
            Thread.sleep(600_000);
        }
    }
""".trimIndent()

/** Closing the app while it waits for a program, a hung `ffmpeg` say, leaves nothing running behind it (#87). */
class ClosedWhileDecodingEndToEndTest : TimedTest() {

    private lateinit var folder: Path
    private val first get() = folder.resolve("first.pid")
    private val second get() = folder.resolve("second.pid")

    @Before
    fun setUp() {
        folder = Files.createTempDirectory("osprey-closed-while-decoding")
    }

    @After
    fun tearDown() {
        // A test that failed must not leave its programs running.
        listOf(first, second).forEach { processIn(it)?.destroyForcibly()?.also { _ -> processIn(it)?.onExit()?.get() } }
        folder.toFile().deleteRecursively()
    }

    private fun processIn(file: Path): ProcessHandle? =
        if (Files.exists(file)) ProcessHandle.of(Files.readString(file).toLong()).orElse(null) else null

    @Test
    fun `quitting while a program runs ends it, and what it started`() {
        val source = Files.writeString(folder.resolve("Hung.java"), HUNG_PROGRAM)
        val java = Path.of(System.getProperty("java.home"), "bin", "java").toString()
        // What the app is to run: the program, told where each of the two writes its id and where to start from.
        val command = appCommand(
            "app.osprey.desktop.QuitsWhileAProgramRunsKt",
            first.toString(),
            java,
            source.toString(),
            first.toString(),
            second.toString(),
            source.toString(),
        )

        val app = ProcessBuilder(command).inheritIO().start()
        val quit = app.waitFor(WAIT_SECONDS, TimeUnit.SECONDS)
        if (!quit) app.destroyForcibly()

        assertTrue("the app did not quit", quit)
        for (file in listOf(first, second)) {
            assertTrue("$file was never written", Files.exists(file))
            val left = processIn(file) ?: continue
            val ended = runCatching { left.onExit().get(END_SECONDS, TimeUnit.SECONDS) }.isSuccess
            assertTrue("a program is still running after the app quit (${file.fileName})", ended)
        }
    }
}
