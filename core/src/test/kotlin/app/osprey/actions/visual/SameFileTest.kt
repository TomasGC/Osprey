package app.osprey.actions.visual

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SameFileTest {

    @Test
    fun `a file of the size seen is the same one, whether or not a turn was saved`() {
        assertTrue(isSameFile(seen = 1, now = 1, saved = null))
        assertTrue(isSameFile(seen = 1, now = 1, saved = 2))
    }

    @Test
    fun `a file of the size a saved turn left is the same one`() {
        assertTrue(isSameFile(seen = 1, now = 2, saved = 2))
    }

    @Test
    fun `a file of any other size is another one`() {
        assertFalse(isSameFile(seen = 1, now = 3, saved = null))
        assertFalse(isSameFile(seen = 1, now = 3, saved = 2))
    }
}
