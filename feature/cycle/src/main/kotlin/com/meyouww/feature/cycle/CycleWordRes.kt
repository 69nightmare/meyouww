package com.meyouww.feature.cycle

import com.meyouww.core.model.CyclePhase
import com.meyouww.core.model.CycleSign

/** One thing she can write down: its word on the server, its name and its picture. */
internal class LogWord(val word: String, val name: Int, val picture: String)

/** A row of the log: [one] when only one of them can be true. */
internal data class LogGroup(val field: String, val title: Int, val one: Boolean, val words: List<LogWord>)

/** Made by scripts/cycle_words.py together with web/cycle-log.mjs. Change it there. */
internal object CycleWordRes {
    val groups = listOf(
        LogGroup("flow", R.string.cw_flow, true, listOf(
            LogWord("spotting", R.string.cw_flow_spotting, "🌸"),
            LogWord("light", R.string.cw_flow_light, "💧"),
            LogWord("medium", R.string.cw_flow_medium, "🩸"),
            LogWord("heavy", R.string.cw_flow_heavy, "🌊"),
        )),
        LogGroup("symptoms", R.string.cw_symptoms, false, listOf(
            LogWord("fine", R.string.cw_symptoms_fine, "👌"),
            LogWord("cramps", R.string.cw_symptoms_cramps, "😖"),
            LogWord("headache", R.string.cw_symptoms_headache, "🤕"),
            LogWord("backache", R.string.cw_symptoms_backache, "🦴"),
            LogWord("tender_breasts", R.string.cw_symptoms_tender_breasts, "💗"),
            LogWord("bloating", R.string.cw_symptoms_bloating, "🎈"),
            LogWord("acne", R.string.cw_symptoms_acne, "🔴"),
            LogWord("tired", R.string.cw_symptoms_tired, "🥱"),
            LogWord("nausea", R.string.cw_symptoms_nausea, "🤢"),
            LogWord("cravings", R.string.cw_symptoms_cravings, "🍫"),
            LogWord("poor_sleep", R.string.cw_symptoms_poor_sleep, "🌙"),
            LogWord("dizzy", R.string.cw_symptoms_dizzy, "💫"),
            LogWord("hot_flushes", R.string.cw_symptoms_hot_flushes, "🔥"),
            LogWord("constipation", R.string.cw_symptoms_constipation, "🐢"),
            LogWord("diarrhoea", R.string.cw_symptoms_diarrhoea, "🚽"),
            LogWord("pelvic_pain", R.string.cw_symptoms_pelvic_pain, "⚡"),
            LogWord("joint_pain", R.string.cw_symptoms_joint_pain, "🦵"),
            LogWord("night_sweats", R.string.cw_symptoms_night_sweats, "💦"),
            LogWord("swollen_legs", R.string.cw_symptoms_swollen_legs, "🦶"),
            LogWord("heartburn", R.string.cw_symptoms_heartburn, "🌶️"),
            LogWord("itching", R.string.cw_symptoms_itching, "🐜"),
            LogWord("dry", R.string.cw_symptoms_dry, "🏜️"),
        )),
        LogGroup("feelings", R.string.cw_feelings, false, listOf(
            LogWord("calm", R.string.cw_feelings_calm, "😌"),
            LogWord("happy", R.string.cw_feelings_happy, "😊"),
            LogWord("energetic", R.string.cw_feelings_energetic, "⚡"),
            LogWord("playful", R.string.cw_feelings_playful, "😜"),
            LogWord("loved", R.string.cw_feelings_loved, "🥰"),
            LogWord("sad", R.string.cw_feelings_sad, "😢"),
            LogWord("anxious", R.string.cw_feelings_anxious, "😟"),
            LogWord("irritable", R.string.cw_feelings_irritable, "😤"),
            LogWord("mood_swings", R.string.cw_feelings_mood_swings, "🎭"),
            LogWord("low_energy", R.string.cw_feelings_low_energy, "🔋"),
            LogWord("foggy", R.string.cw_feelings_foggy, "🌫️"),
            LogWord("confident", R.string.cw_feelings_confident, "🦁"),
            LogWord("angry", R.string.cw_feelings_angry, "😠"),
            LogWord("lonely", R.string.cw_feelings_lonely, "🥺"),
            LogWord("numb", R.string.cw_feelings_numb, "😶"),
        )),
        LogGroup("discharge", R.string.cw_discharge, true, listOf(
            LogWord("none", R.string.cw_discharge_none, "🚫"),
            LogWord("sticky", R.string.cw_discharge_sticky, "🍯"),
            LogWord("creamy", R.string.cw_discharge_creamy, "🥛"),
            LogWord("watery", R.string.cw_discharge_watery, "💦"),
            LogWord("egg_white", R.string.cw_discharge_egg_white, "🥚"),
            LogWord("unusual", R.string.cw_discharge_unusual, "❗"),
        )),
        LogGroup("sex", R.string.cw_sex, false, listOf(
            LogWord("none", R.string.cw_sex_none, "🌿"),
            LogWord("protected", R.string.cw_sex_protected, "🛡️"),
            LogWord("unprotected", R.string.cw_sex_unprotected, "❤️"),
            LogWord("high_drive", R.string.cw_sex_high_drive, "💋"),
            LogWord("low_drive", R.string.cw_sex_low_drive, "🧊"),
        )),
        LogGroup("ovulation", R.string.cw_ovulation, true, listOf(
            LogWord("positive", R.string.cw_ovulation_positive, "➕"),
            LogWord("negative", R.string.cw_ovulation_negative, "➖"),
        )),
        LogGroup("pregnancy", R.string.cw_pregnancy, true, listOf(
            LogWord("positive", R.string.cw_pregnancy_positive, "➕"),
            LogWord("faint", R.string.cw_pregnancy_faint, "〰️"),
            LogWord("negative", R.string.cw_pregnancy_negative, "➖"),
        )),
        LogGroup("activity", R.string.cw_activity, false, listOf(
            LogWord("rest", R.string.cw_activity_rest, "🛋️"),
            LogWord("walk", R.string.cw_activity_walk, "🚶"),
            LogWord("yoga", R.string.cw_activity_yoga, "🧘"),
            LogWord("gym", R.string.cw_activity_gym, "🏋️"),
            LogWord("run", R.string.cw_activity_run, "🏃"),
            LogWord("dance", R.string.cw_activity_dance, "💃"),
            LogWord("swim", R.string.cw_activity_swim, "🏊"),
            LogWord("cycling", R.string.cw_activity_cycling, "🚴"),
        )),
        LogGroup("life", R.string.cw_life, false, listOf(
            LogWord("travel", R.string.cw_life_travel, "✈️"),
            LogWord("stress", R.string.cw_life_stress, "😵"),
            LogWord("ill", R.string.cw_life_ill, "🤒"),
            LogWord("alcohol", R.string.cw_life_alcohol, "🍷"),
            LogWord("meditation", R.string.cw_life_meditation, "🕯️"),
            LogWord("smoking", R.string.cw_life_smoking, "🚬"),
            LogWord("late_night", R.string.cw_life_late_night, "🌃"),
        )),
    )

