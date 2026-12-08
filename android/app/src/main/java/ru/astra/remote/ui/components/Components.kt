package ru.astra.remote.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ru.astra.remote.ui.theme.Brand

/** "01 · Раздел" eyebrow like in the brandbook headers. */
@Composable
fun Eyebrow(number: String, text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(number, style = MaterialTheme.typography.titleMedium, color = Brand.Accent)
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = Brand.Grey)
    }
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = Brand.Grey) {
    Text(text, modifier = modifier, style = MaterialTheme.typography.labelMedium, color = color)
}

@Composable
fun BrandCard(
    modifier: Modifier = Modifier,
    color: Color = Brand.Dark,
    padding: PaddingValues = PaddingValues(20.dp),
    radius: Dp = 24.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val base = modifier.clip(RoundedCornerShape(radius)).background(color)
    Column(
        (if (onClick != null) base.clickable(onClick = onClick) else base).padding(padding),
        content = content,
    )
}

/**
 * Tactile key: scales down while pressed. [onPress]/[onRelease] give raw down/up (for mouse buttons),
 * [onClick] fires on release.
 */
@Composable
fun PadKey(
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    label: String? = null,
    accent: Boolean = false,
    active: Boolean = false,
    height: Dp = 56.dp,
    radius: Dp = 18.dp,
    color: Color = Brand.Dark,
    onPress: (() -> Unit)? = null,
    onRelease: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    var pressed by remember { mutableStateOf(false) }
    val press by rememberUpdatedState(onPress)
    val release by rememberUpdatedState(onRelease)
    val click by rememberUpdatedState(onClick)
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, spring(dampingRatio = 0.55f, stiffness = 900f), label = "s")
    val bg by animateColorAsState(
        when {
            accent || active -> if (pressed) Brand.AccentLight else Brand.Accent
            pressed -> Brand.Line
            else -> color
        }, label = "bg",
    )
    val fg = if (accent || active) Brand.Graphite else Brand.Bone
    Box(
        modifier
            .height(height)
            .scale(scale)
            .clip(RoundedCornerShape(radius))
            .background(bg)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    press?.invoke()
                    val up = waitForUpOrCancellation()
                    pressed = false
                    release?.invoke()
                    if (up != null) click?.invoke()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 3.dp)) {
            if (icon != null) Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(22.dp))
            if (icon != null && label != null) Spacer(Modifier.width(8.dp))
            if (label != null) Text(
                label, color = fg, style = MaterialTheme.typography.labelLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            )
        }
    }
}

/** Compact action row-tile: icon chip + caption side by side. */
@Composable
fun ActionTile(icon: ImageVector, label: String, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val clickState by rememberUpdatedState(onClick)
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(dampingRatio = 0.55f, stiffness = 900f), label = "s")
    Row(
        modifier
            .height(64.dp)
            .scale(scale)
            .clip(RoundedCornerShape(20.dp))
            .background(if (pressed) Brand.Surface else Brand.Dark)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    val up = waitForUpOrCancellation()
                    pressed = false
                    if (up != null) clickState()
                }
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(12.dp))
                .background(if (danger) Brand.Red.copy(alpha = 0.16f) else Brand.AccentDeep.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = if (danger) Brand.Red else Brand.AccentLight, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = Brand.Bone, maxLines = 2)
    }
}

/** Segmented control (brand style). */
@Composable
fun <T> Segmented(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.(T, Boolean) -> Unit,
) {
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).background(Brand.Dark).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { opt ->
            val sel = opt == selected
            val bg by animateColorAsState(if (sel) Brand.Accent else Color.Transparent, label = "seg")
            Row(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .clickable(remember { MutableInteractionSource() }, indication = null) { onSelect(opt) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) { content(opt, sel) }
        }
    }
}

@Composable
fun SettingSwitch(title: String, subtitle: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Brand.Bone)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Brand.Grey)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Brand.Graphite, checkedTrackColor = Brand.Accent,
                uncheckedThumbColor = Brand.Grey, uncheckedTrackColor = Brand.Surface,
                uncheckedBorderColor = Brand.Line,
            ),
        )
    }
}

@Composable
fun SettingSlider(title: String, value: Float, range: ClosedFloatingPointRange<Float>, display: String, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Brand.Bone, modifier = Modifier.weight(1f))
            Text(display, style = MaterialTheme.typography.titleMedium, color = Brand.AccentLight)
        }
        BrandSlider(value, range, onChange)
    }
}

@Composable
fun BrandSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onFinished: (() -> Unit)? = null,
    onAccent: Boolean = false,
) {
    Slider(
        value = value, onValueChange = onChange, valueRange = range, modifier = modifier,
        onValueChangeFinished = onFinished,
        colors = if (onAccent) SliderDefaults.colors(
            thumbColor = Brand.Graphite, activeTrackColor = Brand.Graphite,
            inactiveTrackColor = Brand.AccentInk.copy(alpha = 0.35f),
        ) else SliderDefaults.colors(
            thumbColor = Brand.Accent, activeTrackColor = Brand.Accent, inactiveTrackColor = Brand.Surface,
        ),
    )
}

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(8.dp).clip(CircleShape).background(color))
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier.padding(top = 4.dp, bottom = 10.dp),
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(600)), color = Brand.Bone)
}
