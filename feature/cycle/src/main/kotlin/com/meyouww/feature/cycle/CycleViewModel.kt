package com.meyouww.feature.cycle

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meyouww.core.data.common.Outcome
import com.meyouww.core.data.cycle.CycleRepository
import com.meyouww.core.data.friends.FriendsRepository
import com.meyouww.core.data.profile.ProfileRepository
import com.meyouww.core.model.CycleDiary
import com.meyouww.core.model.CycleExtras
import com.meyouww.core.model.CycleInfo
import com.meyouww.core.model.CycleLog
import com.meyouww.core.model.CycleMath
import com.meyouww.core.model.Friend
import com.meyouww.core.model.RelationshipLevel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement

/** One section of Space besides Doodles: my own cycle, or a girlfriend's she shares (or could share). */
sealed interface CycleSection {
    val key: String

    data class Mine(val info: CycleInfo?, val partner: Friend?) : CycleSection {
        override val key: String get() = "mine"
    }

    /** Hers, shared with me: [info] is null while it loads, and has status "not_shared" if she doesn't (yet). */
    data class Hers(val friend: Friend, val info: CycleInfo?) : CycleSection {
        override val key: String get() = "hers:" + friend.id
    }
}

/** What the cycle screens can ask for (the ViewModel in the app; a stand-in in previews). */
interface CycleActions {
    fun refresh()
    fun save(ownerId: String?, add: Collection<LocalDate>, remove: Collection<LocalDate>)
    fun share(partnerId: String?, allowEdit: Boolean = false)

    /** Keeps a page of her diary, or changes what she tracks for. */
    fun write(log: CycleLog) {}
    fun goal(goal: String, since: LocalDate?) {}

    /** Keeps what she reads, answers and takes ([key] of the extras). [shown] is what the page shows meanwhile. */
    fun keep(key: String, value: JsonElement?, shown: (CycleExtras) -> CycleExtras) {}

    /** One day on or off, on mine ([ownerId] null) or hers; answers whether it was saved. */
    suspend fun mark(ownerId: String?, day: LocalDate, on: Boolean): Boolean {
        if (on) save(ownerId, listOf(day), emptyList()) else save(ownerId, emptyList(), listOf(day))
        return true
    }
}

data class CycleUiState(
    val sections: List<CycleSection> = emptyList(),
    val busy: Boolean = false,
    /** The last save didn't go through. */
    val failed: Boolean = false,
    /** Her own tracker couldn't be loaded (offline, or the server doesn't have it yet). */
    val loadFailed: Boolean = false,
    /** The reminder two days before her period is on (this phone). */
    val remindOn: Boolean = true,
    /** She set up before the setup asked for her last period's end: ask once more (this phone). */
    val askSetupAgain: Boolean = false,
    /** Her diary; null until it is loaded (or when the server doesn't have it yet): then the page is as before. */
    val diary: CycleDiary? = null,
    /** The reminders she added (this phone). */
    val nudges: Set<CycleNudge> = emptySet(),
    /** Whity shares her treats on period days (this phone). */
    val care: Boolean = true,
    /** Her cycle is behind the phone's lock, and what reminders say doesn't give it away (this phone). */
    val locked: Boolean = false,
    val quiet: Boolean = false,
)

private data class Local(
    val busy: Boolean = false,
    val failed: Boolean = false,
    val loadFailed: Boolean = false,
    val remindOn: Boolean = true,
    val setupV2Done: Boolean = false,
    val nudges: Set<CycleNudge> = emptySet(),
    val care: Boolean = true,
    val locked: Boolean = false,
    val quiet: Boolean = false,
)

