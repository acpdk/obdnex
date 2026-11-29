package com.acpdk.obdnex.ui.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.acpdk.obdnex.R
import kotlin.math.roundToInt

private val Control = RoundedCornerShape(DkRadius.control)
private val Inner = RoundedCornerShape(DkRadius.inner)
private val PanelShape = RoundedCornerShape(DkRadius.panel)
private const val DISABLED = 0.45f

fun Modifier.dim(enabled: Boolean) = graphicsLayer { alpha = if (enabled) 1f else DISABLED }

@Composable
fun Modifier.press(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) DkMotion.PRESS else 1f, tween(DkMotion.FAST, easing = DkMotion.ease))
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

fun Modifier.edge(color: Color, radius: Dp) = drawWithContent {
    drawContent()
    val r = radius.toPx()
    drawLine(color, Offset(r, 0.5f), Offset(size.width - r, 0.5f), strokeWidth = 1f)
}

fun Modifier.focusRing(visible: Boolean, color: Color, radius: Dp) = drawBehind {
    if (!visible) return@drawBehind
    val gap = 3.dp.toPx()
    drawRoundRect(
        color,
        topLeft = Offset(-gap, -gap),
        size = Size(size.width + 2 * gap, size.height + 2 * gap),
        cornerRadius = CornerRadius(radius.toPx() + gap),
        style = Stroke(2.dp.toPx()),
    )
}

private val SealPath by lazy {
    PathParser().parsePathString("M13.5 0H35l13 13v21.5A13.5 13.5 0 0 1 34.5 48h-21A13.5 13.5 0 0 1 0 34.5v-21A13.5 13.5 0 0 1 13.5 0Z").toPath()
}

object SealShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path().apply { addPath(SealPath) }
        path.transform(Matrix().apply { scale(size.width / 48f, size.height / 48f) })
        return Outline.Generic(path)
    }
}

@Composable
fun Seal(letters: String, modifier: Modifier = Modifier, color: Color = DkTheme.colors.accent, size: Dp = 26.dp) {
    val fontSize = with(LocalDensity.current) { (size * 0.36f).toSp() }
    Box(modifier.size(size).clip(SealShape).background(color).clearAndSetSemantics {}, Alignment.Center) {
        Text(letters, fontSize = fontSize, fontWeight = Strong, letterSpacing = (-0.01).em, lineHeight = fontSize, color = DkTheme.colors.onSeal)
    }
}

@Composable
fun SealIcon(icon: ImageVector, modifier: Modifier = Modifier, color: Color = DkTheme.colors.accent, size: Dp = 32.dp) {
    Box(modifier.size(size).clip(SealShape).background(color).clearAndSetSemantics {}, Alignment.Center) {
        Icon(icon, null, Modifier.size(size * 0.55f), tint = DkTheme.colors.onSeal)
    }
}

enum class BtnKind { Primary, Secondary, Ghost, Danger, DangerFill }

enum class BtnSize { Sm, Md, Lg }

