package com.meyouww.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.tan

/** Time together with one friend, as the server keeps it: when, and never where. */
@Serializable
data class TogetherState(
    val status: String = "",
    val mine: Boolean = false,
    val theirs: Boolean = false,
    /** I count with every friend who has said yes too; [mine] can still be off for this one. */
    val everyone: Boolean = false,
    @SerialName("this_phone") val thisPhone: Boolean = false,
    val since: String? = null,
    @SerialName("my_phone_ok") val myPhoneOk: Boolean = false,
    @SerialName("their_phone_ok") val theirPhoneOk: Boolean = false,
    val now: Boolean = false,
    val times: List<List<String>> = emptyList(),
) {
    val running: Boolean get() = mine && theirs

    val spans: List<TogetherSpan> by lazy {
        times.mapNotNull { pair ->
            val start = parseInstant(pair.getOrNull(0)) ?: return@mapNotNull null
            val end = parseInstant(pair.getOrNull(1)) ?: return@mapNotNull null
            if (end > start) TogetherSpan(start, end) else null
        }.sortedBy { it.start }
    }
}

/** Every friend at a glance. */
@Serializable
data class TogetherAll(
    val status: String = "",
    val everyone: Boolean = false,
    @SerialName("this_phone") val thisPhone: Boolean = false,
    val friends: List<TogetherOne> = emptyList(),
)

@Serializable
data class TogetherOne(
    val id: String,
    val mine: Boolean = false,
    val theirs: Boolean = false,
    val seconds: Long = 0,
    val last: String? = null,
    val now: Boolean = false,
) {
    val total: Duration get() = Duration.ofSeconds(seconds)
}

data class TogetherSpan(val start: Instant, val end: Instant) {
    val length: Duration get() = Duration.between(start, end)
}

/** One date they saw each other on, with its times. */
data class TogetherDay(val date: LocalDate, val spans: List<TogetherSpan>) {
    val total: Duration get() = spans.fold(Duration.ZERO) { sum, it -> sum + it.length }
}

/** What the screen shows, counted in this phone's time zone: a night together belongs to both of its dates. */
class TogetherSummary(spans: List<TogetherSpan>, private val zone: ZoneId) {
    val days: Map<LocalDate, TogetherDay> = buildMap<LocalDate, MutableList<TogetherSpan>> {
        spans.forEach { span ->
            var start = span.start
            while (start < span.end) {
                val date = start.atZone(zone).toLocalDate()
                val end = minOf(span.end, date.plusDays(1).atStartOfDay(zone).toInstant())
                getOrPut(date) { mutableListOf() } += TogetherSpan(start, end)
                start = end
            }
        }
    }.mapValues { (date, list) -> TogetherDay(date, list) }.toSortedMap()

    val total: Duration = spans.fold(Duration.ZERO) { sum, it -> sum + it.length }
    val longestDay: TogetherDay? = days.values.maxByOrNull { it.total }
    val firstDay: LocalDate? = days.keys.minOrNull()
    val lastDay: LocalDate? = days.keys.maxOrNull()

    /** Hours of the last seven dates, today last. */
    fun week(today: LocalDate): List<Pair<LocalDate, Duration>> = (6L downTo 0L).map { today.minusDays(it) }.map { it to (days[it]?.total ?: Duration.ZERO) }

    /** The next round number of hours to look forward to, and how far along they are from the one before. */
    val milestone: Milestone = run {
        val hours = total.toHours()
        val to = MILESTONES.firstOrNull { it > hours } ?: ((hours / 500 + 1) * 500)
        val from = MILESTONES.lastOrNull { it <= hours }?.let { if (it == MILESTONES.last()) hours / 500 * 500 else it } ?: 0
        Milestone(to, Duration.ofHours(to) - total, ((total.toMinutes() - from * 60).toFloat() / ((to - from) * 60)).coerceIn(0f, 1f))
    }

    /** The dates of one month, the latest first. */
    fun month(month: YearMonth): List<TogetherDay> = days.values.filter { YearMonth.from(it.date) == month }.reversed()
    fun monthTotal(month: YearMonth): Duration = month(month).fold(Duration.ZERO) { sum, it -> sum + it.total }

    private companion object {
        val MILESTONES = listOf(1L, 5, 10, 25, 50, 100, 150, 200, 300, 400, 500, 750, 1000)
    }
}

data class Milestone(val hours: Long, val left: Duration, val part: Float)

/**
 * A place as tags. The world is laid out in squares of about ten metres. A phone sends the tag of the square it is in,
 * and how the tags of every square within [WITHIN] metres begin; when a friend's tag is among them, they are together. A tag is an
 * HMAC with a key only the two phones have, and changes every 15 minutes, so it says nothing to anybody else.
 */
object TogetherGrid {
    const val WITHIN = 50.0
    const val SLOT_SECONDS = 900L
    const val START = 10
    private const val SQUARE = 12.0
    private const val EARTH = 6_378_137.0
    private const val FARTHEST = 72.0

    data class Spot(val x: Double, val y: Double, val scale: Double)

    fun slot(now: Instant): Int = (now.epochSecond / SLOT_SECONDS).toInt()

    /** On a Mercator map: straight, and the same for both phones wherever they are. Null near the poles. */
    fun spot(latitude: Double, longitude: Double): Spot? {
        if (!latitude.isFinite() || !longitude.isFinite() || abs(latitude) > FARTHEST || abs(longitude) > 180) return null
        val lat = Math.toRadians(latitude)
        return Spot(EARTH * Math.toRadians(longitude), EARTH * ln(tan(PI / 4 + lat / 2)), cos(lat))
    }

    /** Metres between two spots that aren't far apart. */
    fun metres(a: Spot, b: Spot): Double = hypot(a.x - b.x, a.y - b.y) * (a.scale + b.scale) / 2

    fun tag(key: ByteArray, slot: Int, at: Spot): String = tags(key).of(slot, square(at.x), square(at.y))

    /** Every square within reach, for this slot and the one before: a friend's phone may have looked a little earlier. */
    fun near(key: ByteArray, slot: Int, at: Spot): List<String> {
        val reach = WITHIN / at.scale
        val steps = ceil(reach / SQUARE).toLong() + 1
        val tags = tags(key)
        return buildList {
            for (x in square(at.x) - steps..square(at.x) + steps) for (y in square(at.y) - steps..square(at.y) + steps) {
                if (hypot((x + 0.5) * SQUARE - at.x, (y + 0.5) * SQUARE - at.y) > reach) continue
                // The start is enough to know it by, and keeps a look small with many friends.
                add(tags.of(slot, x, y).take(START))
                add(tags.of(slot - 1, x, y).take(START))
            }
        }
    }

    private fun square(value: Double): Long = floor(value / SQUARE).toLong()

    private fun tags(key: ByteArray) = Tags(Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) })

    private class Tags(private val mac: Mac) {
        fun of(slot: Int, x: Long, y: Long): String =
            Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal("$slot|$x|$y".toByteArray()).copyOf(16))
    }
}
