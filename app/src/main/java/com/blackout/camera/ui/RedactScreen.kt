package com.blackout.camera.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blackout.camera.data.Bar
import com.blackout.camera.data.Redact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot

/** Draw black bars over a photo, then replace the original with the burned-in copy. */
@Composable
fun RedactScreen(uri: Uri, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bars = remember { mutableStateListOf<Bar>() }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val loaded by produceState<Result<Redact.Loaded>?>(null, uri) {
        value = withContext(Dispatchers.IO) { runCatching { Redact.load(context, uri) } }
    }
    BackHandler(onBack = onDone)

    Column(Modifier.fillMaxSize().background(C.Bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Cancel", color = C.Sub, fontSize = 15.sp, modifier = Modifier.clickable(enabled = !busy, onClick = onDone))
            Text("Redact", color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text("Save", color = C.AccentInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(enabled = !busy) {
                if (bars.isEmpty()) Toast.makeText(context, "Draw at least one bar first", Toast.LENGTH_SHORT).show() else confirm = true
            })
        }

        val result = loaded
        val photo = result?.getOrNull()
        if (result != null && photo == null) {
            Text("Couldn't open this photo", color = C.Sub, modifier = Modifier.padding(32.dp).fillMaxWidth(), textAlign = TextAlign.Center)
        }
        if (photo != null) {
            val bw = photo.preview.width.toFloat()
            val bh = photo.preview.height.toFloat()
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val cw = constraints.maxWidth.toFloat()
                val ch = constraints.maxHeight.toFloat()
                val s = minOf(cw / bw, ch / bh)
                val dw = bw * s
                val dh = bh * s
                val ox = (cw - dw) / 2f
                val oy = (ch - dh) / 2f
                Image(photo.preview.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                Canvas(
                    Modifier.fillMaxSize().pointerInput(cw, ch, bw, bh) {
                        val handle = 28.dp.toPx()
                        var mode = 0 // 0 new bar, 1 move, 2 resize
                        var idx = -1
                        var sx = 0f
                        var sy = 0f
                        var orig = Bar(0f, 0f, 0f, 0f)
                        fun nx(x: Float) = ((x - ox) / dw).coerceIn(0f, 1f)
                        fun ny(y: Float) = ((y - oy) / dh).coerceIn(0f, 1f)
                        fun end() {
                            if (mode == 0 && idx in bars.indices && bars[idx].isTiny()) bars.removeAt(idx)
                            idx = -1
                        }
                        detectDragGestures(
                            onDragStart = { p ->
                                sx = nx(p.x); sy = ny(p.y)
                                idx = bars.indexOfLast { hypot(ox + it.r * dw - p.x, oy + it.b * dh - p.y) < handle }
                                if (idx >= 0) mode = 2 else {
                                    idx = bars.indexOfLast { sx in it.l..it.r && sy in it.t..it.b }
                                    if (idx >= 0) mode = 1 else { mode = 0; bars.add(Bar(sx, sy, sx, sy)); idx = bars.lastIndex }
                                }
                                orig = bars[idx]
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                if (idx in bars.indices) {
                                    val x = nx(change.position.x)
                                    val y = ny(change.position.y)
                                    bars[idx] = when (mode) {
                                        0 -> Bar.of(sx, sy, x, y)
                                        1 -> orig.moved(x - sx, y - sy)
                                        else -> Bar.of(orig.l, orig.t, x, y)
                                    }
                                }
                            },
                            onDragEnd = { end() },
                            onDragCancel = { end() },
                        )
                    },
                ) {
                    val grip = 10.dp.toPx()
                    bars.forEach {
                        val tl = Offset(ox + it.l * dw, oy + it.t * dh)
                        val sz = Size((it.r - it.l) * dw, (it.b - it.t) * dh)
                        drawRect(Color.Black, tl, sz)
                        drawRect(Color(0x99FFFFFF), tl, sz, style = Stroke(1.dp.toPx()))
                        drawRect(Color.White, Offset(tl.x + sz.width - grip / 2, tl.y + sz.height - grip / 2), Size(grip, grip))
                    }
                }
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("Undo" to { bars.removeLastOrNull(); Unit }, "Clear all" to { bars.clear() }).forEach { (label, act) ->
                        Text(label, color = C.Text, fontSize = 14.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).border(1.dp, C.Line, RoundedCornerShape(10.dp)).clickable(onClick = act).padding(vertical = 10.dp))
                    }
                }
                Text("Drag to draw a bar. Drag a bar to move it. Drag its corner to resize. Saving replaces the original.",
                    color = C.Sub, fontSize = 12.sp)
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Replace the original?") },
            text = { Text("This replaces the original. It can't be undone.") },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel", color = C.Sub) } },
            confirmButton = {
                TextButton(onClick = {
                    val p = loaded?.getOrNull() ?: return@TextButton
                    confirm = false
                    busy = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            runCatching { Redact.burn(p.full, bars.toList()); Redact.replace(context, uri, p.full) }
                        }
                        busy = false
                        val found = res.getOrNull()
                        val msg = when {
                            found == null -> "Couldn't save. Your original wasn't changed."
                            found.isEmpty() -> "Redacted. Original replaced."
                            else -> "Redacted, but the check found: " + found.joinToString()
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        if (found != null) onDone()
                    }
                }) { Text("Replace", color = C.Rec) }
            },
        )
    }
}
