package app.stronger.data

import kotlinx.serialization.Serializable

/**
 * A program is weeks of days, and each day is one of the templates: Upper on day 1, Lower on day 2,
 * Cardio on day 3. A template used on several days is the same template, so editing it changes all
 * of them. The weeks are kept as JSON on the program's row ([ProgramEntity.weeksJson]), like a
 * template's exercises, so the whole program syncs as one row.
 *
 * One program is the current one. It remembers which day is up next ([ProgramEntity.nextDayKey]);
 * finishing that day's workout moves it to the day after, and after the last day of the last week
 * it goes back to the first. Only finishing a program day moves it: the calendar and workouts
 * started any other way don't.
 */
@Serializable
data class ProgramDay(
    /** Unique within the program, and kept when days move, so "up next" follows the day. */
    val key: Long,
    val templateId: Long,
)

@Serializable
data class ProgramWeek(val days: List<ProgramDay> = emptyList())

/** A day's place in its program; [week] and [day] count from 0. */
data class DayRef(val week: Int, val day: Int, val key: Long, val templateId: Long)

fun ProgramEntity.weeks(): List<ProgramWeek> =
    runCatching { AppJson.decodeFromString<List<ProgramWeek>>(weeksJson) }.getOrNull().orEmpty()

fun ProgramEntity.withWeeks(weeks: List<ProgramWeek>): ProgramEntity = copy(weeksJson = AppJson.encodeToString(weeks))

/** Every day in order, leaving out days whose template is gone ([exists] says which are there). */
fun List<ProgramWeek>.dayRefs(exists: (templateId: Long) -> Boolean = { true }): List<DayRef> =
    flatMapIndexed { w, week -> week.days.mapIndexed { d, day -> DayRef(w, d, day.key, day.templateId) } }.filter { exists(it.templateId) }

/** The day that's up next: the one [nextKey] names, else (none named, or it was removed) the first. Null for a program with no days. */
fun List<ProgramWeek>.upNext(nextKey: Long?, exists: (templateId: Long) -> Boolean = { true }): DayRef? =
    dayRefs(exists).let { days -> days.firstOrNull { it.key == nextKey } ?: days.firstOrNull() }

/**
 * The key of the day after [doneKey], which goes back to the first day after the last one. Null
 * when [doneKey] isn't in the program any more, so what was up next stays.
 */
fun List<ProgramWeek>.keyAfter(doneKey: Long, exists: (templateId: Long) -> Boolean = { true }): Long? {
    val all = dayRefs()
    val at = all.indexOfFirst { it.key == doneKey }
    if (at < 0) return null
    // From the day done, even when its own template is gone: the next day that can be started.
    return (1..all.size).map { all[(at + it) % all.size] }.firstOrNull { exists(it.templateId) }?.key
}

/** A key no day of these weeks has. */
fun List<ProgramWeek>.newDayKey(): Long = (flatMap { it.days }.maxOfOrNull { it.key } ?: 0) + 1

fun List<ProgramWeek>.addWeek(): List<ProgramWeek> = this + ProgramWeek()

fun List<ProgramWeek>.removeWeek(week: Int): List<ProgramWeek> = filterIndexed { i, _ -> i != week }

/** A copy of [week] right after it: the same templates, as days of their own. */
fun List<ProgramWeek>.duplicateWeek(week: Int): List<ProgramWeek> {
    val source = getOrNull(week) ?: return this
    var key = newDayKey()
    val copy = ProgramWeek(source.days.map { it.copy(key = key++) })
    return take(week + 1) + copy + drop(week + 1)
}

fun List<ProgramWeek>.addDay(week: Int, templateId: Long): List<ProgramWeek> {
    val key = newDayKey()
    return mapIndexed { i, w -> if (i == week) w.copy(days = w.days + ProgramDay(key, templateId)) else w }
}

fun List<ProgramWeek>.removeDay(key: Long): List<ProgramWeek> = map { w -> w.copy(days = w.days.filter { it.key != key }) }

/** Points day [key] at another template. */
fun List<ProgramWeek>.setDayTemplate(key: Long, templateId: Long): List<ProgramWeek> =
    map { w -> w.copy(days = w.days.map { if (it.key == key) it.copy(templateId = templateId) else it }) }

/** Moves day [key] one place earlier ([by] = -1) or later (1) within its week. */
fun List<ProgramWeek>.moveDay(key: Long, by: Int): List<ProgramWeek> = map { w ->
    val from = w.days.indexOfFirst { it.key == key }
    val to = from + by
    if (from < 0 || to !in w.days.indices) w
    else w.copy(days = w.days.toMutableList().apply { add(to, removeAt(from)) })
}

/** "Workout A", "Workout B"...: the first such name none of [taken] has, for a day's new template. */
fun nextWorkoutName(taken: Collection<String>): String {
    val used = taken.map { it.trim().lowercase() }.toSet()
    fun label(n: Int): String = if (n < 26) ('A' + n).toString() else label(n / 26 - 1) + ('A' + n % 26)
    return generateSequence(0) { it + 1 }.map { "Workout ${label(it)}" }.first { it.lowercase() !in used }
}
