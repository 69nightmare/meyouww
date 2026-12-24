package com.meyouww.app

import android.content.Context
import com.meyouww.core.data.auth.AuthRepository
import com.meyouww.core.data.device.DeviceRepository
import com.meyouww.core.data.common.Outcome
import com.meyouww.core.designsystem.pet.WhityOutfit
import com.meyouww.core.designsystem.pet.WhityPetStore
import com.meyouww.core.designsystem.pet.WhityRules
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps Whity's days in a row and her outfit the same on all of a person's devices. Without a network she just waits. */
@Singleton
class WhityTogether @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val devices: DeviceRepository,
    private val auth: AuthRepository,
) {
    /** Runs while the app is signed in: now, on every new day, and whenever something is unlocked or put on. */
    suspend fun keep() {
        val owner = auth.currentUserId() ?: return
        WhityPetStore.belongTo(context, owner)
        WhityPetStore.update(context)
        WhityPetStore.state(context).map { listOf(it.day, it.bestStreak, it.outfit) }.distinctUntilChanged().collectLatest {
            // Trying on a few outfits tells only the last one.
            delay(600)
            for (wait in listOf(0L, 5_000L, 60_000L, 600_000L)) {
                delay(wait)
                if (auth.currentUserId() != owner) return@collectLatest
                if (sync()) break
            }
        }
    }

    private suspend fun sync(): Boolean {
        val mine = WhityPetStore.update(context)
        val r = (devices.syncWhity(mine.day, mine.streak, mine.bestStreak, mine.outfit?.wire.orEmpty(), chosen = mine.outfit != mine.agreedOutfit) as? Outcome.Success)?.value ?: return false
        val outfit = WhityOutfit.forStreaks.firstOrNull { it.wire == r.outfit }
        WhityPetStore.update(context) { WhityRules.join(it, r.day, r.streak, r.best, outfit, asked = mine.outfit) }
        return true
    }
}

/** Its name on the website and the server: PartyHat is party_hat. */
internal val WhityOutfit.wire: String get() = name.replace(Regex("(?<=[a-z])(?=[A-Z])"), "_").lowercase()
