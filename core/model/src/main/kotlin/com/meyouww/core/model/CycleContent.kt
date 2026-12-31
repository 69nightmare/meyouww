package com.meyouww.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Everything there is to read on the cycle pages: stories, courses, the questions of the self-checks, pregnancy week by
 * week and tips for a partner. One file (feature/cycle, assets/cycle/content.json); the website has a copy of it.
 */
@Serializable
data class CycleContent(
    val stories: List<StoryPage> = emptyList(),
    val journeys: List<Course> = emptyList(),
    val shelves: List<List<String>> = emptyList(),
    val signs: Map<String, SignText> = emptyMap(),
    val checks: Map<String, CheckText> = emptyMap(),
    val weeks: Map<String, WeekText> = emptyMap(),
    val partner: Map<String, PartnerText> = emptyMap(),
    val methods: Map<String, List<String>> = emptyMap(),
    val missed: Map<String, String> = emptyMap(),
    val calm: List<Sound> = emptyList(),
    val breaths: List<Breath> = emptyList(),
) {
    val asStories: List<Story> get() = stories.map { Story(it.id, it.topics.toSet(), it.goals.toSet()) }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun read(text: String): CycleContent = json.decodeFromString(serializer(), text)
    }
}

/** A few cards to tap through. Each card is a heading and its words. */
@Serializable
data class StoryPage(
    val id: String, val title: String, val picture: String, val tone: String, val art: String, val shelf: String,
    val topics: List<String> = emptyList(), val goals: List<String> = emptyList(), val source: String = "", val cards: List<List<String>> = emptyList(),
)

@Serializable
data class Course(val id: String, val title: String, val picture: String, val tone: String, val art: String, val goals: List<String> = emptyList(), val intro: String, val sessions: List<Session>) {
    val asJourney: Journey get() = Journey(id, sessions.size)
}

/** One sitting of a course: what to read, and one thing to do. */
@Serializable
data class Session(val title: String, val minutes: Int, val words: List<String>, val `do`: String)

@Serializable
data class SignText(val ask: String, val name: String)

@Serializable
data class CheckText(val title: String, val picture: String, val intro: String, val strong: String, val some: String, val no: String, val ask: List<String>, val source: String)

@Serializable
data class WeekText(val baby: String, val you: String, val todo: List<String> = emptyList())

@Serializable
data class PartnerText(val title: String, val tips: List<String>, val know: String)

@Serializable
data class Sound(val id: String, val title: String, val picture: String)

/** Seconds to breathe in, hold, breathe out and hold. */
@Serializable
data class Breath(val id: String, val title: String, val steps: List<Int>, val why: String)