@HiltViewModel
class CycleViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val cycles: CycleRepository,
    private val profiles: ProfileRepository,
    private val friends: FriendsRepository,
) : ViewModel(), CycleActions {
    private val local = MutableStateFlow(Local(remindOn = CycleReminders.enabled(context), setupV2Done = CycleReminders.setupV2Done(context), nudges = CycleNudges.on(context), care = WhityCare.enabled(context), locked = CycleLock.on(context), quiet = CycleReminders.quiet(context)))

    init {
        // Whenever her dates change, the reminder is re-booked from them (or cancelled).
        viewModelScope.launch { combine(cycles.mine, cycles.diary) { info, diary -> info to diary }.collect { (info, diary) -> rebook(info, diary) } }
    }

    /**
     * Women get their own section. Someone whose girlfriend (partner level) shares her cycle gets
     * hers; a man with a girlfriend who hasn't shared gets a section that says how she can.
     */
    val state: StateFlow<CycleUiState> = combine(profiles.profile, friends.friends, combine(cycles.mine, cycles.diary) { a, b -> a to b }, cycles.shared, local) { profile, list, (mine, diary), shared, l ->
        val partners = list.orEmpty().filter { it.levelValue == RelationshipLevel.Partner }
        val sections = buildList {
            if (profile?.gender == "female") add(CycleSection.Mine(mine, partners.firstOrNull()))
            val sharedBy = shared.orEmpty().filter { it.status == "ok" }.associateBy { it.owner?.id }
            partners.forEach { partner ->
                val info = sharedBy[partner.id]
                when {
                    info != null -> add(CycleSection.Hers(partner, info))
                    // Not shared: shown to a man with a girlfriend, so he knows it's there.
                    profile?.gender == "male" -> add(CycleSection.Hers(partner, CycleInfo(status = "not_shared", mine = false, owner = partner.card)))
                }
            }
        }
        CycleUiState(sections, l.busy, l.failed, l.loadFailed, l.remindOn, askSetupAgain = mine?.setUp == true && !l.setupV2Done, diary = diary, nudges = l.nudges, care = l.care, locked = l.locked, quiet = l.quiet)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CycleUiState())

    override fun refresh() {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        if (profiles.profile.value == null) profiles.refresh()
        if (friends.friends.value == null) friends.refreshFriends()
        val profile = profiles.profile.value
        val mineOk = profile?.gender != "female" || cycles.refreshMine() is Outcome.Success
        local.update { it.copy(loadFailed = !mineOk) }
        if (profile?.gender == "female") cycles.refreshDiary()
        cycles.refreshShared()
    }

    /**
     * First time (or a change): her gap and length, and when her last period started and ended
     * ([lastEnd] null: still going). Asked again, the period she marked last is replaced by these dates.
     */
    fun setup(cycleDays: Int, periodDays: Int, lastStart: LocalDate?, lastEnd: LocalDate?, shareWith: String?) = act {
        val today = LocalDate.now()
        val ok = cycles.setup(cycleDays, periodDays).isOk()
        if (ok && lastStart != null) {
            val days = CycleMath.rangeDays(lastStart, lastEnd, today)
            val previous = cycles.mine.value?.dates.orEmpty()
            val latest = CycleMath.periods(previous).lastOrNull()
                ?.takeIf { ChronoUnit.DAYS.between(it.start, today) <= REPLACE_WITHIN_DAYS }
            val stale = latest?.let { run -> previous.filter { it in run && it !in days } }.orEmpty()
            if (stale.isNotEmpty()) cycles.mark(null, stale, false)
            cycles.mark(null, days.filter { it !in previous }, true)
            CycleReminders.markSetupV2Done(context)
            local.update { it.copy(setupV2Done = true) }
        }
        if (ok && shareWith != null) cycles.share(shareWith)
        cycles.refreshMine()
        ok
    }

    /** The reminder two days before her period, on or off (this phone). */
    fun setReminder(on: Boolean) {
        CycleReminders.setEnabled(context, on)
        local.update { it.copy(remindOn = on) }
        if (on) rebook(cycles.mine.value, cycles.diary.value)
    }

    fun setNudge(nudge: CycleNudge, on: Boolean) {
        CycleNudges.set(context, nudge, on)
        local.update { it.copy(nudges = CycleNudges.on(context)) }
    }

    fun setCare(on: Boolean) {
        WhityCare.setEnabled(context, on)
        local.update { it.copy(care = on) }
    }

    fun setLocked(on: Boolean) {
        CycleLock.set(context, on)
        local.update { it.copy(locked = on) }
    }

    fun setQuiet(on: Boolean) {
        CycleReminders.setQuiet(context, on)
        local.update { it.copy(quiet = on) }
    }

    override fun write(log: CycleLog) = act { cycles.write(log).isOk() }

    override fun keep(key: String, value: JsonElement?, shown: (CycleExtras) -> CycleExtras) {
        viewModelScope.launch {
            val ok = cycles.keep(key, value, shown).isOk()
            local.update { it.copy(failed = !ok) }
        }
    }

    override fun goal(goal: String, since: LocalDate?) = act { cycles.goal(goal, since).isOk() }

    private fun rebook(info: CycleInfo?, diary: CycleDiary?) {
        if (info == null) return
        val today = LocalDate.now()
        // While she is pregnant there is no period to wait for.
        val outlook = if (info.setUp && diary?.pregnantSince == null) CycleMath.outlook(info.dates, info.cycleDays, info.periodDays, today, diary?.logs.orEmpty()) else null
        WhityCare.remember(context, outlook, today)
        CycleNudges.remember(context, outlook, writtenToday = diary?.logs?.any { it.date == today } == true, takenToday = diary?.logs?.any { it.date == today && it.pill } == true, plan = diary?.extras?.method?.takeIf { diary.goal == "contraception" })
        if (outlook == null) CycleReminders.cancel(context) else CycleReminders.schedule(context, outlook.nextStart, outlook.cycleDays)
    }

    /** Saves the calendar: [add] marked, [remove] unmarked, on mine ([ownerId] null) or hers. */
    override fun save(ownerId: String?, add: Collection<LocalDate>, remove: Collection<LocalDate>) = act {
        val a = if (add.isEmpty()) true else cycles.mark(ownerId, add.sorted(), true).isOk()
        val r = if (remove.isEmpty()) true else cycles.mark(ownerId, remove.sorted(), false).isOk()
        a && r
    }

    override suspend fun mark(ownerId: String?, day: LocalDate, on: Boolean): Boolean =
        viewModelScope.async { cycles.mark(ownerId, listOf(day), on).isOk() }.await()

    override fun share(partnerId: String?, allowEdit: Boolean) = act { cycles.share(partnerId, allowEdit).isOk() }

    fun forget() = act { cycles.forget().isOk() }

    private fun act(block: suspend () -> Boolean) {
        viewModelScope.launch {
            local.update { it.copy(busy = true, failed = false) }
            val ok = block()
            local.update { it.copy(busy = false, failed = !ok) }
        }
    }

    private fun Outcome<Boolean>.isOk(): Boolean = this is Outcome.Success && value
}

/** Asked again, the period she marked last is replaced if it started within this many days. */
private const val REPLACE_WITHIN_DAYS = 60L