@Composable
fun DkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: BtnKind = BtnKind.Primary,
    size: BtnSize = BtnSize.Lg,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    block: Boolean = false,
) {
    val c = DkTheme.colors
    val (background, content, border) = when (kind) {
        BtnKind.Primary -> Triple(c.accent, c.onAccent, Color.Transparent)
        BtnKind.Secondary -> Triple(c.surface, c.text, c.line)
        BtnKind.Ghost -> Triple(Color.Transparent, c.accent, Color.Transparent)
        BtnKind.Danger -> Triple(Color.Transparent, c.danger, Color.Transparent)
        BtnKind.DangerFill -> Triple(c.danger, c.onSeal, Color.Transparent)
    }
    val height = when (size) {
        BtnSize.Sm -> DkControl.sm
        BtnSize.Md -> DkControl.md
        BtnSize.Lg -> DkControl.lg
    }
    val style = when (size) {
        BtnSize.Sm -> MaterialTheme.typography.labelMedium
        BtnSize.Md -> MaterialTheme.typography.labelLarge
        BtnSize.Lg -> MaterialTheme.typography.titleMedium
    }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val padding = if (kind == BtnKind.Ghost || kind == BtnKind.Danger) height * 0.25f else height * 0.4f
    Box(
        modifier
            .then(if (block) Modifier.fillMaxWidth() else Modifier)
            .press(interaction)
            .focusRing(focused, c.accent, DkRadius.control)
            .height(height)
            .clip(Control)
            .background(background)
            .border(1.dp, border, Control)
            .then(if (kind == BtnKind.Primary || kind == BtnKind.Secondary) Modifier.edge(c.edge, DkRadius.control) else Modifier)
            .clickable(interaction, null, enabled && !loading, role = Role.Button, onClick = onClick)
            .dim(enabled)
            .padding(horizontal = padding),
        Alignment.Center,
    ) {
        Row(Modifier.graphicsLayer { alpha = if (loading) 0f else 1f }, Arrangement.spacedBy(DkSpace.s2), Alignment.CenterVertically) {
            if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = content)
            Text(text, style = style, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (loading) {
            CircularProgressIndicator(
                Modifier.size(14.dp),
                color = if (kind == BtnKind.Primary || kind == BtnKind.DangerFill) content else c.accent,
                strokeWidth = 2.dp,
            )
        }
    }
}

@Composable
fun IconBtn(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dot: Color? = null,
    small: Boolean = false,
    enabled: Boolean = true,
) {
    val c = DkTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .minimumInteractiveComponentSize()
            .press(interaction)
            .size(if (small) 40.dp else 44.dp)
            .clip(Control)
            .clickable(interaction, null, enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .dim(enabled),
        Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(if (small) 16.dp else 18.dp), tint = c.textMuted)
        if (dot != null) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(9.dp).size(7.dp)
                    .border(2.dp, c.bg, CircleShape).clip(CircleShape).background(dot),
            )
        }
    }
}

@Composable
fun Fab(text: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = DkTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .press(interaction)
            .heightIn(min = 56.dp)
            .shadow(8.dp, PanelShape)
            .clip(PanelShape)
            .background(c.accent)
            .edge(c.edge, DkRadius.panel)
            .clickable(interaction, null, role = Role.Button, onClick = onClick)
            .padding(horizontal = DkSpace.s5),
        Arrangement.spacedBy(DkSpace.s2),
        Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = c.onAccent)
        Text(text, style = MaterialTheme.typography.titleMedium, color = c.onAccent)
    }
}

@Composable
fun Field(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    placeholder: String? = null,
    mono: Boolean = false,
    leading: ImageVector? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val c = DkTheme.colors
    val typography = MaterialTheme.typography
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val style = (if (mono) DkTheme.type.mono.copy(fontSize = typography.bodyLarge.fontSize, letterSpacing = 0.06.em) else typography.bodyLarge).copy(color = c.text)
    Column(modifier, Arrangement.spacedBy(6.dp)) {
        Text(label, style = typography.titleSmall, color = c.text)
        BasicTextField(
            value,
            onValueChange,
            Modifier.fillMaxWidth(),
            textStyle = style,
            cursorBrush = SolidColor(c.accent),
            singleLine = true,
            interactionSource = interaction,
            keyboardOptions = keyboardOptions,
            decorationBox = { inner ->
                Row(
                    Modifier.heightIn(min = DkControl.lg)
                        .focusRing(focused, c.accent, DkRadius.control)
                        .clip(Control)
                        .background(c.surfaceSunk)
                        .padding(horizontal = DkSpace.s3),
                    Arrangement.spacedBy(DkSpace.s2),
                    Alignment.CenterVertically,
                ) {
                    if (leading != null) Icon(leading, null, Modifier.size(18.dp), tint = c.textMuted)
                    Box(Modifier.weight(1f).padding(vertical = DkSpace.s2)) {
                        if (value.isEmpty() && placeholder != null) Text(placeholder, style = style, color = c.textFaint)
                        inner()
                    }
                }
            },
        )
        if (hint != null) Text(hint, style = typography.bodySmall, color = c.textMuted)
    }
}

