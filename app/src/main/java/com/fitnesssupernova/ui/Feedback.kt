package com.fitnesssupernova.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitnesssupernova.data.AppData
import com.fitnesssupernova.ui.components.pressable
import com.fitnesssupernova.ui.components.rememberHaptic
import kotlinx.coroutines.delay

enum class NoticeKind { INFO, SUCCESS, WARN, ERROR, DELETED, RECORD }

/** A short message about what just happened, with an optional action (usually Undo). */
class Notice(val text: String, val kind: NoticeKind, val action: String?, val onAction: (() -> Unit)?, val millis: Long) {
    val id = ++counter
    private companion object { var counter = 0L }
}

/**
 * Feedback for the user's actions: one message at a time near the bottom of the screen, themed with the app's
 * colours, with a haptic tick (stronger for warnings, deletions and records). Newer messages replace older ones.
 */
class Notices {
    var current by mutableStateOf<Notice?>(null)
        private set

    fun show(text: String, kind: NoticeKind = NoticeKind.SUCCESS, action: String? = null, onAction: (() -> Unit)? = null) {
        val millis = when {
            onAction != null -> 6000L
            kind == NoticeKind.ERROR || kind == NoticeKind.WARN || kind == NoticeKind.RECORD -> 4500L
            else -> 2800L
        } + (text.length * 25L).coerceAtMost(2500L)
        current = Notice(text, kind, action, onAction, millis)
    }

    fun dismiss(n: Notice) { if (current?.id == n.id) current = null }
}

/**
 * Runs [change] and shows [text] with an Undo that puts back what the user edits by hand (exercises, routines,
 * equipment, weekly plan, injuries, settings); logged sessions, stats and recovery are kept as they are now.
 */
fun AppState.undoable(text: String, kind: NoticeKind = NoticeKind.DELETED, change: () -> Unit) {
    val before = repo.value
    change()
    notices.show(text, kind, "Undo") {
        repo.update { now -> now.restoreEdits(before) }
        notices.show("Undone", NoticeKind.INFO)
    }
}

private fun AppData.restoreEdits(b: AppData) = copy(
    exercises = b.exercises, routines = b.routines, equipment = b.equipment, weekPlan = b.weekPlan,
    injuries = b.injuries, prefs = b.prefs,
)

fun AppState.notify(text: String, kind: NoticeKind = NoticeKind.SUCCESS) = notices.show(text, kind)

@Composable
fun NoticeHost(notices: Notices, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val haptic = rememberHaptic()
    val n = notices.current
    // keep the last message on screen while it slides away
    var shown by remember { mutableStateOf<Notice?>(null) }
    if (n != null) shown = n
    LaunchedEffect(n?.id) {
        if (n == null) return@LaunchedEffect
        haptic(n.kind == NoticeKind.WARN || n.kind == NoticeKind.ERROR || n.kind == NoticeKind.DELETED || n.kind == NoticeKind.RECORD)
        delay(n.millis)
        notices.dismiss(n)
    }
    AnimatedVisibility(
        visible = n != null, modifier = modifier,
        enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
    ) {
        val s = shown ?: return@AnimatedVisibility
        val (icon, tint) = when (s.kind) {
            NoticeKind.SUCCESS -> Icons.Filled.CheckCircle to p.ok
            NoticeKind.INFO -> Icons.Filled.Info to p.accent2
            NoticeKind.WARN -> Icons.Filled.WarningAmber to p.warn
            NoticeKind.ERROR -> Icons.Filled.ErrorOutline to p.danger
            NoticeKind.DELETED -> Icons.Filled.Delete to p.textDim
            NoticeKind.RECORD -> Icons.Filled.EmojiEvents to p.warn
        }
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth()
                .clip(RoundedCornerShape(16.dp)).background(p.surfaceHigh)
                .border(1.dp, tint.copy(alpha = .45f), RoundedCornerShape(16.dp))
                .pressable(haptic = false) { notices.dismiss(s) }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(s.text, color = p.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (s.action != null && s.onAction != null) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = .18f))
                        .pressable { notices.dismiss(s); s.onAction.invoke() }.padding(horizontal = 12.dp, vertical = 6.dp),
                ) { Text(s.action, color = if (tint == p.textDim) p.text else tint, fontWeight = FontWeight.Bold) }
            }
        }
    }
}
