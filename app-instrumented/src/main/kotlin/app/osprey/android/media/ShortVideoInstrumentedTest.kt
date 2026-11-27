package app.osprey.android.media

import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.osprey.android.filesystem.AndroidFileHandle
import java.io.File
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

/** Generated clips of a second or less give the app's reader a frame on this device too (#87). */
@RunWith(AndroidJUnit4::class)
class ShortVideoInstrumentedTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val reader = uprightAndroidMediaMetadataReader(instrumentation.targetContext)
    private val files = mutableListOf<File>()

    @After
    fun tearDown() {
        files.forEach { it.delete() }
    }

    private fun clip(name: String): AndroidFileHandle {
        val copy = File(instrumentation.targetContext.cacheDir, name).also { files += it }
        instrumentation.context.assets.open(name).use { input -> copy.outputStream().use(input::copyTo) }
        return AndroidFileHandle(DocumentFile.fromFile(copy))
    }

    @Test
    fun aClipOfASecondOrLessStillGivesAFrame() {
        for (name in listOf("short-0.5s.mp4", "short-1.0s.mp4")) {
            assertNotNull(name, reader.decodeFrame(clip(name), 128))
        }
    }
}