    fun word(field: String, word: String): LogWord? = groups.first { it.field == field }.words.firstOrNull { it.word == word }

    /** A symptom or a mood: the two that patterns look at. */
    fun felt(word: String): LogWord? = word("symptoms", word) ?: word("feelings", word)

    val tips = mapOf(
        CyclePhase.Period to listOf(R.string.cw_tip_period_0, R.string.cw_tip_period_1, R.string.cw_tip_period_2),
        CyclePhase.Follicular to listOf(R.string.cw_tip_follicular_0, R.string.cw_tip_follicular_1, R.string.cw_tip_follicular_2),
        CyclePhase.Fertile to listOf(R.string.cw_tip_fertile_0, R.string.cw_tip_fertile_1, R.string.cw_tip_fertile_2),
        CyclePhase.Luteal to listOf(R.string.cw_tip_luteal_0, R.string.cw_tip_luteal_1, R.string.cw_tip_luteal_2),
        CyclePhase.Late to listOf(R.string.cw_tip_late_0, R.string.cw_tip_late_1, R.string.cw_tip_late_2),
    )
    val signs = mapOf(
        CycleSign.Short to (R.string.cw_sign_short to R.string.cw_sign_short_body),
        CycleSign.Long to (R.string.cw_sign_long to R.string.cw_sign_long_body),
        CycleSign.Varied to (R.string.cw_sign_varied to R.string.cw_sign_varied_body),
        CycleSign.LongPeriod to (R.string.cw_sign_long_period to R.string.cw_sign_long_period_body),
        CycleSign.Spotting to (R.string.cw_sign_spotting to R.string.cw_sign_spotting_body),
        CycleSign.Late to (R.string.cw_sign_late to R.string.cw_sign_late_body),
    )

    /** About how big the baby is in each week. */
    val sizes = mapOf(
        4 to (R.string.cw_week_4 to "🌱"),
        5 to (R.string.cw_week_5 to "🌱"),
        6 to (R.string.cw_week_6 to "🌱"),
        7 to (R.string.cw_week_7 to "🔵"),
        8 to (R.string.cw_week_8 to "🌰"),
        9 to (R.string.cw_week_9 to "🍇"),
        10 to (R.string.cw_week_10 to "🌴"),
        11 to (R.string.cw_week_11 to "🟣"),
        12 to (R.string.cw_week_12 to "🍋"),
        13 to (R.string.cw_week_13 to "🌿"),
        14 to (R.string.cw_week_14 to "🍋"),
        15 to (R.string.cw_week_15 to "🍎"),
        16 to (R.string.cw_week_16 to "🥑"),
        17 to (R.string.cw_week_17 to "🍐"),
        18 to (R.string.cw_week_18 to "🌶️"),
        19 to (R.string.cw_week_19 to "🥭"),
        20 to (R.string.cw_week_20 to "🍌"),
        21 to (R.string.cw_week_21 to "🥕"),
        22 to (R.string.cw_week_22 to "🧡"),
        23 to (R.string.cw_week_23 to "🍊"),
        24 to (R.string.cw_week_24 to "🌽"),
        25 to (R.string.cw_week_25 to "🥦"),
        26 to (R.string.cw_week_26 to "🥬"),
        27 to (R.string.cw_week_27 to "🥬"),
        28 to (R.string.cw_week_28 to "🍆"),
        29 to (R.string.cw_week_29 to "🎃"),
        30 to (R.string.cw_week_30 to "🥒"),
        31 to (R.string.cw_week_31 to "🥥"),
        32 to (R.string.cw_week_32 to "🍌"),
        33 to (R.string.cw_week_33 to "🍍"),
        34 to (R.string.cw_week_34 to "🍈"),
        35 to (R.string.cw_week_35 to "🍈"),
        36 to (R.string.cw_week_36 to "🧡"),
        37 to (R.string.cw_week_37 to "🥬"),
        38 to (R.string.cw_week_38 to "🥬"),
        39 to (R.string.cw_week_39 to "🍉"),
        40 to (R.string.cw_week_40 to "🎃"),
    )
    val trimesters = listOf(R.string.cw_trimester_1, R.string.cw_trimester_2, R.string.cw_trimester_3)
}
