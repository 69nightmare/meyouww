package com.meyouww.feature.cycle

import android.content.Context
import com.meyouww.core.data.cycle.CycleRepository
import com.meyouww.core.designsystem.pet.WhityTreat
import com.meyouww.core.model.CycleOutlook
import com.meyouww.core.model.CyclePhase
import java.time.LocalDate

/** What she says when she gives one of her treats. */
internal val WhityTreat.giving: Int
    get() = when (this) {
        WhityTreat.Cookie -> R.array.care_give_cookie
        WhityTreat.Momo -> R.array.care_give_momo
        WhityTreat.IceCream -> R.array.care_give_ice_cream
        WhityTreat.Bone -> R.array.care_give_bone
        WhityTreat.Laddoo -> R.array.care_give_laddoo
        WhityTreat.Gujiya -> R.array.care_give_gujiya
        WhityTreat.Cupcake -> R.array.care_give_cupcake
    }

/**
 * Whity on period days: she shares the treats of her own jar (three each morning, up to six), with a tip to each. That is only on the cycle page, which only its owner sees. Elsewhere she is just
 * sweeter, and never says why: somebody may be looking at the screen, too.
 *
 * Kept with the rest of the cycle on this phone, so it goes when she signs out ([CycleRepository.forgetOnPhone]).
 */
object WhityCare {
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(CycleRepository.PREFS, Context.MODE_PRIVATE)

    fun enabled(context: Context): Boolean = prefs(context).getBoolean("care_on", true)

    fun setEnabled(context: Context, on: Boolean) = prefs(context).edit().putBoolean("care_on", on).apply()

    /** Whether this is a day for her care: bleeding now, and not pregnant ([outlook] null). */
    fun due(outlook: CycleOutlook?): Boolean = outlook?.phase == CyclePhase.Period

    /** Remembers the days of this period, for the other screens. */
    internal fun remember(context: Context, outlook: CycleOutlook?, today: LocalDate = LocalDate.now()) {
        val on = outlook?.takeIf(::due)
        val until = on?.let { maxOf(it.lastStart.plusDays(it.periodDays - 1L), today) }
        prefs(context).edit().putString("care_from", on?.lastStart?.toString()).putString("care_until", until?.toString()).apply()
    }

    /** For Whity on any screen: be extra sweet today. */
    fun sweet(context: Context): Boolean = enabled(context) && within(day(context, "care_from"), day(context, "care_until"), LocalDate.now())

    internal fun within(from: LocalDate?, until: LocalDate?, today: LocalDate) = from != null && until != null && today in from..until

    private fun day(context: Context, key: String) = prefs(context).getString(key, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** How many times she gave something or told a tip today, so she doesn't repeat herself. */
    internal fun turn(context: Context, today: LocalDate = LocalDate.now()): Int =
        prefs(context).run { if (getString("care_day", null) == today.toString()) getInt("care_turn", 0) else 0 }

    internal fun next(context: Context, today: LocalDate = LocalDate.now()): Int =
        (turn(context, today) + 1).also { prefs(context).edit().putString("care_day", today.toString()).putInt("care_turn", it).apply() }

    /** The first words of the day, by the day of the period. The third day's are for all that follow. */
    internal fun opening(day: Int): Int = when {
        day <= 1 -> R.array.care_day_1
        day == 2 -> R.array.care_day_2
        else -> R.array.care_day_3
    }

    /** Which of [size] lines: another one each time, and each day starts somewhere else. */
    internal fun line(size: Int, today: LocalDate, turn: Int): Int = Math.floorMod(today.toEpochDay() + turn, size)
}
