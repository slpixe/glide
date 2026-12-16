package com.slpixe.glide

/** Aggregate only. No positions, device identifiers or individual events are retained. */
class Trial(private val start: Long, private val charge: Int) {
    private val times = IntArray(1001)
    private var event = -1L
    private var samples = 0
    private var reports = 0
    private var second = 0L
    private var count = 0
    private var peak = 0

    fun move(time: Long) {
        event = time
    }

    fun submitted(now: Long) {
        // A large movement can be split across multiple signed-byte reports.
        if (event >= 0) {
            times[(now - event).coerceIn(0L, 1000L).toInt()]++
            samples++
            event = -1
        }
        val bucket = (now - start) / 1000
        if (bucket != second) {
            peak = maxOf(peak, count)
            second = bucket
            count = 0
        }
        count++
        reports++
    }

    private fun percentile(percent: Int): String {
        var rank = (samples * percent + 99) / 100
        for (i in times.indices) {
            rank -= times[i]
            if (rank <= 0) return if (i == 1000) "1000+" else i.toString()
        }
        return "—"
    }

    fun result(now: Long, remaining: Int): String {
        val seconds = (now - start) / 1000
        if (seconds > second) peak = maxOf(peak, count)
        val rate = if (seconds > 0) " · peak $peak/s" else ""
        val timing =
            if (samples == 0) "No movement samples"
            else "Touch to send · median ${percentile(50)} ms · p95 ${percentile(95)} ms"
        val battery =
            when {
                charge <= 0 || remaining <= 0 || remaining > charge -> "Battery reading unavailable"
                seconds < 600 -> "Battery test needs at least 10 min"
                charge == remaining -> "No measurable charge change"
                else -> "Whole phone · ${(charge - remaining) / 1000f} mAh used"
            }
        return "${seconds}s · $reports movement reports$rate\n$timing\n$battery"
    }
}
