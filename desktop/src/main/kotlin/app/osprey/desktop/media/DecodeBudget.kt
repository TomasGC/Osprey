package app.osprey.desktop.media

import java.util.concurrent.Semaphore

private const val BYTES_PER_UNIT = 1024L * 1024L

/** The share of the heap the large decodes may fill together; the rest is for the app itself. */
private const val HEAP_SHARE = 2

/**
 * How many bytes of large decodes may be under way at once (#87). A decode takes its share with a [Ticket] once it
 * knows how big its picture is, and gives it back when it is done; one that does not fit waits. A decode bigger than
 * the whole budget, or of unknown size, takes all of it and so runs alone. Fair: a big one is not passed over for
 * ever by small ones.
 */
class DecodeBudget(capacityBytes: Long) {

    val units: Int = unitsFor(capacityBytes).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    private val free = Semaphore(units, true)

    /** The units, of one megabyte, that nothing holds. */
    val available: Int get() = free.availablePermits()

    /** How many decodes wait for their share. */
    val waiting: Int get() = free.queueLength

    fun ticket(): Ticket = Ticket()

    private fun unitsFor(bytes: Long): Long = ((bytes + BYTES_PER_UNIT - 1) / BYTES_PER_UNIT).coerceAtLeast(1L)

    /** One decode's share: taken once, given back on [close]. */
    inner class Ticket : AutoCloseable {
        private var held = 0

        /** Waits for the share of a decode of [bytes], or for the whole budget when the size is not known. */
        fun take(bytes: Long?) {
            check(held == 0) { "a share is taken once" }
            val wanted = bytes?.let { unitsFor(it).coerceAtMost(units.toLong()).toInt() } ?: units
            free.acquire(wanted)
            held = wanted
        }

        override fun close() {
            free.release(held)
            held = 0
        }
    }
}

/** The budget every HEIC decode of the app shares: scan, cards and viewer. */
val sharedDecodeBudget = DecodeBudget(Runtime.getRuntime().maxMemory() / HEAP_SHARE)
