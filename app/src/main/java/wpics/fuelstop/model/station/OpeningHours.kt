/**
 * David Kohorn
 */
package wpics.fuelstop.model.station

import java.time.DayOfWeek
import java.time.LocalDateTime

enum class OpenStatus { OPEN, CLOSED, UNKNOWN }

/**
 * Best-effort reader for the free-text hours the NLR API gives in `access_days_time`,
 * for example "24 hours daily" or "Mon-Fri 8am-5pm; Sat 9am-1pm".
 *
 * The text is not structured, so anything it can't understand gives [OpenStatus.UNKNOWN]
 * rather than a wrong Open/Closed.
 */
object OpeningHours {

    fun statusAt(hours: String?, now: LocalDateTime = LocalDateTime.now()): OpenStatus {
        if (hours.isNullOrBlank()) return OpenStatus.UNKNOWN
        val segments = parseSegments(hours)
        if (segments.isEmpty()) return OpenStatus.UNKNOWN

        val today = now.dayOfWeek
        val applicable = segments.filter { it.days.isEmpty() || today in it.days }

        // Hours are listed, but only for other days of the week.
        if (applicable.isEmpty()) return OpenStatus.CLOSED
        // "Closed Sun" style entries are specific, so they win over a general entry.
        if (applicable.any { it.closed && it.days.isNotEmpty() }) return OpenStatus.CLOSED

        val minute = now.hour * 60 + now.minute
        return if (applicable.any { it.isOpenAt(minute) }) OpenStatus.OPEN else OpenStatus.CLOSED
    }

    // ---------------------------------------------------------------- parsing

    private class Segment(
        /** Empty means "every day". */
        val days: Set<DayOfWeek>,
        val allDay: Boolean,
        val closed: Boolean,
        /** Minutes since midnight: start to end. End <= start means it runs past midnight. */
        val ranges: List<Pair<Int, Int>>
    ) {
        fun isOpenAt(minute: Int): Boolean {
            if (closed) return false
            if (allDay) return true
            return ranges.any { (start, end) ->
                when {
                    start < end -> minute in start until end
                    start > end -> minute >= start || minute < end
                    else -> true
                }
            }
        }
    }

    private const val DAY_LONG =
        "mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?"
    private const val DAY_SHORT = "mo|tu|we|th|fr|sa|su"

    // Two-letter days (MO-FR) are only accepted as part of a range, so words like "we" don't count.
    private val DAY_REGEX = Regex("\\b($DAY_LONG|$DAY_SHORT)\\s*-\\s*($DAY_LONG|$DAY_SHORT)\\b|\\b($DAY_LONG)\\b")
    private val EVERY_DAY = Regex("\\bdaily\\b|\\bevery ?day\\b|\\b7 ?days\\b")
    private val WEEKDAYS = Regex("\\bweekdays?\\b")
    private val WEEKENDS = Regex("\\bweekends?\\b")
    private val ALL_DAY = Regex("\\b24\\s*(?:-\\s*)?(?:hours?|hrs?)\\b|\\b24\\s*/\\s*7\\b|\\bround the clock\\b|\\bopen 24\\b")
    private val CLOSED = Regex("\\bclosed\\b")
    private val TIME_RANGE =
        Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?\\s*-\\s*(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?")

    private fun normalize(raw: String): String = raw.lowercase()
        .replace('\u202F', ' ') // Google puts a narrow no-break space before AM/PM
        .replace('\u00A0', ' ')
        .replace('\u2013', '-')
        .replace('\u2014', '-')
        .replace("a.m.", "am")
        .replace("p.m.", "pm")
        .replace(Regex("\\bm-f\\b"), "mon-fri")
        .replace(Regex("\\bnoon\\b"), "12:00pm")
        .replace(Regex("\\bmidnight\\b"), "12:00am")
        .replace(Regex("\\b(?:to|thru|through|until|till)\\b"), "-")

    private fun parseSegments(raw: String): List<Segment> {
        val pieces = normalize(raw).split(';', '|', '\n', ',')
        val segments = mutableListOf<Segment>()
        var pendingDays = ""

        for (piece in pieces) {
            val text = piece.trim()
            if (text.isEmpty()) continue

            if (hasTimeInfo(text)) {
                buildSegment("$pendingDays $text")?.let { segments += it }
                pendingDays = ""
            } else if (DAY_REGEX.containsMatchIn(text) || mentionsGroupOfDays(text)) {
                // "Mon, Wed, Fri 8am-5pm": hold the days until the piece with the times.
                pendingDays += " $text"
            }
            // Anything else ("Tesla drivers only") is ignored.
        }
        return segments
    }

    private fun hasTimeInfo(text: String) =
        ALL_DAY.containsMatchIn(text) || CLOSED.containsMatchIn(text) || TIME_RANGE.containsMatchIn(text)

    private fun mentionsGroupOfDays(text: String) =
        EVERY_DAY.containsMatchIn(text) || WEEKDAYS.containsMatchIn(text) || WEEKENDS.containsMatchIn(text)

    private fun buildSegment(text: String): Segment? {
        val days = parseDays(text)
        val allDay = ALL_DAY.containsMatchIn(text)
        val ranges = TIME_RANGE.findAll(text).mapNotNull { toRange(it) }.toList()
        val closed = !allDay && ranges.isEmpty() && CLOSED.containsMatchIn(text)

        if (!allDay && !closed && ranges.isEmpty()) return null
        return Segment(days, allDay, closed, ranges)
    }

    private fun parseDays(text: String): Set<DayOfWeek> {
        val days = linkedSetOf<DayOfWeek>()
        for (match in DAY_REGEX.findAll(text)) {
            val (from, to, single) = match.destructured
            if (single.isNotEmpty()) {
                days += dayOf(single)
            } else {
                days += expand(dayOf(from), dayOf(to))
            }
        }
        if (days.isNotEmpty()) return days

        if (WEEKDAYS.containsMatchIn(text)) return setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY
        )
        if (WEEKENDS.containsMatchIn(text)) return setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        return emptySet() // "daily" or no days mentioned: every day
    }

