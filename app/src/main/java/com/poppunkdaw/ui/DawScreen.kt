package com.poppunkdaw.ui
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.poppunkdaw.audio.NativeBridge
import com.poppunkdaw.state.DawTab
import com.poppunkdaw.state.DawViewModel
import com.poppunkdaw.state.ROLL_NOTES

@Composable
fun DawScreen(vm: DawViewModel) {
    val tab by vm.tab.collectAsState()
    val showFx by vm.showFx.collectAsState()
    val isPlaying by vm.isPlaying.collectAsState()
    val bpm by vm.bpm.collectAsState()
    val curStep by vm.curStep.collectAsState()
    val curBar by vm.curBar.collectAsState()
    val ramMb by vm.ramMb.collectAsState()
    val audioOk by vm.audioOk.collectAsState()
    val sr by vm.sampleRate.collectAsState()
    val pmDraw by vm.pmDrawMode.collectAsState()
    val preview by vm.previewOn.collectAsState()
    var showKeys by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Color(0xFF141418))) {
        // Top Header
        Row(
            Modifier.fillMaxWidth().height(32.dp).background(Color(0xFF1D1D23)).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("PopPunkDAW", color = Color(0xFF00E5FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            TabPill("TIMELINE", tab == DawTab.TRACKS) { vm.setTab(DawTab.TRACKS) }
            TabPill("PIANO ROLL", tab == DawTab.PIANO_ROLL) { vm.setTab(DawTab.PIANO_ROLL) }
            TabPill("DRUMS", tab == DawTab.DRUMS) { vm.setTab(DawTab.DRUMS) }
            Spacer(Modifier.weight(1f))
            if (tab == DawTab.PIANO_ROLL) {
                FilterChip(
                    selected = pmDraw, onClick = { vm.togglePmDraw() },
                    label = { Text(if (pmDraw) "Palm Mute" else "Open", fontSize = 9.sp) },
                    modifier = Modifier.height(22.dp)
                )
                TextButton(onClick = { vm.clearRoll() }, contentPadding = PaddingValues(horizontal = 4.dp), modifier = Modifier.height(22.dp)) {
                    Text("Clear", color = Color(0xFFFF6E6E), fontSize = 9.sp)
                }
            }
            Box(Modifier.size(7.dp).clip(CircleShape).background(if (audioOk) Color(0xFF76FF03) else Color(0xFFFF1744)))
            Text(if (audioOk) "${sr/1000}kHz" else "ERR", color = if (audioOk) Color(0xFF76FF03) else Color(0xFFFF5252), fontSize = 9.sp)
            Text("B${curBar + 1}.${(curStep / 4) + 1}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }

        // Main Workspace + Right FX Rack (Honeydew layout)
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                when (tab) {
                    DawTab.TRACKS -> TimelineView(vm, isPlaying, curBar, curStep)
                    DawTab.PIANO_ROLL -> PianoRollView(vm, isPlaying, curBar, curStep)
                    DawTab.DRUMS -> DrumsView(vm, isPlaying, curStep)
                }
            }
            if (showFx) FxRackPanel(vm)
        }

        // Optional Bottom Docked Power Chord Piano Keyboard (Honeydew style)
        if (showKeys) {
            Row(Modifier.fillMaxWidth().height(48.dp).background(Color(0xFF0E0E10)).padding(horizontal = 4.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                ROLL_NOTES.reversed().forEach { (label, midi) ->
                    val isSharp = label.contains("#")
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                            .background(if (isSharp) Color(0xFF202028) else Color(0xFFF0F0F2))
                            .pointerInput(midi, pmDraw) {
                                detectTapGestures(onPress = {
                                    NativeBridge.triggerPowerChord(midi, pmDraw)
                                    tryAwaitRelease()
                                    NativeBridge.releasePowerChord()
                                })
                            },
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Text(label, color = if (isSharp) Color(0xFFFF2A85) else Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 3.dp))
                    }
                }
            }
        }

        // Bottom Transport Bar (FL Studio Mobile / Honeydew style)
        Row(
            Modifier.fillMaxWidth().height(38.dp).background(Color(0xFF19191F)).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            SmallBtn("FX", showFx, Color(0xFFD500F9)) { vm.toggleFx() }
            SmallBtn("Keys", showKeys, Color(0xFFFF2A85)) { showKeys = !showKeys }
            SmallBtn("Prev", preview, Color(0xFF00E5FF)) { vm.togglePreview() }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.rewind() }, modifier = Modifier.height(26.dp), contentPadding = PaddingValues(horizontal = 5.dp)) {
                Text("|<", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                Modifier.size(30.dp).clip(CircleShape)
                    .background(if (isPlaying) Color(0xFFFF2A85) else Color(0xFFE8E8EA))
                    .clickable { vm.togglePlay() },
                contentAlignment = Alignment.Center
            ) {
                Text(if (isPlaying) "■" else "▶", color = if (isPlaying) Color.White else Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = { vm.changeBpm(-5f) }, modifier = Modifier.height(26.dp), contentPadding = PaddingValues(horizontal = 3.dp)) { Text("-", color = Color.White, fontSize = 14.sp) }
            Text("${bpm.toInt()} BPM", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { vm.changeBpm(5f) }, modifier = Modifier.height(26.dp), contentPadding = PaddingValues(horizontal = 3.dp)) { Text("+", color = Color.White, fontSize = 14.sp) }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.height(22.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF2B2B34))
                    .clickable { vm.undo() }.padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) { Text("Undo", color = Color.White, fontSize = 9.sp) }
            Text("RAM ${ramMb}MB", color = Color(0xFF76FF03), fontSize = 9.sp)
        }
    }
}

