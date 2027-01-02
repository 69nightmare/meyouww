package com.meyouww.feature.cycle

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meyouww.core.designsystem.component.CardLevel
import com.meyouww.core.designsystem.component.CrayonCard
import com.meyouww.core.designsystem.component.SkyChip
import com.meyouww.core.designsystem.component.SkyField
import com.meyouww.core.designsystem.component.SkyIconButton
import com.meyouww.core.designsystem.component.SkyIconSize
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SkyInk
import com.meyouww.core.designsystem.component.SkyTone
import com.meyouww.core.designsystem.component.SwitchRow
import com.meyouww.core.designsystem.component.fill
import com.meyouww.core.designsystem.pet.AnimatedWhity
import com.meyouww.core.designsystem.pet.LivePicture
import com.meyouww.core.designsystem.pet.WHITY_ASPECT
import com.meyouww.core.designsystem.pet.WhityReaction
import com.meyouww.core.designsystem.theme.LocalReducedMotion
import com.meyouww.core.designsystem.theme.LocalSky
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.CycleAsk
import com.meyouww.core.model.CycleDiary
import com.meyouww.core.model.CycleOutlook
import com.meyouww.core.model.CyclePhase
import com.meyouww.core.model.CycleRecord
import com.meyouww.core.model.Said
import com.meyouww.core.model.WhityWarning
import kotlinx.coroutines.delay
import java.time.LocalDate
import com.meyouww.core.designsystem.R as DesignR

/** The way to Whity's answers. */
@Composable
internal fun AskCard(onAsk: () -> Unit) {
    CrayonCard(modifier = Modifier.fillMaxWidth(), fill = SkyTone.Pink.fill(), contentColor = CycleColors.onTone, level = CardLevel.Flat, onClick = onAsk) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            WhityArt("whity_hi", Modifier.size(64.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.ask_title), style = CycleType.item)
                Text(stringResource(R.string.ask_card), style = CycleType.small, color = CycleColors.onToneSoft)
            }
        }
    }
}

@Composable
internal fun AskRoute(diary: CycleDiary, cycles: List<CycleRecord>, outlook: CycleOutlook?, today: LocalDate, viewModel: AskViewModel = hiltViewModel(), onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val facts = remember(diary, cycles, outlook, today, state.dates, state.felt) { CycleAsk.facts(diary, cycles, outlook, today, state.dates, state.felt) }
    DisposableEffect(viewModel) { onDispose { viewModel.close() } }
    AskPage(state, firstQuestions(diary, outlook), facts, viewModel::agree, viewModel::leave, viewModel::dates, viewModel::felt, { viewModel.send(it, facts) }, onBack)
}

@Composable
internal fun firstQuestions(diary: CycleDiary, outlook: CycleOutlook?): List<String> = stringArrayResource(
    when {
        diary.goal == "pregnant" -> R.array.ask_start_pregnant
        diary.goal == "conceive" -> R.array.ask_start_conceive
        diary.goal == "contraception" -> R.array.ask_start_pill
        (outlook?.lateBy ?: 0) > 0 -> R.array.ask_start_late
        outlook?.phase == CyclePhase.Period -> R.array.ask_start_period
        outlook?.phase == CyclePhase.Luteal -> R.array.ask_start_luteal
        else -> R.array.ask_start_other
    },
).toList()

