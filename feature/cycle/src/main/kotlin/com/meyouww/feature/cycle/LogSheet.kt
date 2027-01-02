package com.meyouww.feature.cycle

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.meyouww.core.designsystem.component.RisingSheet
import com.meyouww.core.designsystem.component.SkyIconButton
import com.meyouww.core.designsystem.component.SkyIconSize
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.core.designsystem.component.SwitchRow
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import com.meyouww.core.model.CycleLog
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

/** One page of the diary. [last]: her latest numbers, so weight and temperature start near where they were. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LogSheet(log: CycleLog, last: CycleLog?, pill: Boolean, busy: Boolean, onDismiss: () -> Unit, onSave: (CycleLog) -> Unit) {
    val crayon = MeyouwwTheme.crayon
    RisingSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (crayon.living) crayon.card else MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 10.dp).size(width = 46.dp, height = 5.dp).background(crayon.line, RoundedCornerShape(3.dp))) },
    ) { LogPage(log, last, pill, busy, onSave) }
}

@Composable
internal fun LogPage(log: CycleLog, last: CycleLog?, pill: Boolean, busy: Boolean, onSave: (CycleLog) -> Unit) {
    var page by remember(log.day) { mutableStateOf(log) }
    val crayon = MeyouwwTheme.crayon
    Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column {
                Text(log.date?.let { longDate(it) }.orEmpty(), style = CycleType.big, modifier = Modifier.semantics { heading() })
                Text(stringResource(R.string.cycle_log_private), style = CycleType.small, color = crayon.textSoft)
            }
            // Typing finds a word anywhere on the page.
            var search by rememberSaveable { mutableStateOf("") }
            Field(search, { search = it.take(24) }, stringResource(R.string.log_search), Modifier.fillMaxWidth(), hint = "🔍  " + stringResource(R.string.log_search))
            val looking = search.trim().lowercase()
            CycleWordRes.groups.forEach { group ->
                val found = if (looking.isEmpty()) group else group.copy(words = group.words.filter { looking in stringResource(it.name).lowercase() || looking in stringResource(group.title).lowercase() })
                if (found.words.isNotEmpty()) Group(found, page.words(group.field), all = looking.isNotEmpty()) { word, on -> page = page.with(group.field, choose(group, page.words(group.field), word, on)) }
            }
            Numbers(page, last) { change -> page = change(page) }
            SwitchRow(title = stringResource(if (pill) R.string.cycle_log_pill else R.string.cycle_log_medicine), checked = page.pill, onCheckedChange = { page = page.copy(pill = it) })
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.cycle_log_note), style = CycleType.item, modifier = Modifier.semantics { heading() })
                Field(page.note.orEmpty(), { text -> page = page.copy(note = text.take(500).ifBlank { null }) }, stringResource(R.string.cycle_log_note), Modifier.fillMaxWidth().heightIn(min = 84.dp), lines = 4)
            }
            Spacer(Modifier.size(4.dp))
        }
        CycleButton(stringResource(R.string.cycle_save), onClick = { onSave(page) }, modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp), block = true, loading = busy, enabled = page != log)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Group(group: LogGroup, chosen: List<String>, all: Boolean = false, onChange: (String, Boolean) -> Unit) {
    var more by rememberSaveable(group.field) { mutableStateOf(false) }
    // A long list starts with its first words and what is chosen; the rest is one tap away.
    val shown = if (all || more || group.words.size <= FEW + 2) group.words else group.words.filterIndexed { i, w -> i < FEW || w.word in chosen }
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(stringResource(group.title), style = CycleType.item, modifier = Modifier.semantics { heading() })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            shown.forEach { word -> LogChip(word, word.word in chosen) { on -> onChange(word.word, on) } }
            val rest = group.words.size - shown.size
            if (rest > 0) LogChip(LogWord("more", group.title, "➕"), false, stringResource(R.string.log_more, rest)) { more = true }
        }
    }
}

/** How many words of a long list show at first. */
private const val FEW = 9

/** "None" and "Everything's fine" don't go together with anything else. */
internal fun choose(group: LogGroup, chosen: List<String>, word: String, on: Boolean): List<String> {
    val alone = setOf("none", "fine")
    return when {
        !on -> chosen - word
        group.one -> listOf(word)
        group.field == "sex" && word == "none" -> chosen.filter { it.endsWith("_drive") } + word
        group.field == "sex" && !word.endsWith("_drive") -> chosen - "none" + word
        group.field == "sex" -> chosen.filterNot { it.endsWith("_drive") } + word
        word in alone -> listOf(word)
        else -> chosen - alone + word
    }
}

