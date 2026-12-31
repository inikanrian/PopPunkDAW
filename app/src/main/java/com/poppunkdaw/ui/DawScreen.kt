package com.poppunkdaw.ui
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
    val pmDraw by vm.pmDrawMode.collectAsState()
    val preview by vm.previewOn.collectAsState()

    Column(Modifier.fillMaxSize().background(Color(0xFF141416))) {
        // Top Header (FL Studio Mobile style)
        Row(
            Modifier.fillMaxWidth().height(34.dp).background(Color(0xFF1C1C20)).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("PopPunkDAW", color = Color(0xFF00E5FF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(4.dp))
            TabPill("TRACKS", tab == DawTab.TRACKS) { vm.setTab(DawTab.TRACKS) }
            TabPill("PIANO ROLL", tab == DawTab.PIANO_ROLL) { vm.setTab(DawTab.PIANO_ROLL) }
            TabPill("DRUMS", tab == DawTab.DRUMS) { vm.setTab(DawTab.DRUMS) }
            Spacer(Modifier.weight(1f))
            if (tab == DawTab.PIANO_ROLL) {
                FilterChip(
                    selected = pmDraw, onClick = { vm.togglePmDraw() },
                    label = { Text(if (pmDraw) "Draw: Palm Mute" else "Draw: Open", fontSize = 10.sp) },
                    modifier = Modifier.height(26.dp)
                )
                TextButton(onClick = { vm.clearRoll() }, contentPadding = PaddingValues(horizontal = 6.dp), modifier = Modifier.height(26.dp)) {
                    Text("Clear", color = Color(0xFFFF6E6E), fontSize = 10.sp)
                }
            }
            Text("B${curBar + 1}.${(curStep / 4) + 1}", color = Color.LightGray, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }

        // Main Workspace + Right FX Rack Drawer
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                when (tab) {
                    DawTab.TRACKS -> TracksView(vm, isPlaying, curBar, curStep)
                    DawTab.PIANO_ROLL -> PianoRollView(vm, isPlaying, curBar, curStep)
                    DawTab.DRUMS -> DrumsView(vm, isPlaying, curStep)
                }
            }
            if (showFx) FxDrawer(vm)
        }

        // Bottom Transport Bar (FL Studio Mobile layout)
        Row(
            Modifier.fillMaxWidth().height(42.dp).background(Color(0xFF1A1A1E)).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SmallBtn("FX", showFx) { vm.toggleFx() }
            SmallBtn("Prev", preview) { vm.togglePreview() }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.rewind() }, modifier = Modifier.height(30.dp), contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text("|< REV", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                Modifier.size(34.dp).clip(CircleShape)
                    .background(if (isPlaying) Color(0xFFFF2A85) else Color(0xFFE0E0E0))
                    .clickable { vm.togglePlay() },
                contentAlignment = Alignment.Center
            ) {
                Text(if (isPlaying) "■" else "▶", color = if (isPlaying) Color.White else Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = { vm.changeBpm(-5f) }, modifier = Modifier.height(30.dp), contentPadding = PaddingValues(horizontal = 4.dp)) { Text("-", color = Color.White, fontSize = 16.sp) }
            Text("${bpm.toInt()} BPM", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { vm.changeBpm(5f) }, modifier = Modifier.height(30.dp), contentPadding = PaddingValues(horizontal = 4.dp)) { Text("+", color = Color.White, fontSize = 16.sp) }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.height(26.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF2D2D34))
                    .clickable { vm.undo() }.padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text("Undo", color = Color.White, fontSize = 10.sp) }
            Text("RAM ${ramMb}MB", color = Color(0xFF76FF03), fontSize = 10.sp)
        }
    }
}