/** First what happens with her questions and what Whity may read; after her yes, the talk. */
@Composable
internal fun AskPage(
    state: AskState,
    first: List<String>,
    facts: List<String>,
    onAgree: () -> Unit,
    onLeave: () -> Unit,
    onDates: (Boolean) -> Unit,
    onFelt: (Boolean) -> Unit,
    onSend: (String) -> Unit,
    onBack: () -> Unit,
) {
    if (!state.agreed) {
        CyclePage(stringResource(R.string.ask_title), onBack) {
            ToneCard(SkyTone.Pink) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    WhityFace("happy", moving = true, Modifier.height(110.dp).width(110.dp * WHITY_ASPECT))
                    Text(stringResource(R.string.ask_hi), style = CycleType.title, textAlign = TextAlign.Center)
                }
            }
            CrayonCard(modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ask_before), style = CycleType.title, modifier = Modifier.semantics { heading() })
                for (line in listOf(R.string.ask_before_1, R.string.ask_before_2, R.string.ask_before_3, R.string.ask_before_4)) Text("•  " + stringResource(line), style = CycleType.body)
            }
            MayRead(state, facts, onDates, onFelt)
            CycleButton(stringResource(R.string.ask_agree), onClick = onAgree, block = true)
            Text(stringResource(R.string.ask_foot_first), style = CycleType.small, color = SkyInk.onSky, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        return
    }
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val sky = LocalSky.current?.colors
        val above = sky?.let { listOf(Color(it.top), Color(it.middle), Color(it.bottom)) } ?: listOf(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background)
        val ink = if (sky != null) SkyInk.onSky else MaterialTheme.colorScheme.onBackground
        var looking by rememberSaveable { mutableStateOf(false) }
        var words by rememberSaveable { mutableStateOf("") }
        val list = rememberLazyListState()
        val name = state.name
        val hello = Said(false, if (name.isEmpty()) stringResource(R.string.ask_hello) else stringResource(R.string.ask_hello_name, name), "happy")
        val all = listOf(hello) + state.talk
        // To the question she just asked, so the answer is read from its beginning.
        LaunchedEffect(state.talk.size) { if (state.talk.isNotEmpty()) list.animateScrollToItem((if (looking) 1 else 0) + all.indexOfLast { it.mine }) }
        fun send(text: String) {
            onSend(text)
            words = ""
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(above))) {
            Column(Modifier.fillMaxSize().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 620.dp).safeDrawingPadding().padding(horizontal = 16.dp).padding(top = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    SkyIconButton(SkyIcons.Back, contentDescription = stringResource(R.string.cycle_back), onClick = onBack, size = SkyIconSize.Small)
                    Text(stringResource(R.string.ask_title), style = CycleType.big, color = ink, modifier = Modifier.weight(1f).semantics { heading() })
                    SkyIconButton(SkyIcons.Lock, contentDescription = stringResource(R.string.ask_may), onClick = { looking = !looking }, size = SkyIconSize.Small)
                }
                LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 14.dp)) {
                    if (looking) item("may") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            MayRead(state, facts, onDates, onFelt)
                            CycleButton(stringResource(R.string.ask_leave), onClick = onLeave, kind = CycleButtonKind.Pink, block = true)
                        }
                    }
                    itemsIndexed(all, key = { i, _ -> i }) { i, said ->
                        when {
                            said.mine -> Mine(said.text.orEmpty())
                            else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                said.warning?.let { WarningCard(it) }
                                if (said.text != null) WhitySays(said.text!!, said.mood, newest = !state.busy && i == all.lastIndex)
                            }
                        }
                    }
                    if (state.busy) item("thinking") {
                        val thinking = stringResource(R.string.ask_thinking)
                        Box(Modifier.semantics { contentDescription = thinking; liveRegion = LiveRegionMode.Polite }) { WhityFace("thinking", moving = true, Modifier.size(132.dp, 104.dp)) }
                    } else item("next") { Ideas(state.next ?: first, ::send) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    SkyField(
                        value = words, onValueChange = { words = it.take(CycleAsk.LONGEST) }, placeholder = stringResource(R.string.ask_hint), corner = 28.dp, singleLine = false, maxLines = 4, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { if (!state.busy) send(words) }),
                    )
                    SkyIconButton(SkyIcons.Send, contentDescription = stringResource(R.string.ask_send), onClick = if (words.isNotBlank() && !state.busy) ({ send(words) }) else null)
                }
                Text(stringResource(R.string.ask_foot), style = CycleType.small, color = ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Ideas(ideas: List<String>, onPick: (String) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    ideas.forEach { idea -> SkyChip(idea, onClick = { onPick(idea) }) }
}

/** Her two switches, and the very lines that go along with a question. */
@Composable
private fun MayRead(state: AskState, facts: List<String>, onDates: (Boolean) -> Unit, onFelt: (Boolean) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    CrayonCard(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.ask_may), style = CycleType.title, modifier = Modifier.semantics { heading() })
        SwitchRow(stringResource(R.string.ask_dates), state.dates, onDates)
        SwitchRow(stringResource(R.string.ask_felt), state.felt, onFelt)
        CycleButton(stringResource(R.string.ask_exactly), onClick = { open = !open }, kind = CycleButtonKind.Pink, small = true)
        if (open) facts.ifEmpty { listOf(stringResource(R.string.ask_nothing)) }.forEach { Text("•  $it", style = CycleType.small) }
        Text(stringResource(R.string.ask_never), style = CycleType.small, color = MeyouwwTheme.crayon.textSoft)
    }
}

