package app.osprey.desktop.media

import app.osprey.desktop.testing.TimedTest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MB = 1024L * 1024L
private const val WAIT_SECONDS = 10L

class DecodeBudgetTest : TimedTest() {

    private val budget = DecodeBudget(100 * MB)

    @Test
    fun `a share is held until its ticket is closed, rounded up to a whole megabyte`() {
        budget.ticket().use { ticket ->
            ticket.take(30 * MB + 1)

            assertEquals(69, budget.available)
        }
        assertEquals(100, budget.available)
    }

    @Test
    fun `shares that fit are held together`() {
        budget.ticket().use { first ->
            budget.ticket().use { second ->
                first.take(60 * MB)
                second.take(40 * MB)

                assertEquals(0, budget.available)
            }
        }
    }

    @Test
    fun `a share that does not fit waits until enough is given back`() {
        val first = budget.ticket().also { it.take(60 * MB) }
        val taken = CountDownLatch(1)
        val second = thread {
            budget.ticket().use { ticket ->
                ticket.take(60 * MB)
                taken.countDown()
            }
        }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS)
        while (budget.waiting == 0 && taken.count == 1L && System.nanoTime() < deadline) Thread.yield()

        assertEquals("the second share must wait", 1L, taken.count)
        first.close()

        assertTrue(taken.await(WAIT_SECONDS, TimeUnit.SECONDS))
        second.join(TimeUnit.SECONDS.toMillis(WAIT_SECONDS))
        assertEquals(100, budget.available)
    }

    @Test
    fun `a decode bigger than the budget, or of unknown size, takes all of it`() {
        for (bytes in listOf(500 * MB, Long.MAX_VALUE / 2, null)) {
            budget.ticket().use { ticket ->
                ticket.take(bytes)

                assertEquals("$bytes", 0, budget.available)
            }
        }
    }

    @Test
    fun `nothing costs less than one unit and a budget is never empty`() {
        budget.ticket().use { ticket ->
            ticket.take(0)

            assertEquals(99, budget.available)
        }
        assertEquals(1, DecodeBudget(0).units)
    }

    @Test
    fun `a ticket takes once, and closing twice gives nothing more back`() {
        val ticket = budget.ticket()
        ticket.take(MB)

        assertThrows(IllegalStateException::class.java) { ticket.take(MB) }
        ticket.close()
        ticket.close()
        assertEquals(100, budget.available)
    }

    @Test
    fun `the app's budget is half of the heap`() {
        val half = Runtime.getRuntime().maxMemory() / 2

        assertEquals(((half + MB - 1) / MB).toInt(), sharedDecodeBudget.units)
    }
}
