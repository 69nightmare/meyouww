package com.meyouww.core.designsystem.component

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.luminance
import com.meyouww.core.designsystem.theme.LightSkyScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meyouww.core.designsystem.crayon.crayonSurface
import com.meyouww.core.designsystem.theme.LocalCrayonGrain
import com.meyouww.core.designsystem.theme.LocalReducedMotion
import com.meyouww.core.designsystem.theme.MeyouwwTheme

/**
 * Primary: berry, the one main action on a screen. Secondary: a soft pastel (strawberry
 * unless a fill is given) for friendly second choices. Quiet: white with an outline, for
 * "not now". Danger: a pale red with a red outline, for things that delete or remove.
 */
enum class ButtonKind { Primary, Secondary, Quiet, Danger }

/**
 * The pastel button: a fat pill that presses down into its own deeper-coloured shadow,
 * with a confirm haptic. At least 54 dp tall; labels wrap to two lines and shrink a little
 * rather than cut off. Reduced motion turns the press off.
 */
@Composable
fun CrayonButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Primary,
    enabled: Boolean = true,
    loading: Boolean = false,
    loadingDescription: String? = null,
    icon: ImageVector? = null,
    fill: Color? = null,
) {
    val crayon = MeyouwwTheme.crayon
    if (crayon.living) {
        // Living Sky: exactly the boards' button (.b3): 54 dp on a 6 dp base, 24 dp in, Fredoka 17,
        // the 6 dp under it kept free for the base; quiet and danger without an outline.
        val pastel = fill?.let { skyToneOf(it) }?.let { tone ->
            when (tone) {
                SkyTone.Pink, SkyTone.Peach -> SkyButtonTone.Pink
                SkyTone.Butter -> SkyButtonTone.Butter
                SkyTone.Mint -> SkyButtonTone.Mint
                SkyTone.Blue -> SkyButtonTone.Blue
                SkyTone.Lilac -> SkyButtonTone.Lilac
            }
        }
        SkyButton(
            text = text,
            onClick = onClick,
            modifier = modifier,
            tone = when (kind) {
                ButtonKind.Primary -> SkyButtonTone.Accent
                ButtonKind.Secondary -> pastel ?: SkyButtonTone.Pink
                ButtonKind.Quiet -> pastel ?: SkyButtonTone.Quiet
                ButtonKind.Danger -> SkyButtonTone.Danger
            },
            icon = icon,
            enabled = enabled,
            loading = loading,
            loadingDescription = loadingDescription,
        )
        return
    }
    val labelStyle = MaterialTheme.typography.labelLarge
    // Convert each line before multiplying: Android's accessibility font scaling
    // is nonlinear, so converting twice the sp value underestimates two lines.
    val buttonHeight = maxOf(BUTTON_HEIGHT, with(LocalDensity.current) { labelStyle.lineHeight.toDp() * 2f } + 12.dp)
    val background: Color
    val content: Color
    val press: Color?
    val ring: Color?
    val classic = crayon.classic
    when (kind) {
        ButtonKind.Primary -> {
            background = crayon.red
            content = crayon.onRed
            press = crayon.berryDeep
            ring = null
        }
        ButtonKind.Secondary -> {
            background = fill ?: if (classic) crayon.yellow else crayon.bubblegum
            content = crayon.onFill
            press = crayon.pressShadowFor(background)
            ring = null
        }
        ButtonKind.Quiet -> {
            background = fill ?: if (classic) Color.White else crayon.card
            content = MaterialTheme.colorScheme.onSurface
            press = null
            ring = crayon.edge
        }
        ButtonKind.Danger -> {
            background = if (classic) Color.White else crayon.errorFill
            content = crayon.onError
            press = null
            ring = crayon.onError
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reducedMotion = LocalReducedMotion.current
    val living = crayon.living
    // Pressing pushes the pill into its shadow: 4 dp of shadow becomes 1 (Living Sky: it squashes into its edge).
    val push by animateDpAsState(
        targetValue = if (pressed && !reducedMotion && (press != null || classic || living)) (if (living) 5.dp else 3.dp) else 0.dp,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 1200f),
        label = "press",
    )
    val haptics = LocalHapticFeedback.current
    val active = enabled && !loading
    val seed = remember(text) { text.hashCode() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            // Consistent height with room for readable two-line labels on narrow phones.
            .heightIn(min = buttonHeight)
            .defaultMinSize(minWidth = 96.dp)
            .graphicsLayer {
                if (classic) translationX = push.toPx()
                translationY = push.toPx()
                if (living) {
                    val squash = push / 5.dp
                    scaleX = 1f + 0.03f * squash
                    scaleY = 1f - 0.05f * squash
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                alpha = if (enabled) 1f else if (classic) 0.55f else 0.5f
            }
            .then(
                if (classic) {
                    // The crayon look: an ink outline and a hard comic shadow it presses into.
                    Modifier.crayonSurface(
                        fill = background,
                        outline = crayon.outline,
                        seed = seed,
                        cornerRadius = 18.dp,
                        strokeWidth = 2.5.dp,
                        wobble = 0.8.dp,
                        shadow = crayon.hardShadow,
                        shadowOffsetX = 4.dp - push,
                        shadowOffsetY = 4.dp - push,
                        grain = LocalCrayonGrain.current,
                        grainAlpha = 0.14f,
                    )
                } else if (living) {
                    // A face on a deeper base, with a soft shadow that falls with the sun.
                    Modifier.skySurface(
                        fill = background,
                        edge = if (kind == ButtonKind.Danger) crayon.onError.copy(alpha = 0.45f) else press ?: crayon.hardShadow,
                        shadow = crayon.shadow,
                        sunX = crayon.sunX,
                        cornerRadius = PILL,
                        depth = 6.dp - push,
                        lift = 12.dp,
                        blur = 18.dp,
                        outline = ring ?: Color.Transparent,
                        strokeWidth = if (ring != null) 1.5.dp else 0.dp,
                    )
                } else {
                    Modifier.crayonSurface(
                        fill = background,
                        outline = ring ?: Color.Transparent,
                        seed = seed,
                        cornerRadius = PILL,
                        strokeWidth = if (ring != null) 2.dp else 0.dp,
                        shadow = press,
                        shadowOffsetX = 0.dp,
                        shadowOffsetY = 4.dp - push,
                    )
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = active,
                role = Role.Button,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onClick()
            }
            .semantics { if (loading && loadingDescription != null) stateDescription = loadingDescription }
            .padding(horizontal = 20.dp, vertical = 6.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(color = content, strokeWidth = 3.dp, modifier = Modifier.size(22.dp))
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
                BasicText(
                    text = text,
                    style = labelStyle.copy(color = content, textAlign = TextAlign.Center),
                    maxLines = 2,
                    autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = labelStyle.fontSize, stepSize = 0.5.sp),
                )
            }
        }
    }
}

/** The one button height used everywhere, so rows of buttons line up. */
val BUTTON_HEIGHT = 54.dp

/** Large enough to make any rounded shape a pill or a circle. */
internal val PILL = 999.dp

/**
 * How high a card floats in the Living Sky look: new and waiting things float highest, finished
 * things rest flat. The other looks draw every level the same.
 */
enum class CardLevel { Raised, Normal, Flat }

/**
 * A white sticker card with a soft lift (or a pastel card when [fill] is given). Tappable
 * when [onClick] is set; it shrinks a touch while pressed. [level]: see [CardLevel].
 */
@Composable
fun CrayonCard(
    modifier: Modifier = Modifier,
    fill: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = if (fill == MaterialTheme.colorScheme.surface) MaterialTheme.colorScheme.onSurface else MeyouwwTheme.crayon.onFill,
    seed: Int = 0,
    cornerRadius: Dp = 24.dp,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    level: CardLevel = CardLevel.Normal,
    content: @Composable ColumnScope.() -> Unit,
) {
    val crayon = MeyouwwTheme.crayon
    if (crayon.living && LocalFlatCards.current) {
        val tinted = fill != MaterialTheme.colorScheme.surface
        Column(
            modifier
                .fillMaxWidth()
                .then(if (tinted) Modifier.background(fill, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 12.dp) else Modifier),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CompositionLocalProvider(LocalFlatCards provides false, LocalContentColor provides contentColor) { content() }
        }
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reducedMotion = LocalReducedMotion.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 0.985f else 1f,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.8f, stiffness = 700f),
        label = "paper-card-press",
    )
    val clickModifier = if (onClick != null) {
        Modifier.clickable(interactionSource = interaction, indication = LocalIndication.current, onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    // Living Sky after dark: a light pastel card keeps daytime colours inside, so soft text, links
    // and quiet buttons on it stay readable.
    val lightInside = crayon.living && crayon.isDark && fill.luminance() > 0.5f
    val raise = if (crayon.living && level == CardLevel.Raised) 3.dp else 0.dp
    // In its season; a card inside another stays clean.
    val snow = if (LocalOnCard.current) Modifier else Modifier.snowLedge(cornerRadius + 4.dp)
    val card: @Composable () -> Unit = {
        Column(
            modifier = modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationY = -raise.toPx()
                }
                .then(snow)
                .then(
                    if (crayon.living) {
                        // A puffy card: lit from above, a soft belly, an edge underneath and a shadow that follows the sun.
                        Modifier.skySurface(
                            fill = fill,
                            edge = crayon.pressShadowFor(fill),
                            shadow = if (level == CardLevel.Flat) Color.Transparent else crayon.shadow,
                            sunX = crayon.sunX,
                            cornerRadius = cornerRadius + 4.dp,
                            depth = when (level) {
                                CardLevel.Raised -> 5.dp
                                CardLevel.Normal -> 3.dp
                                CardLevel.Flat -> 2.dp
                            },
                            lift = if (level == CardLevel.Raised) 24.dp else 16.dp,
                            blur = if (level == CardLevel.Raised) 34.dp else 26.dp,
                        )
                    } else {
                        Modifier.crayonSurface(
                            fill = fill,
                            outline = crayon.outline,
                            seed = seed,
                            cornerRadius = cornerRadius,
                            strokeWidth = if (crayon.classic) 2.dp else 1.dp,
                            wobble = if (crayon.classic) 0.8.dp else 0.dp,
                            shadow = crayon.shadow,
                            shadowOffsetX = if (crayon.classic) 3.dp else 0.dp,
                            shadowOffsetY = 4.dp,
                            grain = LocalCrayonGrain.current,
                        )
                    },
                )
                .then(clickModifier)
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
    CompositionLocalProvider(LocalContentColor provides contentColor, LocalOnCard provides true) {
        if (lightInside) LightSkyScope(card) else if (crayon.living) OnCardScheme(card) else card()
    }
}

/**
 * A rounded chip for statuses, quick actions and choices. With a [fill] it is a pastel
 * pill; without one it is white with an outline. Pass [selected] for a choice: the chosen
 * chip turns cocoa and gains a tick, so it reads without colour.
 */
@Composable
fun CrayonChip(
    text: String,
    modifier: Modifier = Modifier,
    fill: Color? = MeyouwwTheme.crayon.yellow,
    onClick: (() -> Unit)? = null,
    selected: Boolean? = null,
    leading: (@Composable RowScope.() -> Unit)? = null,
) {
    val crayon = MeyouwwTheme.crayon
    if (crayon.living && leading == null) {
        SkyChip(text = text, modifier = modifier, onClick = onClick, selected = selected, tone = fill?.let { skyToneOf(it) })
        return
    }
    val seed = remember(text) { text.hashCode() xor 0x5f3759df }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reducedMotion = LocalReducedMotion.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 0.96f else 1f,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.8f, stiffness = 800f),
        label = "crayon-chip-press",
    )
    val chosen = selected == true
    val background = when {
        chosen -> MaterialTheme.colorScheme.onBackground
        fill != null -> fill
        else -> crayon.card
    }
    val ink = when {
        chosen -> MaterialTheme.colorScheme.background
        fill != null -> crayon.onFill
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(
                if (crayon.classic) {
                    Modifier.crayonSurface(
                        fill = background,
                        outline = crayon.outline,
                        seed = seed,
                        cornerRadius = 16.dp,
                        strokeWidth = 2.dp,
                        wobble = 0.8.dp,
                        shadow = crayon.hardShadow,
                        shadowOffsetX = 2.dp,
                        shadowOffsetY = 2.dp,
                    )
                } else if (crayon.living) {
                    Modifier.skySurface(
                        fill = background,
                        edge = if (chosen) Color.Black.copy(alpha = 0.35f) else crayon.pressShadowFor(background),
                        shadow = Color.Transparent,
                        sunX = 0f,
                        cornerRadius = PILL,
                        depth = 3.dp,
                        outline = if (fill == null && !chosen) crayon.edge else Color.Transparent,
                        strokeWidth = if (fill == null && !chosen) 1.5.dp else 0.dp,
                    )
                } else {
                    Modifier.crayonSurface(
                        fill = background,
                        outline = if (fill == null && !chosen) crayon.edge else Color.Transparent,
                        seed = seed,
                        cornerRadius = PILL,
                        strokeWidth = if (fill == null && !chosen) 1.5.dp else 0.dp,
                    )
                },
            )
            .then(if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick) else Modifier)
            .then(if (selected != null) Modifier.semantics { this.selected = chosen } else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides ink) {
            if (chosen) Icon(PastelIcons.Check, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
            leading?.invoke(this)
            Text(text, style = MaterialTheme.typography.titleSmall, color = ink)
        }
    }
}

/**
 * Text field with a visible label above it and an error (or success) message below it.
 * The outline turns berry with a soft pink halo on focus, and red on an error.
 */
@Composable
fun CrayonTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    supportingText: String? = null,
    errorText: String? = null,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    successText: String? = null,
) {
    val crayon = MeyouwwTheme.crayon
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val outline = when {
        errorText != null -> crayon.onError
        focused -> crayon.focus
        else -> crayon.edge
    }
    val halo = if (focused && errorText == null && !crayon.classic) crayon.bubblegum else Color.Transparent
    val seed = remember(label) { label.hashCode() }
    if (crayon.living) {
        // Living Sky: the board's label (.lb), field (.f3) and helper line (.hp).
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, style = SkyType.lb.copy(shadow = skyHalo()), color = SkyInk.onSky)
            SkyField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.semantics { if (errorText != null) error(errorText) },
                placeholder = placeholder,
                singleLine = singleLine,
                enabled = enabled,
                isError = errorText != null,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                visualTransformation = visualTransformation,
            )
            when {
                errorText != null -> FieldNote(errorText, PastelIcons.Alert, crayon.onError)
                successText != null -> FieldNote(successText, PastelIcons.Check, crayon.success)
                supportingText != null -> Text(supportingText, style = SkyType.hp.copy(shadow = skyHalo()), color = SkyInk.onSkySoft)
            }
        }
        return
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall.copy(shadow = skyHalo()), color = scheme.onBackground)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            textStyle = textStyle.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(crayon.focus),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            interactionSource = interaction,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { if (errorText != null) error(errorText) },
            decorationBox = { inner ->
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .drawBehind {
                            if (halo.alpha > 0f) {
                                val grow = 3.dp.toPx()
                                drawRoundRect(
                                    color = halo,
                                    topLeft = Offset(-grow, -grow),
                                    size = Size(size.width + grow * 2, size.height + grow * 2),
                                    cornerRadius = CornerRadius(21.dp.toPx()),
                                    style = Stroke(width = 4.dp.toPx()),
                                )
                            }
                        }
                        .crayonSurface(
                            fill = scheme.surface,
                            outline = outline,
                            seed = seed,
                            cornerRadius = if (crayon.classic) 16.dp else 18.dp,
                            strokeWidth = if (focused || errorText != null) (if (crayon.classic) 3.dp else 2.5.dp) else 2.dp,
                            wobble = if (crayon.classic) 0.8.dp else 0.dp,
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    if (value.isEmpty() && placeholder != null) {
                        Text(placeholder, style = textStyle, color = crayon.textSoft)
                    }
                    inner()
                }
            },
        )
        when {
            errorText != null -> FieldNote(errorText, PastelIcons.Alert, crayon.onError)
            successText != null -> FieldNote(successText, PastelIcons.Check, crayon.success)
            supportingText != null -> Text(supportingText, style = MaterialTheme.typography.bodyMedium, color = crayon.textSoft)
        }
    }
}

