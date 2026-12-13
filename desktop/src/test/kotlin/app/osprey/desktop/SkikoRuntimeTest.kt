package app.osprey.desktop

import app.osprey.desktop.testing.TimedTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Compose asks for Skiko's native libraries of every platform; the build keeps only its own. */
class SkikoRuntimeTest : TimedTest() {
    @Test
    fun `only one platform's Skiko library is on the classpath`() {
        val libraries = listOf(
            "skiko-windows-x64.dll",
            "skiko-windows-arm64.dll",
            "libskiko-linux-x64.so",
            "libskiko-linux-arm64.so",
            "libskiko-macos-x64.dylib",
            "libskiko-macos-arm64.dylib",
        )

        val present = libraries.filter { javaClass.classLoader.getResource(it) != null }

        assertEquals(present.toString(), 1, present.size)
    }
}