@Composable
fun Select(label: String, value: String?, placeholder: String, onClick: () -> Unit, modifier: Modifier = Modifier, hint: String? = null) {
    val c = DkTheme.colors
    val typography = MaterialTheme.typography
    Column(modifier, Arrangement.spacedBy(6.dp)) {
        Text(label, style = typography.titleSmall, color = c.text)
        Row(
            Modifier.fillMaxWidth().heightIn(min = DkControl.lg).clip(Control).background(c.surfaceSunk)
                .clickable(role = Role.DropdownList, onClickLabel = label, onClick = onClick)
                .padding(horizontal = DkSpace.s3),
            Arrangement.spacedBy(DkSpace.s2),
            Alignment.CenterVertically,
        ) {
            Text(value ?: placeholder, Modifier.weight(1f), style = typography.bodyLarge, color = if (value == null) c.textFaint else c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(DkIcons.Down, null, Modifier.size(18.dp), tint = c.textMuted)
        }
        if (hint != null) Text(hint, style = typography.bodySmall, color = c.textMuted)
    }
}

@Composable
fun DkSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val c = DkTheme.colors
    val x by animateDpAsState(if (checked) 16.dp else 0.dp, tween(DkMotion.SLOW, easing = DkMotion.easeOut))
    val track by animateColorAsState(if (checked) c.accent else c.lineStrong, tween(DkMotion.BASE, easing = DkMotion.ease))
    Box(modifier.size(36.dp, 20.dp).clip(CircleShape).background(track).padding(2.dp)) {
        Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.size(16.dp).shadow(1.dp, CircleShape).clip(CircleShape).background(c.knob))
    }
}

fun RowsScope.switchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, small: String? = null) = row {
    SettingRow(label, Modifier.toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange), small) { DkSwitch(checked) }
}

@Composable
fun CheckRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = DkTheme.colors
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Checkbox, onValueChange = onCheckedChange),
        Arrangement.spacedBy(DkSpace.s2),
        Alignment.CenterVertically,
    ) {
        Checkbox(checked, null, colors = CheckboxDefaults.colors(checkedColor = c.accent, uncheckedColor = c.lineStrong, checkmarkColor = c.onAccent))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = c.text)
    }
}

@Composable
fun <T> Seg(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val c = DkTheme.colors
    val height = 34.dp
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    BoxWithConstraints(modifier.fillMaxWidth().clip(Control).background(c.surfaceSunk).padding(3.dp).selectableGroup()) {
        val gap = 2.dp
        val width = (maxWidth - gap * (options.size - 1)) / options.size
        val x by animateDpAsState((width + gap) * index, tween(DkMotion.BASE, easing = DkMotion.easeOut))
        Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.size(width, height).clip(Inner).background(c.surface).border(1.dp, c.line, Inner).edge(c.edge, DkRadius.inner))
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            options.forEachIndexed { n, (value, text) ->
                Box(Modifier.size(width, height).clip(Inner).selectable(n == index, role = Role.RadioButton) { onSelect(value) }, Alignment.Center) {
                    Text(text, style = MaterialTheme.typography.bodyMedium, color = if (n == index) c.text else c.textMuted, maxLines = 1)
                }
            }
        }
    }
}

enum class Tone { Ok, Warn, Danger, Plain }

@Composable
private fun Tone.colors(): Pair<Color, Color> = with(DkTheme.colors) {
    when (this@colors) {
        Tone.Ok -> accentSoft to accent
        Tone.Warn -> warnSoft to warn
        Tone.Danger -> dangerSoft to danger
        Tone.Plain -> surfaceSunk to textMuted
    }
}

@Composable
fun Badge(text: String, modifier: Modifier = Modifier, tone: Tone = Tone.Ok) {
    val (background, ink) = tone.colors()
    Row(
        modifier.clip(Inner).background(background).padding(horizontal = 8.dp, vertical = 2.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        if (tone != Tone.Plain) Box(Modifier.size(6.dp).clip(CircleShape).background(ink))
        Text(text, style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1)
    }
}

@Composable
fun Banner(text: String, modifier: Modifier = Modifier, tone: Tone = Tone.Plain, title: String? = null, action: String? = null, onAction: () -> Unit = {}) {
    val c = DkTheme.colors
    val background = if (tone == Tone.Plain) c.surfaceSunk else tone.colors().first
    val ink = if (tone == Tone.Plain) c.textMuted else tone.colors().second
    val (icon, name) = when (tone) {
        Tone.Ok -> DkIcons.Shield to R.string.tone_ok
        Tone.Warn -> DkIcons.Alert to R.string.tone_warning
        Tone.Danger -> DkIcons.Alert to R.string.tone_error
        Tone.Plain -> DkIcons.Info to R.string.tone_info
    }
    Row(
        modifier.fillMaxWidth().clip(Control).background(background)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = DkSpace.s4, vertical = DkSpace.s3),
        Arrangement.spacedBy(DkSpace.s3),
    ) {
        Icon(icon, stringResource(name), Modifier.padding(top = 2.dp).size(18.dp), tint = ink)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, color = if (tone == Tone.Plain) c.text else ink)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = c.text)
        }
        if (action != null) DkButton(action, onAction, Modifier.offset(y = (-6).dp), kind = BtnKind.Ghost, size = BtnSize.Sm)
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().clip(PanelShape).background(DkTheme.colors.surface).border(1.dp, DkTheme.colors.line, PanelShape),
    content = content,
)

