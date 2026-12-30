package com.noop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextRange
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

// Both separators occupy one character, preserving IME composition and selection offsets.
internal val strengthWeightDisplay = VisualTransformation { input ->
    TransformedText(AnnotatedString(input.text.replace(',', '.')), OffsetMapping.Identity)
}

@Composable
internal fun StrengthSetRow(
    number: Int?,
    load: String,
    unit: String,
    reps: String,
    completed: Boolean,
    onLoad: (String) -> Unit,
    onReps: (String) -> Unit,
    onToggle: () -> Unit,
    onOptions: () -> Unit,
    onFieldFocus: (Rect?) -> Unit,
) {
    val label = number?.let { "Set $it" } ?: "Warm-up"
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.sizeIn(minWidth = Metrics.minTouchTarget, minHeight = Metrics.minTouchTarget)
                .clickable(role = Role.Button, onClickLabel = "Set options", onClick = onOptions)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Text(number?.toString() ?: "W", color = Palette.textSecondary)
        }
        SetEntry(load, unit, "$label weight", KeyboardType.Decimal, onLoad, Modifier.weight(1f), TextAlign.End, onFieldFocus)
        Text("×", Modifier.padding(horizontal = Metrics.space8), color = Palette.textSecondary)
        SetEntry(reps, "reps", "$label reps", KeyboardType.Number, onReps, Modifier.weight(1f), TextAlign.Start, onFieldFocus)
        val interaction = remember { MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        val ink = if (completed) Palette.active.accent else Palette.textSecondary
        Box(
            Modifier.size(Metrics.minTouchTarget)
                .semantics {
                    contentDescription = label
                    stateDescription = if (completed) "Completed" else "Pending"
                }
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (completed) "Undo completion" else "Complete set",
                    interactionSource = interaction,
                    indication = null,
                    onClick = onToggle,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(Metrics.iconSmall + Metrics.space12)
                    .background(if (pressed) Palette.accentMuted else androidx.compose.ui.graphics.Color.Transparent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(18.dp)) {
                    val stroke = 1.5.dp.toPx()
                    if (completed) {
                        val joint = Offset(size.width * .38f, size.height * .76f)
                        drawLine(ink, Offset(0f, size.height * .48f), joint, stroke)
                        drawLine(ink, joint, Offset(size.width, size.height * .18f), stroke)
                    } else {
                        drawCircle(ink, radius = (size.width - stroke) / 2, style = Stroke(stroke))
                    }
                }
            }
        }
    }
}

@Composable
private fun SetEntry(
    value: String,
    unit: String,
    label: String,
    keyboard: KeyboardType,
    onChange: (String) -> Unit,
    modifier: Modifier,
    alignment: TextAlign,
    onFieldFocus: (Rect?) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    var entry by remember { mutableStateOf(TextFieldValue(value)) }
    val displayed = if (entry.text == value) entry else TextFieldValue(value, TextRange(value.length))
    var selectOnTap by remember { mutableStateOf(false) }
    BasicTextField(
        cursorBrush = SolidColor(Palette.textPrimary),
        visualTransformation = if (keyboard == KeyboardType.Decimal) strengthWeightDisplay else VisualTransformation.None,
        value = displayed,
        onValueChange = { next ->
            entry = if (selectOnTap && next.text == value && next.selection.collapsed) {
                next.copy(selection = TextRange(0, value.length))
            } else next
            selectOnTap = false
            if (next.text != value) onChange(next.text)
        },
        modifier = modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (focused) selectOnTap = false
                }
            }
            .onGloballyPositioned {
                bounds = it.boundsInRoot()
                if (focused) onFieldFocus(bounds)
            }
            .onFocusChanged {
                if (focused != it.isFocused) {
                    focused = it.isFocused
                    onFieldFocus(if (focused) bounds else null)
                    selectOnTap = focused && keyboard == KeyboardType.Decimal && value.isNotEmpty()
                    if (selectOnTap) entry = displayed.copy(selection = TextRange(0, value.length))
                }
            }
            .background(
                if (focused) Palette.accentMuted else androidx.compose.ui.graphics.Color.Transparent,
                RoundedCornerShape(Metrics.actionRadius),
            )
            .heightIn(min = Metrics.minTouchTarget)
            .semantics { contentDescription = label },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        textStyle = MaterialTheme.typography.titleMedium.copy(color = Palette.textPrimary, textAlign = alignment),
        decorationBox = { field ->
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = Metrics.minTouchTarget),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.weight(1f, fill = alignment == TextAlign.End),
                    contentAlignment = if (alignment == TextAlign.End) Alignment.CenterEnd else Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text("Add", color = Palette.textSecondary, textDecoration = TextDecoration.Underline)
                    }
                    field()
                }
                Text(" $unit", style = MaterialTheme.typography.labelSmall, color = Palette.textSecondary)
            }
        },
    )
}
