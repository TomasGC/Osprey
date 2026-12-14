package app.osprey.desktop

import app.osprey.desktop.testing.TimedTest
import com.formdev.flatlaf.util.SystemFileChooser
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Test

class FolderChooserTest : TimedTest() {

    @Test
    fun `the chooser takes folders only, under the title, at the start folder`() {
        val start = Files.createTempDirectory("osprey-chooser")
        try {
            val chooser = folderChooser("Pick one", start)

            assertEquals("Pick one", chooser.dialogTitle)
            assertEquals(SystemFileChooser.DIRECTORIES_ONLY, chooser.fileSelectionMode)
            assertEquals(start.toFile(), chooser.currentDirectory)
        } finally {
            Files.delete(start)
        }
    }
}