class RowsScope internal constructor() {
    internal val rows = mutableListOf<@Composable () -> Unit>()

    fun row(content: @Composable () -> Unit) {
        rows += content
    }
}

@Composable
fun Group(title: String?, modifier: Modifier = Modifier, hint: String? = null, rows: RowsScope.() -> Unit) {
    val c = DkTheme.colors
    val built = RowsScope().apply(rows).rows
    Section(title, modifier, hint) {
        if (built.isNotEmpty()) {
            Panel {
                built.forEachIndexed { n, row ->
                    if (n > 0) HorizontalDivider(thickness = 1.dp, color = c.line)
                    row()
                }
            }
        }
    }
}

@Composable
private fun Section(title: String?, modifier: Modifier, hint: String?, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(DkSpace.s2)) {
        if (title != null) {
            Text(title, Modifier.padding(horizontal = DkSpace.s1).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = DkTheme.colors.textMuted)
        }
        content()
        if (hint != null) Text(hint, Modifier.padding(horizontal = DkSpace.s1), style = MaterialTheme.typography.bodySmall, color = DkTheme.colors.textMuted)
    }

@Composable
fun <T> GridGroup(
    title: String?,
    items: List<T>,
    modifier: Modifier = Modifier,
    hint: String? = null,
    columns: Int = 2,
    cell: @Composable (T, Modifier) -> Unit,
) = Section(title, modifier, hint) {
    items.chunked(columns).forEach { line ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(DkSpace.s2)) {
            line.forEach { cell(it, Modifier.weight(1f).fillMaxHeight()) }
            repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
fun Tile(title: String, icon: ImageVector, modifier: Modifier = Modifier, sub: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val c = DkTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier.press(interaction).clip(PanelShape).background(c.surface).border(1.dp, c.line, PanelShape)
            .clickable(interaction, LocalIndication.current, enabled, role = Role.Button, onClick = onClick)
            .dim(enabled)
            .padding(DkSpace.s4),
        Arrangement.spacedBy(DkSpace.s1),
    ) {
        SealIcon(icon, Modifier.padding(bottom = DkSpace.s2), size = 28.dp)
        Text(title, style = MaterialTheme.typography.titleSmall, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = c.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Cell(label: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.clip(PanelShape).background(DkTheme.colors.surface).border(1.dp, DkTheme.colors.line, PanelShape)
        .semantics(mergeDescendants = true) {}
        .padding(horizontal = DkSpace.s3, vertical = DkSpace.s3),
    Arrangement.spacedBy(DkSpace.s2),
) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = DkTheme.colors.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
    content()
}

@Composable
fun SettingRow(
    label: String,
    modifier: Modifier = Modifier,
    small: String? = null,
    color: Color = DkTheme.colors.text,
    control: (@Composable RowScope.() -> Unit)? = null,
) = Row(
    modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = DkSpace.s4, vertical = DkSpace.s3),
    Arrangement.spacedBy(DkSpace.s4),
    Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = color)
        if (small != null) Text(small, style = MaterialTheme.typography.bodySmall, color = DkTheme.colors.textMuted)
    }
    control?.invoke(this)
}

fun RowsScope.valueRow(label: String, value: String, mono: Boolean = false) = row {
    SettingRow(label) {
        Text(value, style = if (mono) DkTheme.type.mono else MaterialTheme.typography.bodyMedium, color = DkTheme.colors.text, textAlign = TextAlign.End)
    }
}

fun RowsScope.badgeRow(label: String, badge: String, tone: Tone, small: String? = null) = row {
    SettingRow(label, small = small) { Badge(badge, tone = tone) }
}

