package com.jiitsphere.app.core

import java.util.Calendar
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

sealed interface Guidance {
    val label: String
    val isSafe: Boolean

    data class CanMiss(val count: Int) : Guidance {
        override val label get() = "Can miss $count"
        override val isSafe get() = true
    }

    data class NeedAttend(val count: Int) : Guidance {
        override val label get() = "Need to attend $count"
        override val isSafe get() = false
    }
}

object AttendanceMath {
    val targets = listOf(60, 65, 70, 75, 80, 85, 90, 100)
    const val DEFAULT_TARGET = 75

    /** Same formulas as the web's missOrNeedText. */
    fun guidance(attended: Int, total: Int, target: Int): Guidance? {
        if (total <= 0 || target <= 0) return null
        if (target >= 100) {
            return if (attended >= total) Guidance.CanMiss(0) else Guidance.NeedAttend(max(total - attended, 0))
        }
        val current = attended * 100.0 / total
        if (current >= target) {
            return Guidance.CanMiss(max(floor(attended * 100.0 / target - total).toInt(), 0))
        }
        val needed = ceil((target * total - 100.0 * attended) / (100 - target)).toInt()
        return Guidance.NeedAttend(max(needed, 0))
    }

    fun guidance(row: AttendanceRow, target: Int): Guidance? {
        val a = row.attended
        val t = row.total
        if (a != null && t != null && t > 0) return guidance(a, t, target)
        if (row.canMiss > 0) return Guidance.CanMiss(row.canMiss)
        if (row.needAttend > 0) return Guidance.NeedAttend(row.needAttend)
        return null
    }

    fun isSafe(percent: Double, target: Int) = percent >= target

    data class Month(val key: String, val present: Int, val total: Int)

    fun monthSummary(days: List<AttendanceDay>): List<Month> =
        days.groupBy { it.date.take(7) }
            .map { (k, v) -> Month(k, v.count { it.present }, v.size) }
            .sortedByDescending { it.key }
}

enum class FeeStatus(val label: String) {
    Paid("Paid"), Partial("Partially Paid"), Unpaid("Unpaid"), Unknown("Unknown");

    companion object {
        fun derive(totalDemand: Double, paid: Double, due: Double, rawStatus: String): FeeStatus {
            if (due <= 0 && paid > 0) return Paid
            if (paid > 0 && due > 0) return Partial
            if (totalDemand > 0 && paid <= 0) return Unpaid
            val raw = rawStatus.lowercase()
            return when {
                "partial" in raw -> Partial
                listOf("paid", "clear", "settled").any { it in raw } -> Paid
                listOf("pending", "unpaid", "due").any { it in raw } -> Unpaid
                else -> Unknown
            }
        }
    }
}

object Money {
    /** Indian digit grouping (1,12,500) with up to two decimals, independent of device locale data. */
    fun inr(value: Double): String {
        val negative = value < 0
        val plain = java.math.BigDecimal(Math.abs(value)).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
        val whole = plain.substringBefore('.')
        val fraction = plain.substringAfter('.').trimEnd('0')
        val grouped = if (whole.length <= 3) whole else {
            val head = whole.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
            "$head,${whole.takeLast(3)}"
        }
        return (if (negative) "-" else "") + "\u20B9" + grouped + if (fraction.isEmpty()) "" else ".$fraction"
    }
}

object ExamDate {
    private val dayFirst = Regex("""^(\d{1,2})[/-](\d{1,2})[/-](\d{2,4})""")
    private val yearFirst = Regex("""^(\d{4})[/-](\d{1,2})[/-](\d{1,2})""")

    /** Epoch millis at local midnight, or null when the text is not a date. */
    fun parse(raw: String): Long? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        if (Regex("""^\d{13}$""").matches(text)) return text.toLong()
        if (Regex("""^\d{10}$""").matches(text)) return text.toLong() * 1000
        dayFirst.find(text)?.let { m ->
            val (d, mo, y) = m.destructured
            val year = y.toInt().let { if (it < 100) (if (it >= 70) 1900 + it else 2000 + it) else it }
            return make(year, mo.toInt(), d.toInt())
        }
        yearFirst.find(text)?.let { m ->
            val (y, mo, d) = m.destructured
            return make(y.toInt(), mo.toInt(), d.toInt())
        }
        return null
    }

    private fun make(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day)
        }.timeInMillis

    fun label(millis: Long): String =
        java.text.SimpleDateFormat("EEE, d MMM yyyy", Locale.ENGLISH).format(java.util.Date(millis))
}

object LinkCode {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val LENGTH = 8

    fun normalize(raw: String): String = raw.uppercase().filter { it in ALPHABET }.take(LENGTH)

    fun isComplete(raw: String) = normalize(raw).length == LENGTH

    /** Accepts a bare code or an address with a code query parameter. */
    fun extract(raw: String): String {
        val match = Regex("""[?&]code=([^&\s]+)""").find(raw.trim())
        return normalize(match?.groupValues?.get(1) ?: raw)
    }
}