@Composable
private fun PianoRollView(vm: DawViewModel, isPlaying: Boolean, curBar: Int, curStep: Int) {
    val roll by vm.roll.collectAsState()
    val pmDraw by vm.pmDrawMode.collectAsState()
    val playheadIdx = (curBar * 8) + (curStep / 2)

    Column(Modifier.fillMaxSize()) {
        // Bar Ruler
        Row(Modifier.fillMaxWidth().height(18.dp).background(Color(0xFF222228))) {
            Box(Modifier.width(46.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Text("CHORD", color = Color.Gray, fontSize = 8.sp)
            }
            for (b in 0 until 4) {
                Box(Modifier.weight(1f).fillMaxHeight().background(if (isPlaying && curBar == b) Color(0xFF333344) else Color.Transparent), contentAlignment = Alignment.CenterStart) {
                    Text(" ${b + 1}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        // Rows (Vertical Keys on Left + 32-step Grid on Right)
        Column(Modifier.weight(1f).fillMaxWidth()) {
            ROLL_NOTES.forEachIndexed { rowIdx, (label, midi) ->
                val isSharp = label.contains("#")
                Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    // Piano Key
                    Box(
                        Modifier.width(46.dp).fillMaxHeight()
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
                        Text("  $label", color = if (isSharp) Color.White else Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    // 32 Note Cells
                    Row(Modifier.weight(1f).fillMaxHeight()) {
                        for (s in 0 until 32) {
                            val cell = roll[s]
                            val hasNote = cell.midi == midi
                            val isPh = isPlaying && playheadIdx == s
                            val baseBg = when {
                                isPh && hasNote -> Color.White
                                hasNote && cell.palmMute -> Color(0xFFFF9800)
                                hasNote -> Color(0xFFFF2A85)
                                isPh -> Color(0xFF3C4654)
                                (s / 8) % 2 == 0 -> if (rowIdx % 2 == 0) Color(0xFF1E1E22) else Color(0xFF232328)
                                else -> if (rowIdx % 2 == 0) Color(0xFF26262C) else Color(0xFF2B2B32)
                            }
                            Box(
                                Modifier.weight(1f).fillMaxHeight().padding(0.5.dp)
                                    .background(baseBg)
                                    .clickable { vm.toggleRollCell(s, midi) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TracksView(vm: DawViewModel, isPlaying: Boolean, curBar: Int, curStep: Int) {
    val mVol by vm.masterVol.collectAsState()
    val dVol by vm.drumVol.collectAsState()
    val gVol by vm.guitarVol.collectAsState()
    val dPan by vm.drumPan.collectAsState()
    val gPan by vm.guitarPan.collectAsState()
    val solo by vm.soloTrack.collectAsState()
    val playFrac = if (isPlaying) ((curBar * 16 + curStep) / 64f) else 0f

    Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TrackRow("MASTER", Color(0xFF00E5FF), false, null, 0f, mVol, {}, {}, { vm.setMasterVol(it) }, playFrac)
        TrackRow("Drums 4", Color(0xFF00E5FF), solo == "drums", { vm.toggleSolo("drums") }, dPan, dVol, { vm.setDrumPan(it) }, { vm.setTab(DawTab.DRUMS) }, { vm.setDrumVol(it) }, playFrac)
        TrackRow("Guitar 5 (Power Chord)", Color(0xFFFF2A85), solo == "guitar", { vm.toggleSolo("guitar") }, gPan, gVol, { vm.setGuitarPan(it) }, { vm.setTab(DawTab.PIANO_ROLL) }, { vm.setGuitarVol(it) }, playFrac)
    }
}

@Composable
private fun TrackRow(
    name: String, color: Color, isSolo: Boolean, onSolo: (() -> Unit)?,
    pan: Float, vol: Float, onPan: (Float) -> Unit, onOpen: () -> Unit, onVol: (Float) -> Unit, playFrac: Float
) {
    Row(
        Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF1E1E24)).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.width(5.dp).fillMaxHeight(0.7f).background(color))
        Column(Modifier.width(120.dp).clickable { onOpen() }) {
            Text(name, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            if (onSolo != null) {
                Text(if (isSolo) "SOLO ON" else "Solo", color = if (isSolo) Color(0xFFFFD740) else Color.Gray, fontSize = 9.sp, modifier = Modifier.clickable { onSolo() })
            }
        }
        Column(Modifier.width(70.dp)) {
            Text("Pan", color = Color.Gray, fontSize = 8.sp)
            Slider(value = pan, valueRange = -1f..1f, onValueChange = onPan, modifier = Modifier.height(18.dp))
        }
        Column(Modifier.width(96.dp)) {
            Text("Vol ${(vol * 100).toInt()}%", color = Color.Gray, fontSize = 8.sp)
            Slider(value = vol, onValueChange = onVol, modifier = Modifier.height(18.dp))
        }
        Box(Modifier.weight(1f).fillMaxHeight(0.7f).clip(RoundedCornerShape(4.dp)).background(Color(0xFF121216)).clickable { onOpen() }) {
            Box(Modifier.fillMaxWidth(0.95f).fillMaxHeight().background(color.copy(alpha = 0.22f)))
            Box(Modifier.fillMaxWidth(playFrac).fillMaxHeight().background(color.copy(alpha = 0.35f)))
        }
    }
}

@Composable
private fun DrumsView(vm: DawViewModel, isPlaying: Boolean, curStep: Int) {
    val grid by vm.drumGrid.collectAsState()
    val preset by vm.drumPreset.collectAsState()
    val names = listOf("KICK", "SNARE", "HAT", "CRASH")
    val colors = listOf(Color(0xFF00E5FF), Color(0xFFFF4081), Color(0xFF76FF03), Color(0xFFFFD740))
    val presets = listOf("Pop Punk", "D-Beat", "Half-Time")

    Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            presets.forEachIndexed { i, n ->
                FilterChip(selected = preset == i, onClick = { vm.selectPreset(i) }, label = { Text(n, fontSize = 10.sp) }, modifier = Modifier.height(26.dp))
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

@Composable
private fun FxDrawer(vm: DawViewModel) {
    val drive by vm.guitarDrive.collectAsState()
    val tone by vm.guitarTone.collectAsState()
    Column(Modifier.width(150.dp).fillMaxHeight().background(Color(0xFF1C1C22)).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("GUITAR FX RACK", color = Color(0xFFFF2A85), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("Drive: ${"%.1f".format(drive)}", color = Color.White, fontSize = 10.sp)
        Slider(value = drive, valueRange = 1f..16f, onValueChange = { vm.setGuitarDrive(it) }, modifier = Modifier.height(22.dp))
        Text("Cab Tone: ${(tone * 100).toInt()}%", color = Color.White, fontSize = 10.sp)
        Slider(value = tone, valueRange = 0.1f..1f, onValueChange = { vm.setGuitarTone(it) }, modifier = Modifier.height(22.dp))
        Text("Master Limiter: ON", color = Color(0xFF76FF03), fontSize = 9.sp)
    }
}

@Composable
private fun TabPill(text: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(24.dp).clip(RoundedCornerShape(5.dp))
            .background(if (active) Color(0xFFFF2A85) else Color(0xFF2A2A32))
            .clickable { onClick() }.padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun SmallBtn(text: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(26.dp).clip(RoundedCornerShape(5.dp))
            .background(if (active) Color(0xFF00E5FF) else Color(0xFF2A2A32))
            .clickable { onClick() }.padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (active) Color.Black else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
}