fun RowsScope.linkRow(label: String, value: String? = null, small: String? = null, onClick: () -> Unit) = row {
    val c = DkTheme.colors
    SettingRow(label, Modifier.clickable(role = Role.Button, onClick = onClick), small) {
        if (value != null) Text(value, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
        Icon(DkIcons.Down, null, Modifier.size(16.dp).rotate(if (LocalLayoutDirection.current == LayoutDirection.Rtl) 90f else -90f), tint = c.textMuted)
    }
}

fun RowsScope.actionRow(label: String, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) = row {
    val c = DkTheme.colors
    Box(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .dim(enabled)
            .padding(horizontal = DkSpace.s4),
        Alignment.CenterStart,
    ) { Text(label, style = MaterialTheme.typography.titleSmall, color = if (danger) c.danger else c.accent) }
}

fun <T> RowsScope.segRow(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) = row {
    Column(Modifier.fillMaxWidth().padding(horizontal = DkSpace.s4, vertical = DkSpace.s3), Arrangement.spacedBy(DkSpace.s3)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = DkTheme.colors.text)
        Seg(options, selected, onSelect)
    }
}

@Composable
fun RowItem(
    title: String,
    modifier: Modifier = Modifier,
    sub: String? = null,
    meta: String? = null,
    mono: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val c = DkTheme.colors
    Row(
        modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(start = DkSpace.s4, end = if (trailing != null) DkSpace.s2 else DkSpace.s4, top = DkSpace.s3, bottom = DkSpace.s3),
        Arrangement.spacedBy(DkSpace.s3),
        Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
            Text(title, style = if (mono) DkTheme.type.mono else MaterialTheme.typography.titleSmall, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
        }
        if (meta != null) Text(meta, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = c.textMuted)
        trailing?.invoke(this)
    }
}

@Composable
fun Empty(title: String, text: String, modifier: Modifier = Modifier, icon: ImageVector = DkIcons.Gauge, action: String? = null, onAction: () -> Unit = {}) = Column(
    modifier.fillMaxWidth().padding(horizontal = DkSpace.s5, vertical = DkSpace.s8),
    Arrangement.spacedBy(DkSpace.s3),
    Alignment.CenterHorizontally,
) {
    SealIcon(icon, size = 40.dp)
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, color = DkTheme.colors.text, textAlign = TextAlign.Center)
    Text(text, Modifier.widthIn(max = 300.dp), style = MaterialTheme.typography.bodyMedium, color = DkTheme.colors.textMuted, textAlign = TextAlign.Center)
    if (action != null) DkButton(action, onAction, Modifier.padding(top = DkSpace.s2))
}

@Composable
fun Kpi(label: String, value: String, modifier: Modifier = Modifier, unit: String? = null, comparison: String? = null) {
    val c = DkTheme.colors
    Column(modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = c.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row {
            Text(value, Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"), color = c.text)
            if (!unit.isNullOrEmpty()) {
                Text(unit, Modifier.alignByBaseline().padding(start = DkSpace.s1), style = MaterialTheme.typography.bodyMedium, color = c.textMuted)
            }
        }
        if (comparison != null) Text(comparison, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = c.textMuted)
    }
}

@Composable
fun Bar(title: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    val c = DkTheme.colors
    Column(modifier.fillMaxWidth().background(c.bg).windowInsetsPadding(WindowInsets.statusBars)) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(start = DkSpace.s3, end = DkSpace.s3),
            Arrangement.spacedBy(DkSpace.s3),
            Alignment.CenterVertically,
        ) {
            SealIcon(DkIcons.Gauge, size = 26.dp)
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, color = c.text, maxLines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(DkSpace.s1), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
        HorizontalDivider(thickness = 1.dp, color = c.line)
    }
}

@Composable
fun PageScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    val c = DkTheme.colors
    Column(modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = DkSpace.s3), Arrangement.spacedBy(DkSpace.s2), Alignment.CenterVertically) {
                IconBtn(DkIcons.Back, stringResource(R.string.back), onBack)
                Text(
                    title,
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                    color = c.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                actions()
            }
            HorizontalDivider(thickness = 1.dp, color = c.line)
        }
        content()
    }
}

@Composable
fun Page(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) = PageScaffold(title, onBack, modifier, actions) { PageBody(content = content) }

