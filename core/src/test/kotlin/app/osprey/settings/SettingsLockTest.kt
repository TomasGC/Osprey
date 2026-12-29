package app.osprey.settings

import app.osprey.jobs.JobEntry
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobState
import app.osprey.text.Message
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsLockTest {

    private fun job(state: JobState, writes: Boolean = true) = JobEntry(1, Message.Text("job"), state, writes)

    private val finished = job(JobState.Finished(JobOutcome("done")))

    @Test
    fun `no job leaves the settings open`() {
        assertFalse(settingsLocked(emptyList()))
    }

    @Test
    fun `a waiting job locks the settings`() {
        assertTrue(settingsLocked(listOf(job(JobState.Queued))))
    }

    @Test
    fun `a running job locks the settings`() {
        assertTrue(settingsLocked(listOf(job(JobState.Running()))))
    }

    @Test
    fun `a scan locks them too, though it writes nothing`() {
        assertTrue(settingsLocked(listOf(job(JobState.Running(), writes = false))))
    }

    @Test
    fun `finished jobs leave them open`() {
        assertFalse(settingsLocked(listOf(finished, finished)))
    }

    @Test
    fun `one job still waiting among finished ones locks them`() {
        assertTrue(settingsLocked(listOf(finished, job(JobState.Queued))))
    }
}