@Composable
internal fun LogChip(word: LogWord, on: Boolean, text: String = stringResource(word.name), onChange: (Boolean) -> Unit) {
    val crayon = MeyouwwTheme.crayon
    val shape = RoundedCornerShape(22.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier = Modifier
            .heightIn(min = 44.dp)
            .background(if (on) CycleColors.periodSoft else crayon.line.copy(alpha = 0.32f), shape)
            .border(2.dp, if (on) CycleColors.period else Color.Transparent, shape)
            .toggleable(value = on, role = Role.Checkbox, onValueChange = onChange)
            .padding(horizontal = 13.dp, vertical = 8.dp),
    ) {
        Text(word.picture, style = CycleType.item)
        Text(text, style = CycleType.label, color = if (on) CycleColors.ink else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun Numbers(log: CycleLog, last: CycleLog?, onChange: ((CycleLog) -> CycleLog) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.cycle_log_numbers), style = CycleType.item, modifier = Modifier.semantics { heading() })
        NumberRow("💧", stringResource(R.string.cycle_log_water), log.water?.toDouble(), 1.0, 1.0, 1.0..30.0, 0) { n -> onChange { it.copy(water = n?.roundToInt()) } }
        NumberRow("😴", stringResource(R.string.cycle_log_sleep), log.sleep, 8.0, 0.5, 0.0..24.0, 1) { n -> onChange { it.copy(sleep = n) } }
        NumberRow("🌡️", stringResource(R.string.cycle_log_temperature), log.temperature, last?.temperature ?: 36.5, 0.05, 34.0..42.0, 2) { n -> onChange { it.copy(temperature = n) } }
        NumberRow("⚖️", stringResource(R.string.cycle_log_weight), log.weight, last?.weight ?: 55.0, 0.1, 20.0..400.0, 1) { n -> onChange { it.copy(weight = n) } }
    }
}

/** A number to step or to type. Empty until she sets it; the first step starts at [from]. */
@Composable
private fun NumberRow(picture: String, name: String, value: Double?, from: Double, step: Double, range: ClosedFloatingPointRange<Double>, digits: Int, onChange: (Double?) -> Unit) {
    fun show(n: Double?) = n?.let { String.format(Locale.US, "%.${digits}f", it).let { t -> if (digits == 1) t.removeSuffix(".0") else t } }.orEmpty()
    var text by remember(value == null) { mutableStateOf(show(value)) }
    fun move(by: Double) {
        val scale = if (digits == 2) 100.0 else 10.0
        val next = (((value?.plus(by) ?: from) * scale).roundToInt() / scale).coerceIn(range)
        text = show(next)
        onChange(next)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text(picture, style = CycleType.item)
        Text(name, style = CycleType.label, modifier = Modifier.weight(1f))
        SkyIconButton(SkyIcons.Minus, contentDescription = stringResource(R.string.cycle_log_less, name), onClick = { if (value != null) move(-step) }, size = SkyIconSize.Small)
        Field(
            text,
            { typed ->
                text = typed.replace(',', '.').filter { it.isDigit() || it == '.' }.take(6)
                onChange(text.toDoubleOrNull()?.takeIf { it in range })
            },
            name, Modifier.widthIn(min = 72.dp, max = 84.dp), number = true,
        )
        SkyIconButton(SkyIcons.Plus, contentDescription = stringResource(R.string.cycle_log_more, name), onClick = { move(step) }, size = SkyIconSize.Small)
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, name: String, modifier: Modifier, number: Boolean = false, lines: Int = 1, hint: String? = null) {
    val crayon = MeyouwwTheme.crayon
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = lines == 1,
        maxLines = lines,
        textStyle = CycleType.item.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = if (number) TextAlign.Center else TextAlign.Start),
        cursorBrush = SolidColor(CycleColors.period),
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
        modifier = modifier.semantics { contentDescription = name },
        decorationBox = { field ->
            Box(
                Modifier.heightIn(min = 44.dp).background(crayon.line.copy(alpha = 0.32f), RoundedCornerShape(16.dp)).padding(horizontal = 10.dp, vertical = 11.dp),
                contentAlignment = if (number) Alignment.Center else Alignment.TopStart,
            ) {
                if (number && value.isEmpty()) Text("–", style = CycleType.item, color = crayon.textSoft)
                if (hint != null && value.isEmpty()) Text(hint, style = CycleType.label, color = crayon.textSoft)
                field()
            }
        },
    )
}

/** What is chosen in one row of the log. */
internal fun CycleLog.words(field: String): List<String> = when (field) {
    "flow" -> listOfNotNull(flow)
    "symptoms" -> symptoms
    "feelings" -> feelings
    "discharge" -> listOfNotNull(discharge)
    "sex" -> sex
    "ovulation" -> listOfNotNull(ovulation)
    "pregnancy" -> listOfNotNull(pregnancy)
    "activity" -> activity
    else -> life
}

internal fun CycleLog.with(field: String, words: List<String>): CycleLog = when (field) {
    "flow" -> copy(flow = words.firstOrNull())
    "symptoms" -> copy(symptoms = words)
    "feelings" -> copy(feelings = words)
    "discharge" -> copy(discharge = words.firstOrNull())
    "sex" -> copy(sex = words)
    "ovulation" -> copy(ovulation = words.firstOrNull())
    "pregnancy" -> copy(pregnancy = words.firstOrNull())
    "activity" -> copy(activity = words)
    else -> copy(life = words)
}
