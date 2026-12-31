package com.poppunkdaw.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.poppunkdaw.audio.WavWaveform
import com.poppunkdaw.midi.MidiCodec
import com.poppunkdaw.state.DawViewModel
import com.poppunkdaw.state.PolyNote
import kotlin.math.abs
import kotlin.math.sin

// Exact Honeydew Classic Gray theme tokens from src/theme.rs
object HdTheme {
    val Background  = Color(0xFF21272B) // theme.rs background
    val ControlFill = Color(0xFF31373B) // theme.rs control_fill
    val ModuleFill  = Color(0xFF394046) // theme.rs module_fill
    val MenuFill    = Color(0xFF434C51) // theme.rs menu_fill
    val Text        = Color(0xFFC7CEDA) // theme.rs text
    val TextOnAccent = Color(0xFF21272B)
    val Accent      = Color(0xFFFB8B3F) // theme.rs accent
    val Dim         = Color(0xFF8A95A5)
    val BarBg       = Color(0xFF1A1F23)

    val Coral   = Color(0xFFFF6B4A) // Drums
    val Magenta = Color(0xFFE84AF0) // Guitar / DW Sampler
    val Cyan    = Color(0xFF29D8FF) // Bass
    val Lime    = Color(0xFF8CE632) // Keys / FX
    val Yellow  = Color(0xFFF5D033) // Crash / Notes
}

/**
 * Renders REAL note / drum-hit previews inside each Playlist bar clip
 * instead of hardcoded decorative lines.
 */
@Composable
fun RealPlaylistClipPreview(
    trackEngineIdx: Int,
    notes: List<PolyNote>,
    drumGrid: List<List<Boolean>>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val ink = Color(0xFF101418).copy(alpha = 0.55f)
        when (trackEngineIdx) {
            0 -> {
                // Drums: Kick/Snare/Hat/Crash actual 16-step ticks
                for (ch in 0..2) {
                    val row = drumGrid.getOrNull(ch) ?: continue
                    val y = size.height * (0.22f + ch * 0.28f)
                    for (s in 0..15) {
                        if (row.getOrNull(s) == true) {
                            val x = size.width * (s / 16f)
                            drawRect(ink, Offset(x, y), Size(maxOf(2f, size.width / 22f), 2.5.dp.toPx()))
                        }
                    }
                }
            }
            1 -> {
                // Guitar / DW: actual PolyNote rectangles mapped to 48..72 pitch
                if (notes.isNotEmpty()) {
                    for (n in notes) {
                        val x = size.width * (n.step / 16f)
                        val w = maxOf(2.5f, size.width * (n.length / 16f))
                        val normY = 1f - ((n.midi - 48f) / 24f).coerceIn(0f, 1f)
                        val y = normY * (size.height - 2.dp.toPx())
                        drawRect(ink, Offset(x, y), Size(w, 2.dp.toPx()))
                    }
                }
            }
            2 -> {
                // Bass: lowest root note per step from Guitar/DW notes
                val grouped = notes.groupBy { it.step }
                grouped.forEach { (step, list) ->
                    val root = list.minByOrNull { it.midi } ?: return@forEach
                    val x = size.width * (step / 16f)
                    val w = maxOf(3f, size.width * (root.length / 16f))
                    val normY = 1f - ((root.midi - 48f) / 24f).coerceIn(0f, 1f)
                    val y = (0.35f + normY * 0.55f) * size.height
                    drawRect(ink, Offset(x, y), Size(w, 2.5.dp.toPx()))
                }
            }
            3 -> {
                // Crash: real hits from drumGrid[3]
                val row = drumGrid.getOrNull(3) ?: return@Canvas
                for (s in 0..15) {
                    if (row.getOrNull(s) == true) {
                        val x = size.width * (s / 16f)
                        drawLine(ink, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
                    }
                }
            }
        }
    }
}

/**
 * Honeydew-style Audio Clip Waveform Editor (trim, fade in/out, gain, reverse, loop).
 */
