package com.meyouww.feature.cycle

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.meyouww.core.designsystem.R as PetR
import com.meyouww.core.designsystem.component.CardLevel
import com.meyouww.core.designsystem.component.CrayonCard
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.fill
import com.meyouww.core.designsystem.pet.WhityBubble
import com.meyouww.core.designsystem.pet.WhityBuddy
import com.meyouww.core.designsystem.pet.WhityCue
import com.meyouww.core.designsystem.pet.WhityPetState
import com.meyouww.core.designsystem.pet.WhityPetStore
import com.meyouww.core.designsystem.pet.WhityReaction
import com.meyouww.core.designsystem.pet.WhityTreat
import com.meyouww.core.designsystem.pet.picture
import java.time.LocalDate

/** Whity on a period day: something kind, a treat out of her own jar, and a tip. */
@Composable
internal fun WhityCareCard(dayOfPeriod: Int, today: LocalDate) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val pet by remember(context) { WhityPetStore.state(context) }.collectAsState()
    val treat = WhityTreat.on(today)
    // A new morning fills the jar.
    LaunchedEffect(today) { WhityPetStore.update(context) }
    var turn by remember(today) { mutableIntStateOf(WhityCare.turn(context, today)) }
    var given by remember(today) { mutableStateOf(false) }
    var cue by remember { mutableStateOf<WhityCue?>(null) }
    val pop = remember { Animatable(1f) }
    LaunchedEffect(given, turn) {
        if (given) {
            pop.snapTo(0f)
            pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
        }
    }
    val lines = stringArrayResource(if (given) treat.giving else WhityCare.opening(dayOfPeriod))
    val tips = stringArrayResource(R.array.care_tips)
    CrayonCard(modifier = Modifier.fillMaxWidth(), level = CardLevel.Raised, fill = SkyTone.Pink.fill()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.care_title), style = CycleType.title, modifier = Modifier.weight(1f).semantics { heading() })
            Text(stringResource(R.string.care_day, dayOfPeriod), style = CycleType.sub)
        }
        Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.heightIn(min = 82.dp), contentAlignment = Alignment.BottomCenter) {
                WhityBubble(lines[WhityCare.line(lines.size, today, if (given) turn else 0)], Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            Box(contentAlignment = Alignment.BottomCenter) {
                WhityBuddy(width = 156.dp, cue = cue, corner = false)
                if (given) {
                    Image(
                        painterResource(treat.picture), null,
                        Modifier.align(Alignment.BottomEnd).offset(x = 38.dp, y = 4.dp).size(72.dp).graphicsLayer {
                            scaleX = pop.value
                            scaleY = pop.value
                            translationX = (1f - pop.value) * -46.dp.toPx()
                            rotationZ = (1f - pop.value) * -40f
                        },
                    )
                }
            }
        }
        // White by night, too, like her bubble: the card stays pink. Her jar: three each morning, up to six with what you do together.
        val left = pluralStringResource(PetR.plurals.whity_treats_left, pet.treats, pet.treats)
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp).clearAndSetSemantics { contentDescription = left },
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            repeat(WhityPetState.JAR_SIZE) { i ->
                Box(Modifier.size(44.dp).background(Color.White.copy(alpha = if (i < pet.treats) .95f else .45f), CircleShape), contentAlignment = Alignment.Center) {
                    if (i < pet.treats) Image(painterResource(treat.picture), null, Modifier.size(32.dp))
                }
            }
        }
        Text(stringResource(if (pet.treats > 0) R.string.care_offer else R.string.care_empty), style = CycleType.body, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        CycleButton(
            stringResource(R.string.care_take),
            onClick = {
                if (WhityPetStore.give(context)) {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    turn = WhityCare.next(context, today)
                    given = true
                    cue = WhityCue(WhityReaction.Love)
                }
            },
            enabled = pet.treats > 0, block = true,
        )
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .8f)).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("💡 " + stringResource(R.string.care_tip), style = CycleType.title, modifier = Modifier.semantics { heading() })
            Text(tips[WhityCare.line(tips.size, today, turn)], style = CycleType.body, minLines = 3, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            CycleButton(
                stringResource(R.string.care_another),
                onClick = {
                    turn = WhityCare.next(context, today)
                    given = false
                },
                kind = CycleButtonKind.Quiet, small = true, modifier = Modifier.align(Alignment.End),
            )
        }
    }
}
