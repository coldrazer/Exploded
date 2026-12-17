package com.lennie.exploded.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.ToggleButton
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material

/** Reading-text scale from Settings (add-on 20). Applies to titles, body, captions and answers. */
val LocalTextScale = compositionLocalOf { 1f }

@Composable
private fun scaled(style: TextStyle): TextStyle {
    val k = LocalTextScale.current
    if (k == 1f) return style
    return style.copy(
        fontSize = if (style.fontSize.isSpecified) style.fontSize * k else style.fontSize,
        lineHeight = if (style.lineHeight.isSpecified) style.lineHeight * k else style.lineHeight,
    )
}

/** Regular glass with the 32dp radius used for every attachment panel content root. */
fun Modifier.panel(width: Dp): Modifier = this
    .width(width)
    .clip(RoundedCornerShape(Radius.panel))
    .background(Paper)
    .padding(Space.lg)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = scaled(TextStyle(fontSize = 29.sp, lineHeight = 36.sp)),
        color = Ink,
    )
}

@Composable
fun Body(text: String, modifier: Modifier = Modifier, secondary: Boolean = false, maxLines: Int = Int.MAX_VALUE) {
    Text(
        text = text,
        modifier = modifier,
        style = scaled(TextStyle(fontSize = 24.sp, lineHeight = 31.sp)),
        color = if (secondary) Muted else Ink,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun Caption(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = scaled(PicoTheme.typography.labelLarge),
        color = PicoTheme.colorScheme.labelSecondary,
    )
}

/** Inline status banner: an error, a paused service, offline. One optional action. */
@Composable
fun Banner(
    message: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.row))
            .background(PicoTheme.colorScheme.fillTertiary)
            .padding(Space.md),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Text(
            text = message,
            style = scaled(TextStyle(fontSize = 24.sp, lineHeight = 31.sp)),
            color = if (isError) PicoTheme.colorScheme.error else PicoTheme.colorScheme.labelPrimary,
        )
        if (action != null) {
            Button(onClick = onAction, size = ButtonDefaults.Small) { Text(action) }
        }
    }
}

/** Placeholder row matching the height of a populated Library row. */
@Composable
fun SkeletonRow() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(Sizes.skeletonRow)
            .clip(RoundedCornerShape(Radius.row))
            .background(PicoTheme.colorScheme.fillTertiary),
    )
}

@Composable
fun LabeledRow(label: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Body(label)
        trailing()
    }
}

/** A small on/off button for view options; the checked state is announced by the component. */
@Composable
fun Toggle(label: String, checked: Boolean, enabled: Boolean = true, onToggle: () -> Unit) {
    ToggleButton(checked = checked, onCheckedChange = { onToggle() }, size = ButtonDefaults.Small, enabled = enabled) {
        Text(label)
    }
}

/** A floating part label (add-on 12). Kept short so 16 of them read at a glance. */
@Composable
fun LabelTag(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(Radius.row))
            .backgroundMaterial(enable = true, style = Material.Regular)
            .padding(horizontal = Space.md, vertical = Space.xs),
    ) {
        Text(
            text = text,
            style = scaled(PicoTheme.typography.labelLarge),
            color = PicoTheme.colorScheme.labelPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