@Composable
fun HoneydewAudioClipEditor(vm: DawViewModel) {
    val context = LocalContext.current
    val samplerName by vm.samplerName.collectAsState()
    val myFiles by vm.myFiles.collectAsState()
    val rev by vm.sReverse.collectAsState()
    val loop by vm.sLoop.collectAsState()
    val mono by vm.sMono.collectAsState()
    val pitch by vm.sPitch.collectAsState()

    var trimStart by remember { mutableStateOf(0.0f) }
    var trimEnd by remember { mutableStateOf(1.0f) }
    var fadeIn by remember { mutableStateOf(0.08f) }
    var fadeOut by remember { mutableStateOf(0.14f) }
    var clipGain by remember { mutableStateOf(1.0f) }

    val loadedItem = remember(samplerName, myFiles) {
        myFiles.firstOrNull { it.name.startsWith(samplerName.take(10), ignoreCase = true) }
    }
    val realPeaks = remember(loadedItem?.path) {
        loadedItem?.path?.let { WavWaveform.loadPeaks(it, 96) } ?: emptyList()
    }
    val peaks = remember(realPeaks, rev) {
        val base = if (realPeaks.isNotEmpty()) realPeaks else List(96) { i ->
            val t = i / 95f
            (abs(sin(t * 28f)) * (1f - t * 0.65f) * 0.85f + 0.08f).coerceIn(0f, 1f)
        }
        if (rev) base.reversed() else base
    }

    val wavPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            vm.importWavUri(context, uri)
            vm.refreshMyFiles(context)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(HdTheme.Background).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("AUDIO CLIP", color = HdTheme.Accent, fontSize = 11.sp, fontWeight = FontWeight.Black)
                Text(
                    if (realPeaks.isNotEmpty()) "$samplerName (WAV)" else "$samplerName (Preview)",
                    color = HdTheme.Text, fontSize = 10.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ClipToggleChip("REV", rev, HdTheme.Coral) { vm.toggleSReverse() }
                ClipToggleChip("LOOP", loop, HdTheme.Lime) { vm.toggleSLoop() }
                ClipToggleChip("MONO", mono, HdTheme.Cyan) { vm.toggleSMono() }
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(HdTheme.Accent)
                        .clickable { wavPicker.launch(arrayOf("audio/wav", "audio/x-wav", "audio/*")) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) { Text("Load .WAV", color = HdTheme.TextOnAccent, fontSize = 9.sp, fontWeight = FontWeight.Black) }
            }
        }

        // Waveform Canvas with Trim Region & Fade Curves
        Box(
            modifier = Modifier.fillMaxWidth().weight(1f)
                .clip(RoundedCornerShape(6.dp))
                .background(HdTheme.BarBg)
                .border(1.dp, HdTheme.MenuFill, RoundedCornerShape(6.dp))
                .padding(8.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val midY = size.height / 2f
                val stepW = size.width / peaks.size.toFloat()

                // Center zero line
                drawLine(HdTheme.MenuFill, Offset(0f, midY), Offset(size.width, midY), 1.dp.toPx())

                // Draw PCM bars
                peaks.forEachIndexed { idx, amp ->
                    val frac = idx / (peaks.size - 1).toFloat()
                    val inRegion = frac in trimStart..trimEnd
                    var env = clipGain
                    if (inRegion) {
                        val rel = (frac - trimStart) / (trimEnd - trimStart).coerceAtLeast(0.01f)
                        if (fadeIn > 0.01f && rel < fadeIn) env *= (rel / fadeIn)
                        if (fadeOut > 0.01f && rel > 1f - fadeOut) env *= ((1f - rel) / fadeOut)
                    }
                    val h = (amp * env * midY * 0.92f).coerceAtLeast(1.5f)
                    val col = if (inRegion) HdTheme.Magenta else HdTheme.MenuFill.copy(alpha = 0.45f)
                    val x = idx * stepW
                    drawRect(col, Offset(x, midY - h), Size(maxOf(1.5f, stepW - 1.5f), h * 2f))
                }

                // Dimmed trimmed outer regions
                drawRect(Color.Black.copy(alpha = 0.45f), Offset(0f, 0f), Size(size.width * trimStart, size.height))
                drawRect(Color.Black.copy(alpha = 0.45f), Offset(size.width * trimEnd, 0f), Size(size.width * (1f - trimEnd), size.height))

                // Start / End lines
                val sx = size.width * trimStart
                val ex = size.width * trimEnd
                drawLine(HdTheme.Lime, Offset(sx, 0f), Offset(sx, size.height), 2.dp.toPx())
                drawLine(HdTheme.Coral, Offset(ex, 0f), Offset(ex, size.height), 2.dp.toPx())

                // Fade In / Fade Out curve line overlay
                val fadePath = Path().apply {
                    moveTo(sx, size.height)
                    lineTo(sx + (ex - sx) * fadeIn, 6f)
                    lineTo(ex - (ex - sx) * fadeOut, 6f)
                    lineTo(ex, size.height)
                }
                drawPath(fadePath, HdTheme.Accent.copy(alpha = 0.85f), style = Stroke(width = 2.dp.toPx()))
            }
        }

        // Sliders row: Start, End, Fade In, Fade Out, Gain, Pitch
        Row(modifier = Modifier.fillMaxWidth().background(HdTheme.ControlFill, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ClipSliderCol("Start", trimStart, HdTheme.Lime, Modifier.weight(1f)) { trimStart = it.coerceAtMost((trimEnd - 0.05f).coerceAtLeast(0f)) }
            ClipSliderCol("End", trimEnd, HdTheme.Coral, Modifier.weight(1f)) { trimEnd = it.coerceAtLeast((trimStart + 0.05f).coerceAtMost(1f)) }
            ClipSliderCol("Fade In", fadeIn, HdTheme.Accent, Modifier.weight(1f)) { fadeIn = it.coerceIn(0f, 0.5f) }
            ClipSliderCol("Fade Out", fadeOut, HdTheme.Accent, Modifier.weight(1f)) { fadeOut = it.coerceIn(0f, 0.5f) }
            ClipSliderCol("Gain", clipGain / 1.5f, HdTheme.Cyan, Modifier.weight(1f)) { clipGain = (it * 1.5f).coerceIn(0.1f, 1.5f) }
            ClipSliderCol("Pitch ${pitch.toInt()}st", (pitch + 12f) / 24f, HdTheme.Yellow, Modifier.weight(1f)) { vm.setSPitch((it * 24f) - 12f) }
        }
    }
}