@Composable
fun pagePadding(bottom: Dp = DkSpace.s8) = PaddingValues(
    start = DkSpace.s4,
    end = DkSpace.s4,
    top = DkSpace.s5,
    bottom = bottom + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
)

@Composable
fun PageBody(modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) {
    Box(modifier.fillMaxSize(), Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = MAX_WIDTH.dp).fillMaxWidth(),
            contentPadding = pagePadding(),
            verticalArrangement = Arrangement.spacedBy(DkSpace.s5),
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onDismiss: () -> Unit, scrolls: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val c = DkTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetMaxWidth = 440.dp,
        shape = RoundedCornerShape(topStart = DkRadius.panel, topEnd = DkRadius.panel),
        containerColor = c.surface,
        contentColor = c.text,
        scrimColor = c.scrim,
        tonalElevation = 0.dp,
        dragHandle = { BottomSheetDefaults.DragHandle(color = c.lineStrong) },
    ) { Column(Modifier.navigationBarsPadding().then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier), content = content) }
}

@Composable
fun SheetHead(title: String, body: String? = null) = Column(Modifier.padding(horizontal = DkSpace.s5), Arrangement.spacedBy(DkSpace.s2)) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, color = DkTheme.colors.text)
    if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = DkTheme.colors.textMuted)
}

@Composable
fun SheetFoot(content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().padding(start = DkSpace.s5, end = DkSpace.s5, top = DkSpace.s4, bottom = DkSpace.s5),
    Arrangement.spacedBy(DkSpace.s2, Alignment.End),
    content = content,
)

@Composable
fun ConfirmSheet(
    title: String,
    body: String,
    action: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false,
    acknowledge: String? = null,
) = Sheet(onDismiss) {
    var acknowledged by rememberSaveable { mutableStateOf(acknowledge == null) }
    SheetHead(title, body)
    if (acknowledge != null) CheckRow(acknowledge, acknowledged, { acknowledged = it }, Modifier.padding(horizontal = DkSpace.s4, vertical = DkSpace.s2))
    SheetFoot {
        DkButton(stringResource(R.string.cancel), onDismiss, kind = BtnKind.Secondary)
        DkButton(
            action,
            {
                onConfirm()
                onDismiss()
            },
            kind = if (danger) BtnKind.DangerFill else BtnKind.Primary,
            enabled = acknowledged,
        )
    }
}

@Composable
fun <T> ChooseSheet(
    title: String,
    options: List<Pair<T, String>>,
    selected: T?,
    onChoose: (T) -> Unit,
    onDismiss: () -> Unit,
    onCustom: ((String) -> Unit)? = null,
) = Sheet(onDismiss) {
    val c = DkTheme.colors
    var query by rememberSaveable { mutableStateOf("") }
    val typed = query.trim()
    val shown = if (typed.isEmpty()) options else options.filter { it.second.contains(typed, ignoreCase = true) }
    SheetHead(title)
    if (onCustom != null) {
        Field(stringResource(R.string.search), query, { query = it }, Modifier.padding(start = DkSpace.s5, end = DkSpace.s5, top = DkSpace.s3), leading = DkIcons.Search)
    }
    Column(Modifier.padding(DkSpace.s3).selectableGroup(), Arrangement.spacedBy(2.dp)) {
        val custom = typed.takeIf { onCustom != null && it.isNotEmpty() && options.none { o -> o.second.equals(it, ignoreCase = true) } }
        if (custom != null) {
            ChoiceRow(stringResource(R.string.use_custom, custom), false) {
                onCustom?.invoke(custom)
                onDismiss()
            }
        }
        shown.forEach { (value, text) ->
            ChoiceRow(text, value == selected) {
                onChoose(value)
                onDismiss()
            }
        }
    }
    SheetFoot { DkButton(stringResource(R.string.cancel), onDismiss, kind = BtnKind.Secondary) }
}

@Composable
private fun ChoiceRow(text: String, selected: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(Control)
        .selectable(selected, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = DkSpace.s3),
    Arrangement.spacedBy(DkSpace.s3),
    Alignment.CenterVertically,
) {
    Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = DkTheme.colors.text)
    if (selected) Icon(DkIcons.Check, null, Modifier.size(18.dp), tint = DkTheme.colors.accent)
}