@Composable
private fun TimelineView(vm: DawViewModel, isPlaying: Boolean, curBar: Int, curStep: Int) {
    val blocks by vm.songBlocks.collectAsState()
    val solo by vm.soloTrack.collectAsState()
    val dVol by vm.drumVol.collectAsState()
    val gVol by vm.guitarVol.collectAsState()
    val bVol by vm.bassVol.collectAsState()
    val dPan by vm.drumPan.collectAsState()
    val gPan by vm.guitarPan.collectAsState()
    val bPan by vm.bassPan.collectAsState()

    val sections = listOf("INTRO", "V1", "V2", "PRE", "CH1", "CH2", "BRK", "OUT")
    val trackNames = listOf("Drums 4", "Guitar 5", "Bass 6", "Crash/Ride")
    val trackColors = listOf(Color(0xFF00E5FF), Color(0xFFFF2A85), Color(0xFF76FF03), Color(0xFFFFB300))

    Column(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().height(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("TRACK / MIXER", color = Color.Gray, fontSize = 8.sp, modifier = Modifier.width(198.dp))
            sections.forEachIndexed { b, label ->
                val isCur = isPlaying && curBar == b
                Box(
                    Modifier.weight(1f).fillMaxHeight().padding(horizontal = 1.dp)
                        .background(if (isCur) Color.White else Color(0xFF22222A)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("${b + 1}:$label", color = if (isCur) Color.Black else Color.LightGray, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        trackNames.forEachIndexed { tIdx, name ->
            val color = trackColors[tIdx]
            val isSolo = tIdx < 3 && solo == tIdx
            val vol = when (tIdx) { 0 -> dVol; 1 -> gVol; 2 -> bVol; else -> dVol }
            val pan = when (tIdx) { 0 -> dPan; 1 -> gPan; 2 -> bPan; else -> dPan }
            val openTarget = when (tIdx) { 1, 2 -> DawTab.PIANO_ROLL; else -> DawTab.DRUMS }

            Row(
                Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Color(0xFF1D1D24)).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(4.dp).fillMaxHeight(0.75f).background(color))
                Spacer(Modifier.width(5.dp))
                Column(Modifier.width(64.dp).clickable { vm.setTab(openTarget) }) {
                    Text(name, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    if (tIdx < 3) {
                        Text(if (isSolo) "SOLO" else "Solo", color = if (isSolo) Color(0xFFFFD740) else Color.Gray, fontSize = 8.sp,
                            modifier = Modifier.clickable { vm.toggleSolo(tIdx) })
                    } else {
                        Text("Layer", color = Color.Gray, fontSize = 8.sp)
                    }
                }
                if (tIdx < 3) {
                    Column(Modifier.width(46.dp)) {
                        Text("Pan", color = Color.Gray, fontSize = 7.sp)
                        ThinSlider((pan + 1f) / 2f, color) { f ->
                            val p = (f * 2f) - 1f
                            when (tIdx) { 0 -> vm.setDrumPan(p); 1 -> vm.setGuitarPan(p); 2 -> vm.setBassPan(p) }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.width(68.dp)) {
                        Text("Vol ${(vol * 100).toInt()}%", color = Color.Gray, fontSize = 7.sp)
                        ThinSlider(vol, color) { v ->
                            when (tIdx) { 0 -> vm.setDrumVol(v); 1 -> vm.setGuitarVol(v); 2 -> vm.setBassVol(v) }
                        }
                    }
                    Spacer(Modifier.width(3.dp))
                } else {
                    Spacer(Modifier.width(125.dp))
                }
                // 8 Pattern Blocks + thin vertical playhead line
                Box(Modifier.weight(1f).fillMaxHeight().padding(vertical = 3.dp)) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (b in 0 until 8) {
                            val on = blocks[tIdx][b]
                            val isCur = isPlaying && curBar == b
                            Box(
                                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(3.dp))
                                    .background(when {
                                        on && isCur -> color.copy(alpha = 0.90f)
                                        on -> color.copy(alpha = 0.42f)
                                        isCur -> Color(0xFF333342)
                                        else -> Color(0xFF131318)
                                    })
                                    .clickable { vm.toggleSongBlock(tIdx, b) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (on) Text("|||", color = Color.White.copy(alpha = 0.55f), fontSize = 8.sp)
                            }
                        }
                    }
                    if (isPlaying) {
                        val frac = ((curBar * 16 + curStep).toFloat() / 128f).coerceIn(0f, 1f)
                        Canvas(Modifier.fillMaxSize()) {
                            val x = size.width * frac
                            drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2f)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PianoRollView(vm: DawViewModel, isPlaying: Boolean, curBar: Int, curStep: Int) {
    val roll by vm.roll.collectAsState()
    val pmDraw by vm.pmDrawMode.collectAsState()
    val playheadIdx = ((curBar % 4) * 8) + (curStep / 2)

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(16.dp).background(Color(0xFF222228))) {
            Box(Modifier.width(44.dp).fillMaxHeight(), contentAlignment = Alignment.Center) { Text("CHORD", color = Color.Gray, fontSize = 7.sp) }
            for (b in 0 until 4) {
                Box(Modifier.weight(1f).fillMaxHeight().background(if (isPlaying && (curBar % 4) == b) Color(0xFF343448) else Color.Transparent), contentAlignment = Alignment.CenterStart) {
                    Text(" Bar ${b + 1}", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth()) {
            ROLL_NOTES.forEachIndexed { rowIdx, (label, midi) ->
                val isSharp = label.contains("#")
                Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.width(44.dp).fillMaxHeight()
                            .background(if (isSharp) Color(0xFF1A1A1E) else Color(0xFFEDEDED))
                            .pointerInput(midi, pmDraw) {
                                detectTapGestures(onPress = {
                                    NativeBridge.triggerPowerChord(midi, pmDraw)
                                    tryAwaitRelease()
                                    NativeBridge.releasePowerChord()
                                })
                            },
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Box(Modifier.width(4.dp).fillMaxHeight().background(Color(0xFFFF2A85)))
                        Text("  $label", color = if (isSharp) Color.White else Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.weight(1f).fillMaxHeight()) {
                        for (s in 0 until 32) {
                            val cell = roll[s]
                            val hasNote = cell.midi == midi
                            val isPh = isPlaying && playheadIdx == s
                            val bg = when {
                                isPh && hasNote -> Color.White
                                hasNote && cell.palmMute -> Color(0xFFFF9800)
                                hasNote -> Color(0xFFFF2A85)
                                isPh -> Color(0xFF3C4654)
                                (s / 8) % 2 == 0 -> if (rowIdx % 2 == 0) Color(0xFF1E1E22) else Color(0xFF232328)
                                else -> if (rowIdx % 2 == 0) Color(0xFF26262C) else Color(0xFF2B2B32)
                            }
                            Box(Modifier.weight(1f).fillMaxHeight().padding(0.5.dp).background(bg).clickable { vm.toggleRollCell(s, midi) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrumsView(vm: DawViewModel, isPlaying: Boolean, curStep: Int) {
    val grid by vm.drumGrid.collectAsState()
    val preset by vm.drumPreset.collectAsState()
    val names = listOf("KICK", "SNARE", "HAT", "CRASH")
    val colors = listOf(Color(0xFF00E5FF), Color(0xFFFF4081), Color(0xFF76FF03), Color(0xFFFFB300))
    val presets = listOf("Pop Punk", "D-Beat", "Half-Time")

    Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            presets.forEachIndexed { i, n ->
                FilterChip(selected = preset == i, onClick = { vm.selectPreset(i) }, label = { Text(n, fontSize = 10.sp) }, modifier = Modifier.height(24.dp))
            }
        }
        names.forEachIndexed { ch, label ->
            Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(label, color = colors[ch], fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(42.dp))
                grid[ch].forEachIndexed { s, on ->
                    val ph = isPlaying && curStep == s
                    val bg = when {
                        on && ph -> Color.White
                        on -> colors[ch]
                        ph -> Color(0xFF3E4A59)
                        (s / 4) % 2 == 0 -> Color(0xFF1E1E24)
                        else -> Color(0xFF282832)
                    }
                    Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(bg).clickable { vm.toggleDrumStep(ch, s) })
                }
            }
        }
    }
}

// Honeydew-style Right FX Rack with glowing Rotary Knobs!
@Composable
private fun FxRackPanel(vm: DawViewModel) {
    val drive by vm.guitarDrive.collectAsState()
    val tone by vm.guitarTone.collectAsState()
    val rev by vm.reverbMix.collectAsState()
    val gate by vm.gateOn.collectAsState()
    val boost by vm.bassBoostOn.collectAsState()
    val delay by vm.delayOn.collectAsState()

    Column(
        Modifier.width(178.dp).fillMaxHeight().background(Color(0xFF1A1A22)).verticalScroll(rememberScrollState()).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color(0xFF23232D)).padding(6.dp)) {
            Text("Amp / Overdrive", color = Color(0xFFFF2A85), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RotaryKnob("Drive", (drive - 1f) / 15f, Color(0xFFFF2A85), "${"%.1f".format(drive)}") { vm.setGuitarDrive(1f + it * 15f) }
                RotaryKnob("Tone", (tone - 0.1f) / 0.9f, Color(0xFFD500F9), "${(tone * 100).toInt()}%") { vm.setGuitarTone(0.1f + it * 0.9f) }
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color(0xFF23232D)).padding(6.dp)) {
            Text("Reverb / Room", color = Color(0xFF00E5FF), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RotaryKnob("Mix", rev / 0.6f, Color(0xFF00E5FF), "${(rev * 100).toInt()}%") { vm.setReverbMix(it * 0.6f) }
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color(0xFF23232D)).padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("+ Add Module", color = Color(0xFF76FF03), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            FilterChip(selected = gate, onClick = { vm.toggleGate() }, label = { Text("Noise Gate", fontSize = 9.sp) }, modifier = Modifier.fillMaxWidth().height(24.dp))
            FilterChip(selected = boost, onClick = { vm.toggleBassBoost() }, label = { Text("Bass Drive", fontSize = 9.sp) }, modifier = Modifier.fillMaxWidth().height(24.dp))
            FilterChip(selected = delay, onClick = { vm.toggleDelay() }, label = { Text("Slap Delay", fontSize = 9.sp) }, modifier = Modifier.fillMaxWidth().height(24.dp))
        }
    }
}

@Composable
private fun ThinSlider(value: Float, color: Color, onChange: (Float) -> Unit) {
    val c = value.coerceIn(0f, 1f)
    Box(
        Modifier.fillMaxWidth().height(16.dp)
            .pointerInput(Unit) { detectTapGestures { o -> onChange((o.x / size.width.toFloat()).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { ch, _ -> ch.consume(); onChange((ch.position.x / size.width.toFloat()).coerceIn(0f, 1f)) } },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF343440)))
        Box(Modifier.fillMaxWidth(c).height(4.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Box(Modifier.fillMaxWidth(c), contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        }
    }
}

@Composable
private fun RotaryKnob(label: String, value: Float, color: Color, text: String, onChange: (Float) -> Unit) {
    val c = value.coerceIn(0f, 1f)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(44.dp).pointerInput(c) {
                detectVerticalDragGestures { ch, drag ->
                    ch.consume()
                    onChange((c - drag / 120f).coerceIn(0f, 1f))
                }
            },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize().padding(3.dp)) {
                val stroke = Stroke(width = 6f, cap = StrokeCap.Round)
                drawArc(Color(0xFF3A3A48), startAngle = 135f, sweepAngle = 270f, useCenter = false, style = stroke, size = Size(size.width, size.height))
                drawArc(color, startAngle = 135f, sweepAngle = 270f * c, useCenter = false, style = stroke, size = Size(size.width, size.height))
            }
            Text(text, color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, color = Color.LightGray, fontSize = 8.sp)
    }
}

@Composable
private fun TabPill(text: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(22.dp).clip(RoundedCornerShape(5.dp))
            .background(if (active) Color(0xFFFF2A85) else Color(0xFF2A2A32))
            .clickable { onClick() }.padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun SmallBtn(text: String, active: Boolean, activeColor: Color, onClick: () -> Unit) {
    Box(
        Modifier.height(24.dp).clip(RoundedCornerShape(5.dp))
            .background(if (active) activeColor else Color(0xFF2A2A32))
            .clickable { onClick() }.padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (active) Color.Black else Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold) }
}