@Composable
private fun Mine(text: String) = Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
    Text(text, style = CycleType.body, color = Color.White, modifier = Modifier.widthIn(max = 320.dp).background(Color(0xFFC7386B), RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp)).padding(horizontal = 16.dp, vertical = 11.dp))
}

/** Found by fixed rules, so it is there whatever the AI says. */
@Composable
private fun WarningCard(warning: WhityWarning) {
    val context = LocalContext.current
    val dark = Color(0xFF5B1220)
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().background(Color(0xFFFFE0E0), RoundedCornerShape(24.dp)).border(2.dp, Color(0xFFD43A4F), RoundedCornerShape(24.dp)).padding(18.dp).semantics { liveRegion = LiveRegionMode.Assertive },
    ) {
        Text("🚨 " + warning.title, style = CycleType.title, color = dark)
        Text(warning.text, style = CycleType.body, color = dark)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            numbersFor(warning.kind).forEach { number ->
                // Opens the phone with the number in it: she presses call herself.
                CycleButton(stringResource(R.string.ask_call, number), onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))) } }, small = true)
            }
        }
    }
}

internal fun numbersFor(kind: String): List<String> = when (kind) {
    "crisis" -> listOf("112", "14416")
    "violence" -> listOf("112", "181")
    else -> listOf("112")
}

/** What she does when she is petted, by turns; too much of it makes her dizzy. The words are in ask_boops. */
private val boops = listOf("happy", "comfort", "love", "happy", "puzzled")

/** Her words, with her looking over their edge. She moves in the [newest] one, and in any she is petted in. */
@Composable
internal fun WhitySays(text: String, mood: String, newest: Boolean) {
    var petted by remember { mutableIntStateOf(0) }
    var reacting by remember { mutableStateOf(false) }
    val words = stringArrayResource(R.array.ask_boops)
    val haptics = LocalHapticFeedback.current
    val still = LocalReducedMotion.current
    val at = (petted - 1).coerceAtLeast(0) % boops.size
    LaunchedEffect(petted) {
        if (petted == 0) return@LaunchedEffect
        delay(1_500)
        reacting = false
    }
    val squash by animateFloatAsState(if (reacting && !still) 1.08f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "boop")
    Column {
        val pet = stringResource(R.string.ask_pet)
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.zIndex(1f).offset(y = 9.dp)) {
            Box(
                Modifier.padding(start = 12.dp).height(92.dp).width(92.dp * WHITY_ASPECT)
                    .graphicsLayer { scaleX = squash; scaleY = squash; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f) }
                    .clickable(remember { MutableInteractionSource() }, indication = null) {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        petted++
                        reacting = true
                    }
                    .semantics { contentDescription = pet },
            ) { WhityFace(if (reacting) boops[at] else mood, moving = newest || reacting, Modifier.fillMaxSize()) }
            if (reacting) Text(
                words[at % words.size], style = CycleType.label, color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 10.dp).background(MeyouwwTheme.crayon.card, RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)).padding(horizontal = 12.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        CrayonCard(modifier = Modifier.widthIn(max = 480.dp).semantics { if (newest) liveRegion = LiveRegionMode.Polite }) { Text(text, style = CycleType.body) }
    }
}

/** Her sticker for a mood the server knows (MOODS in _shared/ask.ts); web/ask.mjs has the same. */
@Composable
internal fun WhityFace(mood: String, moving: Boolean, modifier: Modifier) {
    val reaction = when (mood) {
        "happy" -> WhityReaction.Tap
        "love" -> WhityReaction.Love
        "comfort" -> WhityReaction.Pet
        "treat" -> WhityReaction.Treat
        "sleepy" -> WhityReaction.Sleepy
        "puzzled" -> WhityReaction.Dizzy
        else -> WhityReaction.Watch
    }
    when {
        mood == "thinking" -> LivePicture(DesignR.raw.whity_live_p23_10, DesignR.drawable.whity_p23_10, modifier)
        mood == "laugh" && moving -> LivePicture(DesignR.raw.whity_live_p23_02, DesignR.drawable.whity_p23_02, modifier)
        mood == "laugh" -> Image(painterResource(DesignR.drawable.whity_p23_02), contentDescription = null, contentScale = ContentScale.Fit, modifier = modifier)
        moving -> AnimatedWhity(reaction, modifier)
        else -> Image(painterResource(reaction.still), contentDescription = null, contentScale = ContentScale.Fit, modifier = modifier)
    }
}
