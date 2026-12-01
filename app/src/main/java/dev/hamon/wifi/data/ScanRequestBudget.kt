package dev.hamon.wifi.data

/** Foreground-only conservative request budget. Times must use elapsedRealtime, not wall time. */
internal class ScanRequestBudget {
    private val attempts = ArrayDeque<Long>()

    fun waitMillis(nowMillis: Long): Long {
        while (attempts.isNotEmpty() && nowMillis - attempts.first() >= WINDOW_MILLIS) {
            attempts.removeFirst()
        }
        val intervalWait = attempts.lastOrNull()?.let { it + MIN_INTERVAL_MILLIS - nowMillis } ?: 0
        val windowWait = if (attempts.size >= 4) attempts.first() + WINDOW_MILLIS - nowMillis else 0
        return maxOf(0, intervalWait, windowWait)
    }

    fun recordAttempt(nowMillis: Long) { attempts.addLast(nowMillis) }

    companion object {
        const val MIN_INTERVAL_MILLIS = 35_000L
        const val WINDOW_MILLIS = 125_000L
    }
}