    private fun dayOf(token: String): DayOfWeek = when (token.take(2)) {
        "mo" -> DayOfWeek.MONDAY
        "tu" -> DayOfWeek.TUESDAY
        "we" -> DayOfWeek.WEDNESDAY
        "th" -> DayOfWeek.THURSDAY
        "fr" -> DayOfWeek.FRIDAY
        "sa" -> DayOfWeek.SATURDAY
        else -> DayOfWeek.SUNDAY
    }

    /** Days from [from] to [to] going forward, wrapping past Sunday ("Sat-Tue"). */
    private fun expand(from: DayOfWeek, to: DayOfWeek): Set<DayOfWeek> {
        val out = linkedSetOf(from)
        var day = from
        while (day != to) {
            day = day.plus(1)
            out += day
        }
        return out
    }

    private fun toRange(match: MatchResult): Pair<Int, Int>? {
        val g = match.groupValues
        val sh = g[1].toInt()
        val sm = g[2].ifEmpty { "0" }.toInt()
        var startMeridiem = g[3]
        val eh = g[4].toInt()
        val em = g[5].ifEmpty { "0" }.toInt()
        var endMeridiem = g[6]

        if (sh > 24 || eh > 24 || sm > 59 || em > 59) return null

        // One side has am/pm and the other doesn't: borrow it, flipping if that gives a backwards range.
        if (startMeridiem.isEmpty() && endMeridiem.isNotEmpty()) {
            startMeridiem = endMeridiem
            if (minutes(sh, sm, startMeridiem) >= minutes(eh, em, endMeridiem)) startMeridiem = flip(endMeridiem)
        } else if (startMeridiem.isNotEmpty() && endMeridiem.isEmpty()) {
            endMeridiem = startMeridiem
            if (minutes(eh, em, endMeridiem) <= minutes(sh, sm, startMeridiem)) endMeridiem = flip(startMeridiem)
        }

        return if (startMeridiem.isNotEmpty() && endMeridiem.isNotEmpty()) {
            minutes(sh, sm, startMeridiem) to minutes(eh, em, endMeridiem)
        } else {
            // No am/pm anywhere: 24-hour clock ("07:00-22:00"), except "8-5" which means 8am-5pm.
            val start = sh * 60 + sm
            var end = eh * 60 + em
            if (sh in 1..12 && eh in 1..12 && end <= start) end += 12 * 60
            start to end
        }
    }

    private fun minutes(hour: Int, minute: Int, meridiem: String) =
        ((hour % 12) + if (meridiem == "pm") 12 else 0) * 60 + minute

    private fun flip(meridiem: String) = if (meridiem == "am") "pm" else "am"
}
