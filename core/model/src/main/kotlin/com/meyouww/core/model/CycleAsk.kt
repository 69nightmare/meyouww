package com.meyouww.core.model

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A card for a warning sign, found by fixed rules on the server (supabase/functions/_shared/ask.ts), not by the AI. */
@Serializable
data class WhityWarning(val kind: String = "", val title: String = "", val text: String = "")

/** What came back: ok, limited, busy or off. [mood]: how she looks while she says it. */
@Serializable
data class WhityAnswer(val status: String = "busy", val warning: WhityWarning? = null, val mood: String = "listening", val text: String? = null, val next: List<String> = emptyList())

/** One thing said in the talk. [aside]: only shown here, not told again (a card alone, or no answer). */
data class Said(val mine: Boolean, val text: String?, val mood: String = "listening", val warning: WhityWarning? = null, val aside: Boolean = false)

/**
 * What Whity may read before she answers: short lines, worked out on the phone, and only what she switched on. The page
 * shows these very lines. Her notes, sex, tests, weight and temperature are never among them. web/cycle-engine.mjs
 * (`facts`) makes the same lines.
 */
object CycleAsk {
    const val LONGEST = 500

    /** What was said before, for the next question: the last few, without what stayed here. */
    fun turns(talk: List<Said>): List<Pair<String, String>> = talk.filter { !it.aside && !it.text.isNullOrBlank() }.takeLast(6).map { (if (it.mine) "me" else "whity") to it.text!!.take(1500) }

    /** [dates]: what follows from her period days. [felt]: symptoms and moods of the last two weeks. */
    fun facts(diary: CycleDiary, cycles: List<CycleRecord>, outlook: CycleOutlook?, today: LocalDate, dates: Boolean, felt: Boolean): List<String> = buildList {
        val since = diary.pregnantSince
        if (dates) {
            add("Today is $today.")
            if (since != null) {
                add("She is pregnant, week ${ChronoUnit.DAYS.between(since, today) / 7}.")
            } else {
                add(when (diary.goal) { "conceive" -> "She is trying for a baby."; "contraception" -> "She uses hormonal contraception."; else -> "She tracks her cycle." })
                val plan = diary.extras.method?.takeIf { diary.goal == "contraception" }
                val method = plan?.let { p -> Method.entries.firstOrNull { it.wire == p.type } }
                val start = plan?.let { runCatching { LocalDate.parse(it.start) }.getOrNull() }
                val at = if (method != null && start != null) CycleMethods.day(method, start, today) else null
                if (at != null) add("Method: ${method!!.wire.replace('_', ' ')}, day ${at.day} of the round${if (at.resting) ", in the break" else ""}.")
                if (outlook != null) {
                    add("Cycle day ${outlook.day}." + if (outlook.hormonal) "" else " Phase: ${outlook.phase.name.lowercase()}.")
                    if (outlook.lateBy > 0) add("Her period is ${outlook.lateBy} ${if (outlook.lateBy == 1) "day" else "days"} late.")
                    else CycleForecast.start(outlook, today).let { add("Next period most likely ${it.from} to ${it.to}.") }
                    if (diary.goal == "conceive") CycleForecast.fertile(outlook)?.let { add("Fertile days, an estimate: ${it.start} to ${it.endInclusive}.") }
                }
                val last = cycles.mapNotNull { it.length }.takeLast(6)
                if (last.isNotEmpty()) add("Last cycle lengths in days: ${last.joinToString(", ")}.")
                cycles.lastOrNull()?.let { add("Days marked in her latest period: ${it.period}.") }
            }
        }
        if (felt) {
            val count = LinkedHashMap<String, Int>()
            diary.logs.sortedBy { it.day }.filter { l -> l.date?.let { ChronoUnit.DAYS.between(it, today) in 0..13 } == true }
                .forEach { l -> (l.symptoms + l.feelings).filter { it != "fine" }.forEach { count.merge(it, 1, Int::plus) } }
            val most = count.entries.sortedByDescending { it.value }.take(8)
            if (most.isNotEmpty()) add("Felt in the last 14 days: ${most.joinToString(", ") { it.key.replace('_', ' ') + " " + it.value + "x" }}.")
        }
    }
}
