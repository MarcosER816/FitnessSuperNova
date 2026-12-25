package com.fitnesssupernova.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnesssupernova.ui.LocalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

// ---------------- haptics & motion ----------------

@Composable
fun rememberHaptic(): (Boolean) -> Unit {
    val h = LocalHapticFeedback.current
    return remember(h) { { strong: Boolean -> h.performHapticFeedback(if (strong) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove) } }
}

/** Clickable with a springy press-scale and a light haptic tick. */
fun Modifier.pressable(enabled: Boolean = true, haptic: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.95f else 1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), label = "press")
    val h = rememberHaptic()
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = null, enabled = enabled) {
            if (haptic) h(false)
            onClick()
        }
}

/** Fade + rise in when first shown; [index] staggers lists. */
fun Modifier.entrance(index: Int = 0): Modifier = composed {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay((index.coerceAtMost(12) * 35).toLong())
        a.animateTo(1f, tween(320))
    }
    this.graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * 24.dp.toPx()
    }
}

// ---------------- layout ----------------

@Composable
fun Screen(
    title: String,
    onBack: (() -> Unit)? = null,
    backLabel: String = "Back",
    scroll: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(p.background)) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)) {
            if (onBack != null) {
                Row(
                    Modifier.clip(RoundedCornerShape(10.dp)).pressable(onClick = onBack).padding(vertical = 6.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = p.accent2, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(backLabel, color = p.accent2, style = MaterialTheme.typography.labelLarge)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.headlineMedium, color = p.text, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                actions()
            }
        }
        val m = Modifier.fillMaxSize().imePadding()
        Column(
            if (scroll) m.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)
            else m.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
            if (scroll) Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun CardBox(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    border: Color? = null,
    padding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(18.dp)
    var m = modifier.clip(shape).background(p.surface)
    if (border != null) m = m.border(BorderStroke(1.dp, border), shape)
    else m = m.border(BorderStroke(1.dp, p.outline), shape)
    if (onClick != null) m = Modifier.pressable(onClick = onClick).then(m)
    Column(m.padding(padding), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier = modifier.padding(top = 6.dp), color = LocalPalette.current.textDim,
        style = MaterialTheme.typography.labelMedium, letterSpacing = 1.2.sp)
}

@Composable
fun Dim(text: String, modifier: Modifier = Modifier, color: Color? = null) =
    Text(text, modifier = modifier, color = color ?: LocalPalette.current.textDim, style = MaterialTheme.typography.bodySmall)

@Composable
fun Chip(text: String, selected: Boolean = false, color: Color? = null, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val p = LocalPalette.current
    val c = color ?: p.accent
    val bg = if (selected) c.copy(alpha = 0.28f) else p.surface
    val bd = if (selected) c else p.outline
    var m = modifier.clip(RoundedCornerShape(50)).background(bg).border(1.dp, bd, RoundedCornerShape(50))
    if (onClick != null) m = Modifier.pressable(onClick = onClick).then(m)
    Text(text, m.padding(horizontal = 12.dp, vertical = 7.dp), color = if (selected) p.text else p.textDim,
        style = MaterialTheme.typography.labelMedium, maxLines = 1)
}

/** a small link that opens or closes more detail ("Show 3 more", "Why"), with an arrow saying which way it goes */
@Composable
fun MoreLink(text: String, open: Boolean, modifier: Modifier = Modifier, color: Color? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(modifier.clip(RoundedCornerShape(8.dp)).pressable(haptic = false, onClick = onClick).heightIn(min = 36.dp).padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text, color = color ?: p.accent2, style = MaterialTheme.typography.labelLarge)
        Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = color ?: p.accent2, modifier = Modifier.size(18.dp))
    }
}

/** the first [shown] of [items] and a link for the rest, so a long list of notes does not fill the screen */
@Composable
fun <T> FoldList(items: List<T>, shown: Int = 2, color: Color? = null, row: @Composable (T) -> Unit) {
    var open by remember(items.size) { mutableStateOf(false) }
    (if (open || items.size <= shown + 1) items else items.take(shown)).forEach { row(it) }
    if (items.size > shown + 1) MoreLink(if (open) "Show less" else "Show ${items.size - shown} more", open, color = color) { open = !open }
}

/** a titled part that opens on tap: the title (and what it is set to, [value]) always shows, [content] only when open */
@Composable
fun Disclosure(title: String, value: String? = null, startOpen: Boolean = false, sub: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    var open by remember { mutableStateOf(startOpen) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).pressable(haptic = false) { open = !open }.heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = p.text, style = MaterialTheme.typography.titleSmall)
                if (sub != null) Text(sub, color = p.textDim, style = MaterialTheme.typography.bodySmall)
            }
            if (value != null) Text(value, color = p.accent2, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 4.dp))
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = if (open) "Close $title" else "Open $title", tint = p.textDim)
        }
        if (open) content()
    }
}

