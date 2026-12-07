package com.meyouww.feature.cycle

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meyouww.core.data.common.Outcome
import com.meyouww.core.data.cycle.CycleRepository
import com.meyouww.core.data.friends.FriendsRepository
import com.meyouww.core.data.profile.ProfileRepository
import com.meyouww.core.model.CycleInfo
import com.meyouww.core.model.Friend
import com.meyouww.core.model.RelationshipLevel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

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

data class CycleUiState(
    val sections: List<CycleSection> = emptyList(),
    val busy: Boolean = false,
    /** The last save didn't go through. */
    val failed: Boolean = false,
    /** Her own tracker couldn't be loaded (offline, or the server doesn't have it yet). */
    val loadFailed: Boolean = false,
)

private data class Local(val busy: Boolean = false, val failed: Boolean = false, val loadFailed: Boolean = false)

@HiltViewModel
class CycleViewModel @Inject constructor(
    private val cycles: CycleRepository,
    private val profiles: ProfileRepository,
    private val friends: FriendsRepository,
) : ViewModel() {
    private val local = MutableStateFlow(Local())

    /**
     * Women get their own section. Someone whose girlfriend (partner level) shares her cycle gets
     * hers; a man with a girlfriend who hasn't shared gets a section that says how she can.
     */
    val state: StateFlow<CycleUiState> = combine(profiles.profile, friends.friends, cycles.mine, cycles.shared, local) { profile, list, mine, shared, l ->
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
        CycleUiState(sections, l.busy, l.failed, l.loadFailed)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CycleUiState())

    fun refresh() = viewModelScope.launch {
        if (profiles.profile.value == null) profiles.refresh()
        if (friends.friends.value == null) friends.refreshFriends()
        val profile = profiles.profile.value
        val mineOk = profile?.gender != "female" || cycles.refreshMine() is Outcome.Success
        local.update { it.copy(loadFailed = !mineOk) }
        cycles.refreshShared()
    }

    /** First time (or a change): her gap and length, and the day her last period started. */
    fun setup(cycleDays: Int, periodDays: Int, lastStart: LocalDate?, shareWith: String?) = act {
        val ok = cycles.setup(cycleDays, periodDays).isOk()
        if (ok && lastStart != null) {
            val days = com.meyouww.core.model.CycleMath.setupDays(lastStart, periodDays, LocalDate.now())
            cycles.mark(null, days, true)
        }
        if (ok && shareWith != null) cycles.share(shareWith)
        cycles.refreshMine()
        ok
    }

    /** Saves the calendar: [add] marked, [remove] unmarked, on mine ([ownerId] null) or hers. */
    fun save(ownerId: String?, add: Collection<LocalDate>, remove: Collection<LocalDate>) = act {
        val a = if (add.isEmpty()) true else cycles.mark(ownerId, add.sorted(), true).isOk()
        val r = if (remove.isEmpty()) true else cycles.mark(ownerId, remove.sorted(), false).isOk()
        a && r
    }

    fun share(partnerId: String?) = act { cycles.share(partnerId).isOk() }

    fun forget() = act { cycles.forget().isOk() }

    private fun act(block: suspend () -> Boolean) = viewModelScope.launch {
        local.update { it.copy(busy = true, failed = false) }
        val ok = block()
        local.update { it.copy(busy = false, failed = !ok) }
    }

    private fun Outcome<Boolean>.isOk(): Boolean = this is Outcome.Success && value
}
