package com.ohansoftwares.ohancontacts.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A birthday; the year is optional, as many people leave it out. */
data class Birthday(val month: Int, val day: Int, val year: Int? = null) {

    /** "14 March 1990" or "14 March". */
    fun words(): String = "$day ${MONTHS[month - 1]}" + (year?.let { " $it" } ?: "")

    /** How Android stores it: "1990-03-14", or "--03-14" without a year. */
    fun stored(): String = (year?.toString()?.padStart(4, '0') ?: "-") + "-" + month.toString().padStart(2, '0') + "-" + day.toString().padStart(2, '0')

    /** The next time it comes round, today included. 29 February falls on the 28th in other years. */
    fun next(today: LocalDate): LocalDate {
        fun on(y: Int) = if (month == 2 && day == 29 && !java.time.Year.isLeap(y.toLong())) LocalDate.of(y, 2, 28) else LocalDate.of(y, month, day)
        val d = on(today.year)
        return if (d.isBefore(today)) on(today.year + 1) else d
    }

    fun daysUntil(today: LocalDate) = ChronoUnit.DAYS.between(today, next(today)).toInt()

    /** The age they turn on [next], when the year is known. */
    fun turns(today: LocalDate): Int? = year?.let { next(today).year - it }

    companion object {
        val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

        private fun valid(m: Int, d: Int, y: Int?): Birthday? {
            if (m !in 1..12 || d < 1) return null
            val max = if (m == 2) 29 else if (m in listOf(4, 6, 9, 11)) 30 else 31
            if (d > max) return null
            if (y != null && (y < 1850 || y > LocalDate.now().year)) return null
            if (y != null && m == 2 && d == 29 && !java.time.Year.isLeap(y.toLong())) return null
            return Birthday(m, d, y)
        }

        private fun month(word: String): Int? {
            val w = word.lowercase().trimEnd('.')
            if (w.length < 3) return null
            return MONTHS.indexOfFirst { it.lowercase().startsWith(w) }.takeIf { it >= 0 }?.plus(1)
        }

        // Compiled once: parse runs for every birthday on every load.
        private val SPACES = Regex("\\s+")
        private val ISO = Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})")
        private val NO_YEAR = Regex("^--(\\d{2})-?(\\d{2})$")
        private val COMPACT = Regex("^(\\d{4})(\\d{2})(\\d{2})$")
        private val DAY_FIRST = Regex("^(\\d{1,2})[/.\\-](\\d{1,2})(?:[/.\\-](\\d{4}))?\\.?$")

        /**
         * Reads what Android stores ("1990-03-14", "--03-14", "19900314") and what people type:
         * "14 March 1990", "14 mar", "March 14", "14/03/1990", "14.3.".
         */
        fun parse(text: String): Birthday? {
            val t = text.trim().replace(SPACES, " ")
            if (t.isEmpty()) return null
            ISO.find(t)?.let { m -> return valid(m.groupValues[2].toInt(), m.groupValues[3].toInt(), m.groupValues[1].toInt()) }
            NO_YEAR.find(t)?.let { m -> return valid(m.groupValues[1].toInt(), m.groupValues[2].toInt(), null) }
            COMPACT.find(t)?.let { m -> return valid(m.groupValues[2].toInt(), m.groupValues[3].toInt(), m.groupValues[1].toInt()) }
            // Day first, the way most of the world writes it.
            DAY_FIRST.find(t)?.let { m ->
                return valid(m.groupValues[2].toInt(), m.groupValues[1].toInt(), m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt())
            }
            val words = t.replace(",", " ").split(' ').filter { it.isNotEmpty() }
            val num = words.mapNotNull { it.trimEnd('.').removeSuffix("st").removeSuffix("nd").removeSuffix("rd").removeSuffix("th").toIntOrNull() }
            val m = words.firstNotNullOfOrNull { month(it) } ?: return null
            val day = num.firstOrNull { it in 1..31 } ?: return null
            val year = num.firstOrNull { it > 31 }
            return valid(m, day, year)
        }
    }
}

/** Upcoming birthdays, soonest first. */
object Birthdays {
    data class Soon(val person: Person, val on: LocalDate, val inDays: Int, val turns: Int?)

    fun upcoming(list: List<Person>, today: LocalDate): List<Soon> =
        list.mapNotNull { p -> p.birthday?.let { b -> Soon(p, b.next(today), b.daysUntil(today), b.turns(today)) } }
            .map { it to People.sortKey(it.person.name) }
            .sortedWith(compareBy<Pair<Soon, String>>({ it.first.inDays }, { it.second })).map { it.first }

    /** "Today", "Tomorrow", "In 5 days", or the date when it's further off. */
    fun whenText(s: Soon): String = when (s.inDays) {
        0 -> "Today"
        1 -> "Tomorrow"
        in 2..13 -> "In ${s.inDays} days"
        else -> "${s.on.dayOfMonth} ${Birthday.MONTHS[s.on.monthValue - 1]}"
    }
}