@Composable
fun Dot(color: Color, size: Dp = 10.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

@Composable
fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboard: KeyboardType = KeyboardType.Text,
) {
    val p = LocalPalette.current
    Column(modifier) {
        OutlinedTextField(
            value = value, onValueChange = onChange, label = { Text(label) },
            singleLine = singleLine, minLines = minLines, isError = error != null,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = p.accent, unfocusedBorderColor = p.outline,
                focusedContainerColor = p.surface, unfocusedContainerColor = p.surface,
            ),
        )
        if (error != null) Text(error, color = p.danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 6.dp, top = 2.dp))
    }
}

/** ▲▼ stepper showing a value with a label. */
@Composable
fun Stepper(label: String, value: String, onUp: () -> Unit, onDown: () -> Unit, modifier: Modifier = Modifier, big: Boolean = false) {
    val p = LocalPalette.current
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(p.surface).border(1.dp, p.outline, RoundedCornerShape(16.dp)).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = p.textDim, style = MaterialTheme.typography.labelMedium)
        StepButton(up = true, onUp)
        Text(value, color = p.text, fontWeight = FontWeight.Black, fontSize = if (big) 34.sp else 20.sp, textAlign = TextAlign.Center)
        StepButton(up = false, onDown)
    }
}

@Composable
private fun StepButton(up: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.size(width = 64.dp, height = 36.dp).clip(RoundedCornerShape(10.dp)).background(p.surfaceHigh).pressable(onClick = onClick),
        contentAlignment = Alignment.Center) {
        Icon(if (up) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, if (up) "Increase" else "Decrease", tint = p.text)
    }
}

/** Compact inline stepper: − value + */
@Composable
fun MiniStepper(value: String, onUp: () -> Unit, onDown: () -> Unit, modifier: Modifier = Modifier, suffix: String = "") {
    val p = LocalPalette.current
    Row(modifier.clip(RoundedCornerShape(12.dp)).background(p.surfaceHigh), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).pressable(onClick = onDown), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.KeyboardArrowDown, "Decrease", tint = p.text, modifier = Modifier.size(18.dp))
        }
        Text(value + suffix, color = p.text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(62.dp), textAlign = TextAlign.Center, maxLines = 1)
        Box(Modifier.size(34.dp).pressable(onClick = onUp), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.KeyboardArrowUp, "Increase", tint = p.text, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun StatBox(label: String, value: String, modifier: Modifier = Modifier, sub: String? = null, color: Color? = null) {
    val p = LocalPalette.current
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(p.surface).border(1.dp, p.outline, RoundedCornerShape(16.dp)).padding(12.dp)) {
        Text(label, color = p.textDim, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        Text(value, color = color ?: p.text, fontWeight = FontWeight.Black, fontSize = 22.sp, maxLines = 1)
        if (sub != null) Text(sub, color = p.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 2)
    }
}

// ---------------- buttons ----------------

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    val c = color ?: p.accent
    Box(
        modifier.clip(RoundedCornerShape(16.dp)).background(if (enabled) c else p.surfaceHigh)
            .pressable(enabled = enabled, onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (enabled) Color.White else p.textDim, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    val c = color ?: p.text
    Box(
        modifier.clip(RoundedCornerShape(16.dp)).background(p.surface).border(1.dp, if (color != null) color.copy(alpha = 0.6f) else p.outline, RoundedCornerShape(16.dp))
            .pressable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (enabled) c else p.textDim, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
}

@Composable
fun DangerButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    SecondaryButton(text, modifier, color = LocalPalette.current.danger, onClick = onClick)

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String = "Delete",
    dismiss: String = "Cancel",
    danger: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    val h = rememberHaptic()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surfaceHigh,
        title = { Text(title, color = p.text) },
        text = { Text(text, color = p.textDim) },
        confirmButton = { TextButton(onClick = { h(true); onConfirm() }) { Text(confirm, color = if (danger) p.danger else p.accent2, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss, color = p.textDim) } },
    )
}

// ---------------- images ----------------

@Composable
fun LocalImage(path: String?, modifier: Modifier = Modifier, placeholder: @Composable () -> Unit = {}) {
    val bmp by produceState<Bitmap?>(null, path) {
        value = if (path == null) null else withContext(Dispatchers.IO) { decodeSampled(path, 512) }
    }
    val b = bmp
    if (b != null) Image(b.asImageBitmap(), null, modifier, contentScale = ContentScale.Crop)
    else Box(modifier, contentAlignment = Alignment.Center) { placeholder() }
}

private fun decodeSampled(path: String, max: Int): Bitmap? = try {
    if (!File(path).exists()) null else {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        var s = 1
        while (o.outWidth / s > max * 2 || o.outHeight / s > max * 2) s *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
    }
} catch (e: Exception) { null }

/** Simple 2-column grid for use inside a scrolling column. */
@Composable
fun <T> Grid(items: List<T>, columns: Int = 2, spacing: Dp = 12.dp, cell: @Composable (Int, T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        items.chunked(columns).forEachIndexed { row, chunk ->
            Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                chunk.forEachIndexed { i, it -> Box(Modifier.weight(1f)) { cell(row * columns + i, it) } }
                repeat(columns - chunk.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