@Composable
private fun FieldNote(text: String, icon: ImageVector, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(top = 1.dp).size(18.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = color)
    }
}

/** Overall state of a checklist row. Never shown by colour alone: each has its own symbol and words. */
enum class CheckState { Ok, NeedsFix, Unknown }

/** One row of a setup checklist: symbol, title, detail and an optional fix button. */
@Composable
fun ChecklistRow(
    state: CheckState,
    title: String,
    detail: String,
    stateLabel: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val crayon = MeyouwwTheme.crayon
    val (symbol, fill) = when (state) {
        CheckState.Ok -> "✓" to crayon.green
        CheckState.NeedsFix -> "✗" to crayon.bubblegum
        CheckState.Unknown -> "?" to crayon.yellow
    }
    CrayonCard(
        modifier = modifier.fillMaxWidth(),
        seed = title.hashCode(),
        contentPadding = PaddingValues(16.dp),
        // Living Sky: what needs fixing floats up; what's done rests flat.
        level = when (state) {
            CheckState.NeedsFix -> CardLevel.Raised
            CheckState.Ok -> CardLevel.Flat
            CheckState.Unknown -> CardLevel.Normal
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .background(fill, CircleShape)
                    .semantics { stateDescription = stateLabel },
            ) {
                Text(symbol, style = MaterialTheme.typography.titleLarge, color = crayon.onFill)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text("$stateLabel · $detail", style = MaterialTheme.typography.bodyMedium, color = crayon.textSoft)
            }
        }
        if (actionLabel != null && onAction != null) {
            CrayonButton(
                text = actionLabel,
                onClick = onAction,
                kind = ButtonKind.Secondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * A full-width message with a Whity sticker on a pastel circle, for empty, error and
 * offline states. Whity's pose says which: waiting (empty), oops (error) and so on.
 */
@Composable
fun StickerMessage(
    sticker: WhitySticker,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    blob: Color = MeyouwwTheme.crayon.bubblegum,
) {
    CrayonCard(modifier = modifier.fillMaxWidth(), seed = title.hashCode()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(150.dp).background(blob, CircleShape)) {
                Sticker(sticker, decorative = true, size = 128.dp)
            }
            Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MeyouwwTheme.crayon.textSoft)
            if (actionLabel != null && onAction != null) {
                CrayonButton(text = actionLabel, onClick = onAction)
            }
        }
    }
}

/** Living Sky: on a card, text "on the background" takes the card's ink (at dusk the sky's text is white). */
@Composable
internal fun OnCardScheme(content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    if (scheme.onBackground == scheme.onSurface) {
        content()
        return
    }
    MaterialTheme(colorScheme = scheme.copy(onBackground = scheme.onSurface), typography = MaterialTheme.typography, shapes = MaterialTheme.shapes, content = content)
}