@Composable
private fun ClipToggleChip(label: String, on: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier.clip(RoundedCornerShape(4.dp))
            .background(if (on) color else HdTheme.ModuleFill)
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(label, color = if (on) HdTheme.TextOnAccent else HdTheme.Dim, fontSize = 9.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun ClipSliderCol(label: String, value: Float, color: Color, modifier: Modifier, onChange: (Float) -> Unit) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = HdTheme.Text, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onChange,
            modifier = Modifier.height(22.dp),
            colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color, inactiveTrackColor = HdTheme.MenuFill)
        )
    }
}

/**
 * Reusable MIDI (.mid) Export & Import block for Drawer & FILES tab.
 */
@Composable
fun HoneydewMidiSection(vm: DawViewModel) {
    val context = LocalContext.current
    val projectName by vm.projectName.collectAsState()
    val bpm by vm.bpm.collectAsState()
    val notes by vm.notes.collectAsState()
    val drumGrid by vm.drumGrid.collectAsState()
    val songBlocks by vm.songBlocks.collectAsState()
    var midiStatus by remember { mutableStateOf("") }

    val midiPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val res = MidiCodec.importMidiUri(context, uri)
            if (res.notes.isNotEmpty()) {
                vm.clearRoll()
                res.notes.forEach { n -> vm.tapRollCell(n.step, n.midi) }
            }
            midiStatus = res.summary
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(HdTheme.ModuleFill)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("MIDI (.mid SMF)", color = HdTheme.Accent, fontSize = 9.sp, fontWeight = FontWeight.Black)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(4.dp)).background(HdTheme.Cyan)
                    .clickable {
                        val f = MidiCodec.exportSongToMidi(context, projectName, bpm, notes, drumGrid, songBlocks)
                        midiStatus = "Saved: ${f.name}"
                    }.padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) { Text("Export .mid", color = HdTheme.TextOnAccent, fontSize = 9.sp, fontWeight = FontWeight.Black) }
            Box(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(4.dp)).background(HdTheme.Lime)
                    .clickable { midiPicker.launch(arrayOf("audio/midi", "audio/x-midi", "*/*")) }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) { Text("Import .mid", color = HdTheme.TextOnAccent, fontSize = 9.sp, fontWeight = FontWeight.Black) }
        }
        if (midiStatus.isNotEmpty()) {
            Text(midiStatus, color = HdTheme.Text, fontSize = 8.sp)
        }
    }
}