data class MenuItem(val label: String, val icon: ImageVector? = null, val danger: Boolean = false, val separatorBefore: Boolean = false, val onClick: () -> Unit)

@Composable
fun MenuSheet(items: List<MenuItem>, onDismiss: () -> Unit) = Sheet(onDismiss) {
    val c = DkTheme.colors
    Column(Modifier.padding(DkSpace.s2)) {
        items.forEach { item ->
            if (item.separatorBefore) HorizontalDivider(Modifier.padding(vertical = DkSpace.s1), 1.dp, c.line)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(Control)
                    .clickable(role = Role.Button) {
                        item.onClick()
                        onDismiss()
                    }
                    .padding(horizontal = DkSpace.s3),
                Arrangement.spacedBy(DkSpace.s3),
                Alignment.CenterVertically,
            ) {
                if (item.icon != null) Icon(item.icon, null, Modifier.size(16.dp), tint = if (item.danger) c.danger else c.textMuted)
                Text(item.label, style = MaterialTheme.typography.bodyLarge, color = if (item.danger) c.danger else c.text)
            }
        }
    }
}

@Stable
class ToastState internal constructor() {
    internal var current by mutableStateOf<ToastData?>(null)
    private var count = 0

    fun show(message: String, error: Boolean = false, action: String? = null, onAction: () -> Unit = {}) {
        current = ToastData(++count, message, error, action, onAction)
    }
}

internal data class ToastData(val id: Int, val message: String, val error: Boolean, val action: String? = null, val onAction: () -> Unit = {})

@Composable
fun rememberToastState() = remember { ToastState() }

@Composable
fun ToastHost(state: ToastState, modifier: Modifier = Modifier) {
    val toast = state.current ?: return
    val c = DkTheme.colors
    val life = remember(toast.id) { Animatable(1f) }
    LaunchedEffect(toast.id) {
        life.animateTo(0f, tween(if (toast.error || toast.action != null) ERROR_TOAST else TOAST, easing = LinearEasing))
        if (state.current?.id == toast.id) state.current = null
    }
    Column(
        modifier.padding(DkSpace.s4).widthIn(max = 440.dp).shadow(12.dp, PanelShape).clip(PanelShape)
            .background(c.surface).border(1.dp, c.line, PanelShape).edge(c.edge, DkRadius.panel)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(Modifier.padding(horizontal = DkSpace.s4, vertical = DkSpace.s3), Arrangement.spacedBy(DkSpace.s3), Alignment.CenterVertically) {
            if (toast.error) Icon(DkIcons.Alert, stringResource(R.string.tone_error), Modifier.size(18.dp), tint = c.danger)
            Text(toast.message, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium, color = c.text)
            if (toast.action != null) {
                DkButton(
                    toast.action,
                    {
                        state.current = null
                        toast.onAction()
                    },
                    kind = BtnKind.Ghost,
                    size = BtnSize.Sm,
                )
            }
        }
        Box(Modifier.fillMaxWidth(life.value).height(2.dp).background(if (toast.error) c.danger else c.accent))
    }
}

@Composable
fun Loading(text: String, modifier: Modifier = Modifier, fraction: Float? = null) = Column(
    modifier.fillMaxWidth().padding(vertical = DkSpace.s8).semantics(mergeDescendants = true) {},
    Arrangement.spacedBy(DkSpace.s4),
    Alignment.CenterHorizontally,
) {
    val c = DkTheme.colors
    if (fraction == null) {
        CircularProgressIndicator(Modifier.size(28.dp), color = c.accent, strokeWidth = 2.5.dp)
    } else {
        val shown by animateFloatAsState(fraction, tween(DkMotion.FAST, easing = DkMotion.ease))
        Text(stringResource(R.string.percent, (shown * 100).roundToInt()), style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"), color = c.text)
        LinearProgressIndicator(
            { shown },
            Modifier.widthIn(max = 280.dp).fillMaxWidth().height(6.dp).clip(CircleShape),
            color = c.accent,
            trackColor = c.surfaceSunk,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
    }
    Text(text, style = MaterialTheme.typography.bodyMedium, color = c.textMuted)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.headlineLarge) =
    Text(text, modifier.semantics { heading() }, style = style, color = DkTheme.colors.text)

const val MAX_WIDTH = 720
private const val TOAST = 4000
private const val ERROR_TOAST = 6000
