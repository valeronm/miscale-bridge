package com.miscalebridge.app.ble

/** Android ignores the sixth start of a scan within 30 seconds and doesn't tell the app. */
class ScanStarts {
    private val recent = ArrayDeque<Long>()

    fun waitMs(nowMs: Long): Long =
        if (recent.size < MAX_STARTS) 0 else (recent.first() + PERIOD_MS - nowMs).coerceAtLeast(0)

    fun record(nowMs: Long) {
        recent.addLast(nowMs)
        if (recent.size > MAX_STARTS) recent.removeFirst()
    }

    private companion object {
        const val MAX_STARTS = 5
        /** Android records a start later than the app does. */
        const val PERIOD_MS = 31_000L
    }
}
