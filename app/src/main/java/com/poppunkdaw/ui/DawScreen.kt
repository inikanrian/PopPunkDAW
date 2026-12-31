package com.poppunkdaw.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.poppunkdaw.state.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class RightMenuTab { SONGS, EXPORT, SETTINGS }

@Composable
fun DawScreen(vm: DawViewModel) {
    val context = LocalContext.current
    val tab by vm.tab.collectAsState()
    val showAdd by vm.showAddChannel.collectAsState()
    val playing by vm.isPlaying.collectAsState()
    val bpm by vm.bpm.collectAsState()
    val curStep by vm.curStep.collectAsState()
    val curBar by vm.curBar.collectAsState()
    val ramMb by vm.ramMb.collectAsState()
    val audioOk by vm.audioOk.collectAsState()
    val sr by vm.sampleRate.collectAsState()
    val projectName by vm.projectName.collectAsState()
    val notes by vm.notes.collectAsState()

    var showMixer by remember { mutableStateOf(false) }
    var showClipEditor by remember { mutableStateOf(false) }
    var showRack by remember { mutableStateOf(false) }
    var showKeys by remember { mutableStateOf(false) }
    var showRightMenu by remember { mutableStateOf(false) }
    var menuTab by remember { mutableStateOf(RightMenuTab.SONGS) }
    var selectedTrack by remember { mutableStateOf(1) } // 0=Drums, 1=Guitar/DW, 2=Bass, 3=Crash

    // Crash independent display/control state (scales drum bus if soloed)
    var crashVol by remember { mutableStateOf(0.85f) }
    var crashPan by remember { mutableStateOf(0.18f) }

    val trackColors = listOf(HdTheme.Coral, HdTheme.Magenta, HdTheme.Cyan, HdTheme.Yellow)
    val rackAccent = trackColors[selectedTrack.coerceIn(0, 3)]

    // Real-time sounding MIDI notes at the current playhead step
    val soundingMidis = remember(playing, curStep, notes) {
        if (!playing) emptySet()
        else notes.filter { curStep >= it.step && curStep < it.step + it.length }.map { it.midi }.toSet()
    }

    LaunchedEffect(Unit) {
        vm.refreshMyFiles(context)
        vm.refreshProjects(context)
        vm.setTab(DawTab.TRACKS)
    }

    Column(modifier = Modifier.fillMaxSize().background(HdTheme.Background)) {
        // 1. TOP BAR (Honeydew Classic Gray)
        Row(
            modifier = Modifier.fillMaxWidth().height(32.dp).background(HdTheme.BarBg).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(projectName, color = HdTheme.Text, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                HdMiniNav("PLAYLIST", !showMixer && !showClipEditor && tab == DawTab.TRACKS, HdTheme.Text) {
                    showMixer = false; showClipEditor = false; vm.setTab(DawTab.TRACKS)
                }
                HdMiniNav("PIANO", !showMixer && !showClipEditor && tab == DawTab.PIANO_ROLL, HdTheme.Yellow) {
                    showMixer = false; showClipEditor = false; vm.setTab(DawTab.PIANO_ROLL)
                }
                HdMiniNav("DRUMS", !showMixer && !showClipEditor && tab == DawTab.DRUMS, HdTheme.Coral) {
                    showMixer = false; showClipEditor = false; vm.setTab(DawTab.DRUMS)
                }
                HdMiniNav("MIXER", showMixer, HdTheme.Lime) {
                    showClipEditor = false; showMixer = true
                }
                HdMiniNav("CLIP", showClipEditor, HdTheme.Magenta) {
                    showMixer = false; showClipEditor = true
                }
                HdMiniNav("FILES", !showMixer && !showClipEditor && tab == DawTab.FILES, HdTheme.Cyan) {
                    showMixer = false; showClipEditor = false; vm.refreshMyFiles(context); vm.setTab(DawTab.FILES)
                }
                Box(
                    modifier = Modifier.size(18.dp).clip(CircleShape).background(HdTheme.MenuFill).clickable { vm.toggleAddChannel() },
                    contentAlignment = Alignment.Center
                ) { Text("+", color = HdTheme.Text, fontSize = 12.sp, fontWeight = FontWeight.Black) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(if (audioOk) Color(0xFF4ADE80) else Color(0xFFEF4444)))
                Text("${sr / 1000}k  B${curBar + 1}.${(curStep / 4) + 1}", color = HdTheme.Dim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Box(
                    modifier = Modifier.size(22.dp).clip(CircleShape)
                        .background(if (showRightMenu) HdTheme.Accent else HdTheme.MenuFill)
                        .clickable {
                            vm.refreshProjects(context)
                            showRightMenu = !showRightMenu
                        },
                    contentAlignment = Alignment.Center
                ) { Text("≡", color = if (showRightMenu) HdTheme.TextOnAccent else HdTheme.Text, fontSize = 12.sp, fontWeight = FontWeight.Black) }
            }
        }

        // 2. MAIN WORKSPACE
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when {
                        showMixer -> HoneydewMixerView(vm, crashVol, crashPan, { crashVol = it }, { crashPan = it })
                        showClipEditor -> HoneydewAudioClipEditor(vm)
                        tab == DawTab.TRACKS -> HoneydewPlaylist(
                            vm, curBar, curStep, playing, selectedTrack,
                            crashVol, crashPan, { crashVol = it }, { crashPan = it }
                        ) { selectedTrack = it }
                        tab == DawTab.PIANO_ROLL -> HoneydewPianoRoll(vm, curStep, playing, soundingMidis)
                        tab == DawTab.DRUMS -> HoneydewDrumsView(vm, curStep, playing)
                        tab == DawTab.FILES -> HoneydewFilesView(vm)
                    }
                }
                if (showRack && !showMixer && !showClipEditor) {
                    HoneydewRightRack(vm, rackAccent, selectedTrack) { showRack = false }
                }
            }

            // Slide-over right drawer (SONGS | EXPORT | SETTINGS)
            if (showRightMenu) {
                HoneydewRightDrawer(
                    vm = vm,
                    menuTab = menuTab,
                    onTabChange = { menuTab = it },
                    onClose = { showRightMenu = false },
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }
        }

        // 3. OPTIONAL BOTTOM PIANO KEYBOARD (starts closed; lights up sounding keys!)
        if (showKeys) {
            HoneydewBottomKeyboard(vm, soundingMidis)
        }

        // 4. ULTRA-THIN CENTERED TRANSPORT BAR
        Row(
            modifier = Modifier.fillMaxWidth().height(38.dp).background(HdTheme.BarBg).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                HdPill("MIX", showMixer, HdTheme.Lime) { showClipEditor = false; showMixer = !showMixer }
                HdPill("RACK", showRack && !showMixer && !showClipEditor, rackAccent) { showRack = !showRack }
                HdPill("KEYS", showKeys, HdTheme.Cyan) { showKeys = !showKeys }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("|<", color = HdTheme.Dim, fontSize = 13.sp, fontWeight = FontWeight.Black, modifier = Modifier.clickable { vm.rewind() }.padding(4.dp))
                Box(
                    modifier = Modifier.size(30.dp).clip(CircleShape)
                        .border(1.5.dp, if (playing) HdTheme.Accent else HdTheme.Text, CircleShape)
                        .background(if (playing) HdTheme.Accent.copy(alpha = 0.2f) else Color.Transparent)
                        .clickable { vm.togglePlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (playing) "||" else "▶", color = if (playing) HdTheme.Accent else HdTheme.Text, fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("−", color = HdTheme.Dim, fontSize = 13.sp, fontWeight = FontWeight.Black, modifier = Modifier.clickable { vm.changeBpm(-5f) }.padding(3.dp))
                    Text("${bpm.toInt()}", color = HdTheme.Text, fontSize = 12.sp, fontWeight = FontWeight.Black)
                    Text("BPM", color = HdTheme.Dim, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                    Text("+", color = HdTheme.Dim, fontSize = 13.sp, fontWeight = FontWeight.Black, modifier = Modifier.clickable { vm.changeBpm(5f) }.padding(3.dp))
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("UNDO", color = HdTheme.Dim, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.undo() })
                Text("RAM ${ramMb}MB", color = HdTheme.Lime, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showAdd) AddChannelDialog(vm)
}

@Composable
private fun HdMiniNav(label: String, active: Boolean, color: Color, onClick: () -> Unit) {
    Text(
        label,
        color = if (active) color else HdTheme.Dim,
        fontSize = 9.sp,
        fontWeight = if (active) FontWeight.Black else FontWeight.SemiBold,
        modifier = Modifier.clickable { onClick() }.padding(horizontal = 3.dp, vertical = 2.dp)
    )
}

@Composable
private fun HdPill(label: String, active: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier.clip(RoundedCornerShape(10.dp))
            .background(if (active) color else HdTheme.ControlFill)
            .border(0.5.dp, if (active) color else HdTheme.MenuFill, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(label, color = if (active) HdTheme.TextOnAccent else HdTheme.Text, fontSize = 8.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun HdChip(label: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(bg).clickable { onClick() }.padding(horizontal = 7.dp, vertical = 3.dp)
    ) { Text(label, color = fg, fontSize = 9.sp, fontWeight = FontWeight.Black) }
}

// ---------------------------------------------------------------------------
// PLAYLIST with REAL MIDI / Drum clip previews + Crash Solo/Pan/Vol
// ---------------------------------------------------------------------------
@Composable
private fun HoneydewPlaylist(
    vm: DawViewModel,
    curBar: Int,
    curStep: Int,
    playing: Boolean,
    selectedTrack: Int,
    crashVol: Float,
    crashPan: Float,
    onCrashVol: (Float) -> Unit,
    onCrashPan: (Float) -> Unit,
    onSelectTrack: (Int) -> Unit
) {
    val blocks by vm.songBlocks.collectAsState()
    val channels by vm.channels.collectAsState()
    val notes by vm.notes.collectAsState()
    val drumGrid by vm.drumGrid.collectAsState()
    val solo by vm.soloTrack.collectAsState()
    val drumV by vm.drumVol.collectAsState(); val gtrV by vm.guitarVol.collectAsState(); val bassV by vm.bassVol.collectAsState()
    val drumP by vm.drumPan.collectAsState(); val gtrP by vm.guitarPan.collectAsState(); val bassP by vm.bassPan.collectAsState()
    val selectedBar by vm.selectedBar.collectAsState(); val copiedBar by vm.copiedBar.collectAsState()
    val colors = listOf(HdTheme.Coral, HdTheme.Magenta, HdTheme.Cyan, HdTheme.Yellow, HdTheme.Lime, Color(0xFFF472B6))
    val vols = listOf(drumV, gtrV, bassV, crashVol)
    val pans = listOf(drumP, gtrP, bassP, crashPan)
    val headerW = 166.dp

    Column(modifier = Modifier.fillMaxSize().background(HdTheme.Background)) {
        if (selectedBar >= 0) {
            Row(
                modifier = Modifier.fillMaxWidth().background(HdTheme.BarBg).padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("BAR ${selectedBar + 1}", color = HdTheme.Accent, fontSize = 9.sp, fontWeight = FontWeight.Black)
                HdChip("Copy", HdTheme.Text, HdTheme.BarBg) { vm.copySelectedBar() }
                HdChip("Paste", if (copiedBar != null) HdTheme.Lime else HdTheme.MenuFill, HdTheme.BarBg) { vm.pasteToSelectedBar() }
                HdChip("Clear", HdTheme.Coral, Color.White) { vm.clearSelectedBar() }
                Spacer(modifier = Modifier.weight(1f))
                Text("✕", color = HdTheme.Dim, fontSize = 11.sp, modifier = Modifier.clickable { vm.closeBarMenu() })
            }
        }

        // Bar Ruler
        Row(modifier = Modifier.fillMaxWidth().height(20.dp).background(HdTheme.ControlFill), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.width(headerW).padding(start = 8.dp)) {
                Text("TRACKS", color = HdTheme.Dim, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
            for (b in 0..7) {
                val active = playing && b == curBar
                val sel = b == selectedBar
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight().border(0.5.dp, HdTheme.Background).clickable { vm.selectBar(b) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier.size(14.dp).clip(CircleShape)
                            .background(if (sel) HdTheme.Accent else if (active) HdTheme.Text else HdTheme.MenuFill),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${b + 1}", color = if (sel || active) HdTheme.BarBg else HdTheme.Text, fontSize = 8.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }

        // Track Rows
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                channels.forEachIndexed { idx, ch ->
                    val tr = ch.engineIndex.coerceIn(0, 3)
                    val col = colors[idx % colors.size]
                    val isSel = selectedTrack == tr
                    Row(
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                            .background(if (isSel) HdTheme.ModuleFill else HdTheme.ControlFill)
                            .border(0.5.dp, HdTheme.Background)
                            .clickable { onSelectTrack(tr) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.width(18.dp).fillMaxHeight().background(if (isSel) col else col.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (tr == 0) "▦" else if (tr == 1) "♪" else if (tr == 2) "≈" else "✦", color = if (isSel) HdTheme.BarBg else col, fontSize = 10.sp)
                        }
                        Column(modifier = Modifier.width(148.dp).padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(ch.name, color = col, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(
                                    if (solo == tr) "SOLO" else "Solo",
                                    color = if (solo == tr) HdTheme.Accent else HdTheme.Dim,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { vm.toggleSolo(tr) }
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                HdSlimBar((pans[tr] + 1f) * 0.5f, col, Modifier.width(36.dp), true) {
                                    val p = (it * 2f) - 1f
                                    when (tr) {
                                        0 -> vm.setDrumPan(p)
                                        1 -> vm.setGuitarPan(p)
                                        2 -> vm.setBassPan(p)
                                        else -> onCrashPan(p)
                                    }
                                }
                                HdSlimBar(vols[tr], col, Modifier.weight(1f), false) {
                                    when (tr) {
                                        0 -> vm.setDrumVol(it)
                                        1 -> vm.setGuitarVol(it)
                                        2 -> vm.setBassVol(it)
                                        else -> onCrashVol(it)
                                    }
                                }
                            }
                        }

                        // Real Clip Previews (reads actual notes & drumGrid!)
                        Row(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            for (bar in 0..7) {
                                val on = blocks[tr][bar]
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                        .border(0.5.dp, HdTheme.Background)
                                        .clickable { onSelectTrack(tr); vm.toggleSongBlock(tr, bar) }
                                        .background(if (on) col else Color.Transparent)
                                        .padding(horizontal = 3.dp, vertical = 2.dp)
                                ) {
                                    if (on) {
                                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                                            Text(ch.name.take(8), color = HdTheme.BarBg.copy(alpha = 0.9f), fontSize = 7.sp, fontWeight = FontWeight.Black)
                                            RealPlaylistClipPreview(
                                                trackEngineIdx = tr,
                                                notes = notes,
                                                drumGrid = drumGrid,
                                                modifier = Modifier.fillMaxWidth().weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (playing) {
                Canvas(modifier = Modifier.fillMaxSize().padding(start = headerW)) {
                    val x = size.width * (((curBar * 16) + curStep) / 128f).coerceIn(0f, 1f)
                    drawLine(Color.White.copy(alpha = 0.9f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
                }
            }
        }
    }
}

@Composable
private fun HdSlimBar(value: Float, color: Color, modifier: Modifier, bipolar: Boolean, onChange: (Float) -> Unit) {
    val v = value.coerceIn(0f, 1f)
    Canvas(
        modifier = modifier.height(10.dp)
            .pointerInput(Unit) { detectTapGestures { offset -> onChange((offset.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> change.consume(); onChange((change.position.x / size.width).coerceIn(0f, 1f)) } }
    ) {
        val h = 3.dp.toPx(); val y = (size.height - h) / 2f
        drawRect(HdTheme.BarBg, Offset(0f, y), Size(size.width, h))
        if (bipolar) {
            val mid = size.width / 2f; val x = size.width * v
            drawRect(color, Offset(minOf(mid, x), y), Size(kotlin.math.abs(x - mid), h))
            drawCircle(color, 3.dp.toPx(), Offset(x, size.height / 2f))
        } else {
            val w = size.width * v
            drawRect(color, Offset(0f, y), Size(w, h))
            drawCircle(Color.White, 2.5.dp.toPx(), Offset(w, size.height / 2f))
        }
    }
}

// ---------------------------------------------------------------------------
// FULL-SCREEN VERTICAL MIXER (now includes Crash strip!)
// ---------------------------------------------------------------------------
@Composable
private fun HoneydewMixerView(
    vm: DawViewModel,
    crashVol: Float,
    crashPan: Float,
    onCrashVol: (Float) -> Unit,
    onCrashPan: (Float) -> Unit
) {
    val drumV by vm.drumVol.collectAsState(); val gtrV by vm.guitarVol.collectAsState(); val bassV by vm.bassVol.collectAsState()
    val drumP by vm.drumPan.collectAsState(); val gtrP by vm.guitarPan.collectAsState(); val bassP by vm.bassPan.collectAsState()
    val solo by vm.soloTrack.collectAsState()
    val strips = listOf(
        Triple("Drums", HdTheme.Coral, 0),
        Triple("Guitar/DW", HdTheme.Magenta, 1),
        Triple("Bass", HdTheme.Cyan, 2),
        Triple("Crash", HdTheme.Yellow, 3)
    )
    val vols = listOf(drumV, gtrV, bassV, crashVol)
    val pans = listOf(drumP, gtrP, bassP, crashPan)

    Row(
        modifier = Modifier.fillMaxSize().background(HdTheme.Background).padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        strips.forEachIndexed { i, (label, col, id) ->
            Column(
                modifier = Modifier.width(66.dp).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(label, color = col, fontSize = 10.sp, fontWeight = FontWeight.Black)
                Box(modifier = Modifier.weight(1f).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    HdTallFader(vols[i], col) {
                        when (id) {
                            0 -> vm.setDrumVol(it)
                            1 -> vm.setGuitarVol(it)
                            2 -> vm.setBassVol(it)
                            else -> onCrashVol(it)
                        }
                    }
                }
                HdRingKnob(
                    label = "PAN",
                    value = (pans[i] + 1f) * 0.5f,
                    display = if (kotlin.math.abs(pans[i]) < 0.06f) "C" else "${(pans[i] * 100).toInt()}",
                    color = col,
                    sizeDp = 36
                ) {
                    val p = (it * 2f) - 1f
                    when (id) {
                        0 -> vm.setDrumPan(p)
                        1 -> vm.setGuitarPan(p)
                        2 -> vm.setBassPan(p)
                        else -> onCrashPan(p)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier.fillMaxWidth().height(20.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (solo == id) HdTheme.Accent else HdTheme.ControlFill)
                        .clickable { vm.toggleSolo(id) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (solo == id) "SOLO" else "Solo", color = if (solo == id) HdTheme.TextOnAccent else HdTheme.Dim, fontSize = 8.sp, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

@Composable
private fun HdTallFader(value: Float, color: Color, onChange: (Float) -> Unit) {
    val v = value.coerceIn(0f, 1f)
    Canvas(
        modifier = Modifier.width(30.dp).fillMaxHeight()
            .pointerInput(Unit) { detectTapGestures { o -> onChange(1f - (o.y / size.height).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) { detectVerticalDragGestures { c, _ -> c.consume(); onChange(1f - (c.position.y / size.height).coerceIn(0f, 1f)) } }
    ) {
        val cx = size.width / 2f
        val y = size.height * (1f - v)
        drawLine(HdTheme.BarBg, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        drawLine(color, Offset(cx, y), Offset(cx, size.height), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        drawRect(color, Offset(cx - 10.dp.toPx(), y - 8.dp.toPx()), Size(20.dp.toPx(), 16.dp.toPx()))
        drawLine(HdTheme.BarBg.copy(alpha = 0.65f), Offset(cx - 10.dp.toPx(), y), Offset(cx + 10.dp.toPx(), y), strokeWidth = 1.5.dp.toPx())
    }
}

// ---------------------------------------------------------------------------
// HONEYDEW PIANO ROLL (Ghost Notes + Generate Progression + Sounding Keys!)
// ---------------------------------------------------------------------------
@Composable
private fun HoneydewPianoRoll(
    vm: DawViewModel,
    curStep: Int,
    playing: Boolean,
    soundingMidis: Set<Int>
) {
    val notes by vm.notes.collectAsState()
    val stamp by vm.stamp.collectAsState()
    val noteLen by vm.noteLen.collectAsState()
    val pmMode by vm.pmDrawMode.collectAsState()

    var ghostNotes by remember { mutableStateOf(true) }
    var genIdx by remember { mutableStateOf(0) }

    Column(modifier = Modifier.fillMaxSize().background(HdTheme.Background)) {
        // Toolbar with Ghost Notes + Generate button
        Row(
            modifier = Modifier.fillMaxWidth().background(HdTheme.BarBg).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            ChordStamp.values().forEach { s ->
                HdChip(s.label, if (stamp == s) HdTheme.Yellow else HdTheme.ControlFill, if (stamp == s) HdTheme.TextOnAccent else HdTheme.Dim) {
                    vm.setStamp(s)
                }
            }
            HdChip("PM", if (pmMode) HdTheme.Coral else HdTheme.ControlFill, if (pmMode) Color.White else HdTheme.Dim) { vm.togglePmDraw() }
            HdChip("Len $noteLen", HdTheme.ControlFill, HdTheme.Text) { vm.setNoteLen(if (noteLen >= 4) 1 else noteLen + 1) }
            HdChip("Ghost", if (ghostNotes) HdTheme.Cyan else HdTheme.ControlFill, if (ghostNotes) HdTheme.TextOnAccent else HdTheme.Dim) {
                ghostNotes = !ghostNotes
            }
            HdChip("Generate", HdTheme.Accent, HdTheme.TextOnAccent) {
                vm.applyProgPreset(genIdx % PROG_PRESETS.size)
                genIdx++
            }
            Spacer(modifier = Modifier.weight(1f))
            HdChip("Clear", HdTheme.Coral, Color.White) { vm.clearRoll() }
        }

        // 25-key chromatic polyphonic grid with Ghost Notes & real-time sounding highlight
        Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            PIANO_KEYS.forEach { key ->
                val isSounding = key.midi in soundingMidis
                val keyBg = when {
                    isSounding -> HdTheme.Accent
                    key.isBlack -> Color(0xFF1F2429)
                    else -> HdTheme.Text
                }
                val keyFg = when {
                    isSounding -> HdTheme.TextOnAccent
                    key.isBlack -> HdTheme.Dim
                    else -> HdTheme.BarBg
                }
                Row(
                    modifier = Modifier.fillMaxWidth().height(20.dp).border(0.3.dp, HdTheme.BarBg),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.width(34.dp).fillMaxHeight().background(keyBg).clickable { vm.previewKey(key.midi) },
                        contentAlignment = Alignment.Center
                    ) { Text(key.name, color = keyFg, fontSize = 7.sp, fontWeight = FontWeight.Black) }

                    Row(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        for (s in 0..15) {
                            val note = notes.firstOrNull { it.midi == key.midi && s >= it.step && s < it.step + it.length }
                            val isHead = note != null && s == note.step
                            // Ghost note reference: octave below/above or fifth of another active note on the same step
                            val isGhost = ghostNotes && note == null && notes.any {
                                s >= it.step && s < it.step + it.length && (it.midi + 12 == key.midi || it.midi - 12 == key.midi)
                            }
                            val ph = playing && s == curStep
                            val cellBg = when {
                                isHead -> if (note?.palmMute == true) HdTheme.Coral else HdTheme.Yellow
                                note != null -> HdTheme.MenuFill
                                isGhost -> HdTheme.Cyan.copy(alpha = 0.22f)
                                ph -> HdTheme.Accent.copy(alpha = 0.16f)
                                s % 4 == 0 -> HdTheme.ControlFill
                                else -> HdTheme.Background
                            }
                            Box(
                                modifier = Modifier.weight(1f).fillMaxHeight().background(cellBg)
                                    .border(0.3.dp, HdTheme.BarBg)
                                    .clickable { vm.tapRollCell(s, key.midi) }
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// DRUMS VIEW (Coral Grid + Bottom Pads)
// ---------------------------------------------------------------------------
@Composable
private fun HoneydewDrumsView(vm: DawViewModel, curStep: Int, playing: Boolean) {
    val grid by vm.drumGrid.collectAsState()
    val preset by vm.drumPreset.collectAsState()
    val chNames = listOf("Kick", "Snare", "Hat", "Crash")

    Column(modifier = Modifier.fillMaxSize().background(HdTheme.Background).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("Pop Punk 1", "Half-Time", "Double-Time").forEachIndexed { id, label ->
                HdChip(label, if (preset == id) HdTheme.Coral else HdTheme.ControlFill, if (preset == id) HdTheme.BarBg else HdTheme.Text) {
                    vm.selectPreset(id)
                }
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            chNames.forEachIndexed { ch, label ->
                Row(modifier = Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(
                        modifier = Modifier.width(56.dp).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(HdTheme.Coral),
                        contentAlignment = Alignment.Center
                    ) { Text(label, color = HdTheme.BarBg, fontSize = 10.sp, fontWeight = FontWeight.Black) }
                    for (s in 0..15) {
                        val on = grid[ch][s]
                        val ph = playing && s == curStep
                        Box(
                            modifier = Modifier.weight(1f).fillMaxHeight()
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (on) HdTheme.Coral else if (ph) Color.White.copy(alpha = 0.25f) else if (s % 4 == 0) HdTheme.ModuleFill else HdTheme.ControlFill)
                                .border(if (ph) 1.dp else 0.3.dp, if (ph) Color.White else HdTheme.BarBg, RoundedCornerShape(2.dp))
                                .clickable { vm.toggleDrumStep(ch, s) }
                        )
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth().height(44.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            chNames.forEachIndexed { ch, label ->
                Box(
                    modifier = Modifier.width(96.dp).fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(HdTheme.Coral)
                        .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                        .clickable { vm.toggleDrumStep(ch, curStep) },
                    contentAlignment = Alignment.Center
                ) { Text(label.uppercase(), color = HdTheme.BarBg, fontSize = 10.sp, fontWeight = FontWeight.Black) }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// RIGHT RACK (Color-Synced with Selected Track + Ring Knobs)
// ---------------------------------------------------------------------------
@Composable
private fun HoneydewRightRack(vm: DawViewModel, accent: Color, selectedTrack: Int, onClose: () -> Unit) {
    val sTab by vm.samplerTab.collectAsState()
    val sPitch by vm.sPitch.collectAsState(); val sFine by vm.sFine.collectAsState()
    val sAtk by vm.sAttack.collectAsState(); val sDec by vm.sDecay.collectAsState()
    val sSus by vm.sSustain.collectAsState(); val sRel by vm.sRelease.collectAsState()
    val sCut by vm.sCutoff.collectAsState(); val sRes by vm.sReso.collectAsState()
    val rev by vm.sReverse.collectAsState(); val loop by vm.sLoop.collectAsState(); val mono by vm.sMono.collectAsState()
    val drive by vm.guitarDrive.collectAsState(); val tone by vm.guitarTone.collectAsState(); val reverb by vm.reverbMix.collectAsState()
    val eqL by vm.eqLow.collectAsState(); val eqM by vm.eqMid.collectAsState(); val eqH by vm.eqHigh.collectAsState()
    val gate by vm.gateOn.collectAsState(); val boost by vm.bassBoostOn.collectAsState()
    val delay by vm.delayOn.collectAsState(); val chorus by vm.chorusOn.collectAsState()
    val clip by vm.softClipOn.collectAsState(); val lim by vm.limiterOn.collectAsState()

    val title = listOf("Drums", "Guitar / DW", "Bass", "Crash")[selectedTrack.coerceIn(0, 3)]

    Column(modifier = Modifier.width(248.dp).fillMaxHeight().background(HdTheme.ControlFill).border(0.5.dp, HdTheme.BarBg)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(24.dp).background(accent).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, color = HdTheme.BarBg, fontSize = 10.sp, fontWeight = FontWeight.Black)
            Text("✕", color = HdTheme.BarBg, fontSize = 11.sp, fontWeight = FontWeight.Black, modifier = Modifier.clickable { onClose() })
        }

        Row(modifier = Modifier.fillMaxWidth().background(HdTheme.BarBg).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SamplerTab.values().forEach { t ->
                HdChip(t.name, if (sTab == t) accent else HdTheme.ModuleFill, if (sTab == t) HdTheme.BarBg else HdTheme.Dim) { vm.setSamplerTab(t) }
            }
        }

        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (sTab) {
                SamplerTab.SAMPLE -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        HdRingKnob("Pitch", (sPitch + 12f) / 24f, "${sPitch.toInt()}", accent, 44) { vm.setSPitch((it * 24f) - 12f) }
                        HdRingKnob("Fine", (sFine + 100f) / 200f, "${sFine.toInt()}", accent, 44) { vm.setSFine((it * 200f) - 100f) }
                        HdRingKnob("Cut", sCut, "${(sCut * 100).toInt()}%", accent, 44) { vm.setSCutoff(it) }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        HdVerticalBar("Atk", (sAtk / 0.4f).coerceIn(0f, 1f), accent) { vm.setSAttack(it * 0.4f) }
                        HdVerticalBar("Dec", sDec.coerceIn(0f, 1f), accent) { vm.setSDecay(it) }
                        HdVerticalBar("Sus", sSus.coerceIn(0f, 1f), accent) { vm.setSSustain(it) }
                        HdVerticalBar("Rel", sRel.coerceIn(0f, 1f), accent) { vm.setSRelease(it) }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        HdChip("Rev", if (rev) accent else HdTheme.ModuleFill, if (rev) HdTheme.BarBg else HdTheme.Dim) { vm.toggleSReverse() }
                        HdChip("Loop", if (loop) accent else HdTheme.ModuleFill, if (loop) HdTheme.BarBg else HdTheme.Dim) { vm.toggleSLoop() }
                        HdChip("Mono", if (mono) accent else HdTheme.ModuleFill, if (mono) HdTheme.BarBg else HdTheme.Dim) { vm.toggleSMono() }
                    }
                }
                SamplerTab.FILTER -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        HdRingKnob("Cutoff", sCut, "${(sCut * 100).toInt()}%", accent, 54) { vm.setSCutoff(it) }
                        HdRingKnob("Reso", sRes, "${(sRes * 100).toInt()}%", accent, 54) { vm.setSReso(it) }
                    }
                }
                SamplerTab.FX -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        HdRingKnob("Drive", drive, "${(drive * 100).toInt()}", accent, 44) { vm.setGuitarDrive(it) }
                        HdRingKnob("Tone", tone, "${(tone * 100).toInt()}", accent, 44) { vm.setGuitarTone(it) }
                        HdRingKnob("Rev", reverb, "${(reverb * 100).toInt()}", accent, 44) { vm.setReverbMix(it) }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        HdRingKnob("Low", eqL, "${(eqL * 100).toInt()}", accent, 44) { vm.setEqLow(it) }
                        HdRingKnob("Mid", eqM, "${(eqM * 100).toInt()}", accent, 44) { vm.setEqMid(it) }
                        HdRingKnob("High", eqH, "${(eqH * 100).toInt()}", accent, 44) { vm.setEqHigh(it) }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        HdChip("Gate", if (gate) accent else HdTheme.ModuleFill, if (gate) HdTheme.BarBg else HdTheme.Dim) { vm.toggleGate() }
                        HdChip("Bass+", if (boost) accent else HdTheme.ModuleFill, if (boost) HdTheme.BarBg else HdTheme.Dim) { vm.toggleBassBoost() }
                        HdChip("Dly", if (delay) accent else HdTheme.ModuleFill, if (delay) HdTheme.BarBg else HdTheme.Dim) { vm.toggleDelay() }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        HdChip("Chr", if (chorus) accent else HdTheme.ModuleFill, if (chorus) HdTheme.BarBg else HdTheme.Dim) { vm.toggleChorus() }
                        HdChip("Clip", if (clip) accent else HdTheme.ModuleFill, if (clip) HdTheme.BarBg else HdTheme.Dim) { vm.toggleSoftClip() }
                        HdChip("Lim", if (lim) accent else HdTheme.ModuleFill, if (lim) HdTheme.BarBg else HdTheme.Dim) { vm.toggleLimiter() }
                    }
                }
            }
        }
    }
}

@Composable
private fun HdRingKnob(label: String, value: Float, display: String, color: Color, sizeDp: Int = 44, onChange: (Float) -> Unit) {
    val v = value.coerceIn(0f, 1f)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, color = HdTheme.Dim, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        Box(
            modifier = Modifier.size(sizeDp.dp)
                .pointerInput(Unit) { detectVerticalDragGestures { c, drag -> c.consume(); onChange((v - drag / 140f).coerceIn(0f, 1f)) } },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                drawArc(HdTheme.BarBg, 135f, 270f, false, style = stroke)
                drawArc(color, 135f, 270f * v, false, style = stroke)
                val rad = (135f + 270f * v) * PI.toFloat() / 180f
                val r = (size.minDimension / 2f) - 2.dp.toPx()
                drawCircle(Color.White, 2.dp.toPx(), Offset(size.width / 2f + cos(rad) * r, size.height / 2f + sin(rad) * r))
            }
            Text(display, color = HdTheme.Text, fontSize = 8.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun HdVerticalBar(label: String, value: Float, color: Color, onChange: (Float) -> Unit) {
    val v = value.coerceIn(0f, 1f)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            modifier = Modifier.width(20.dp).height(64.dp)
                .pointerInput(Unit) { detectTapGestures { o -> onChange(1f - (o.y / size.height).coerceIn(0f, 1f)) } }
                .pointerInput(Unit) { detectVerticalDragGestures { c, _ -> c.consume(); onChange(1f - (c.position.y / size.height).coerceIn(0f, 1f)) } }
        ) {
            val cx = size.width / 2f
            val y = size.height * (1f - v)
            drawLine(HdTheme.BarBg, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
            drawLine(color, Offset(cx, y), Offset(cx, size.height), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(Color.White, 4.dp.toPx(), Offset(cx, y))
        }
        Text(label, color = HdTheme.Dim, fontSize = 8.sp, fontWeight = FontWeight.Bold)
    }
}

// ---------------------------------------------------------------------------
// RIGHT DRAWER (SONGS | EXPORT + MIDI | SETTINGS)
// ---------------------------------------------------------------------------
@Composable
private fun HoneydewRightDrawer(
    vm: DawViewModel,
    menuTab: RightMenuTab,
    onTabChange: (RightMenuTab) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val name by vm.projectName.collectAsState()
    val list by vm.projectList.collectAsState()
    val status by vm.projectStatus.collectAsState()
    val lowLat by vm.lowLatency.collectAsState()
    val isExp by vm.isExporting.collectAsState()
    val prog by vm.exportProgress.collectAsState()
    val expStatus by vm.exportStatus.collectAsState()
    val expSr by vm.exportSampleRate.collectAsState()

    Column(
        modifier = modifier.width(248.dp).fillMaxHeight().background(HdTheme.ControlFill).border(1.dp, HdTheme.BarBg).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                RightMenuTab.values().forEach { t ->
                    HdChip(t.name, if (menuTab == t) HdTheme.Accent else HdTheme.ModuleFill, if (menuTab == t) HdTheme.TextOnAccent else HdTheme.Dim) { onTabChange(t) }
                }
            }
            Text("✕", color = HdTheme.Text, fontSize = 12.sp, modifier = Modifier.clickable { onClose() })
        }

        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (menuTab) {
                RightMenuTab.SONGS -> {
                    OutlinedTextField(value = name, onValueChange = { vm.setProjectName(it) }, singleLine = true, modifier = Modifier.fillMaxWidth(), textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = HdTheme.Text))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HdChip("Save", HdTheme.Lime, HdTheme.BarBg) { vm.saveProject(context) }
                        HdChip("New", HdTheme.Cyan, HdTheme.BarBg) { vm.newProject() }
                    }
                    if (status.isNotEmpty()) Text(status, color = HdTheme.Yellow, fontSize = 8.sp)
                    list.forEach { p ->
                        Row(modifier = Modifier.fillMaxWidth().background(HdTheme.ModuleFill, RoundedCornerShape(4.dp)).padding(6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(p, color = HdTheme.Text, fontSize = 10.sp, modifier = Modifier.weight(1f).clickable { vm.loadProject(context, p) })
                            Text("Del", color = HdTheme.Coral, fontSize = 9.sp, modifier = Modifier.clickable { vm.deleteProject(context, p) })
                        }
                    }
                }
                RightMenuTab.EXPORT -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HdChip("44.1 kHz", if (expSr == 44100) HdTheme.Accent else HdTheme.ModuleFill, if (expSr == 44100) HdTheme.BarBg else HdTheme.Text) { vm.setExportSampleRate(44100) }
                        HdChip("48 kHz", if (expSr == 48000) HdTheme.Accent else HdTheme.ModuleFill, if (expSr == 48000) HdTheme.BarBg else HdTheme.Text) { vm.setExportSampleRate(48000) }
                    }
                    if (isExp) {
                        LinearProgressIndicator(progress = prog / 100f, modifier = Modifier.fillMaxWidth(), color = HdTheme.Lime)
                        HdChip("Cancel ($prog%)", HdTheme.Coral, Color.White) { vm.cancelExport() }
                    } else {
                        HdChip("Export .WAV", HdTheme.Accent, HdTheme.TextOnAccent) { vm.exportSongWav(context) }
                    }
                    if (expStatus.isNotEmpty()) Text(expStatus, color = HdTheme.Text, fontSize = 8.sp)

                    HoneydewMidiSection(vm)
                }
                RightMenuTab.SETTINGS -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HdChip("Stable", if (!lowLat) HdTheme.Lime else HdTheme.ModuleFill, if (!lowLat) HdTheme.BarBg else HdTheme.Text) { vm.setLowLatency(false) }
                        HdChip("Low Latency", if (lowLat) HdTheme.Coral else HdTheme.ModuleFill, if (lowLat) Color.White else HdTheme.Text) { vm.setLowLatency(true) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// FILES VIEW (WAV Loader + MIDI Import/Export)
// ---------------------------------------------------------------------------
@Composable
private fun HoneydewFilesView(vm: DawViewModel) {
    val context = LocalContext.current
    val files by vm.myFiles.collectAsState()
    val status by vm.fileStatus.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importWavUri(context, uri)
    }

    Column(modifier = Modifier.fillMaxSize().background(HdTheme.Background).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            HdChip("Import .WAV", HdTheme.Cyan, HdTheme.BarBg) { picker.launch(arrayOf("audio/wav", "audio/x-wav", "audio/*")) }
            HdChip("Refresh", HdTheme.ModuleFill, HdTheme.Text) { vm.refreshMyFiles(context) }
            if (status.isNotEmpty()) Text(status, color = HdTheme.Yellow, fontSize = 9.sp)
        }

        HoneydewMidiSection(vm)

        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            files.forEach { item ->
                Row(modifier = Modifier.fillMaxWidth().background(HdTheme.ControlFill, RoundedCornerShape(4.dp)).padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${item.name} (${item.sizeKb}KB)", color = HdTheme.Text, fontSize = 10.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        HdChip("DW", HdTheme.Magenta, HdTheme.BarBg) { vm.loadSamplerWav(item) }
                        listOf("K", "S", "H", "C").forEachIndexed { ch, l ->
                            HdChip(l, HdTheme.Coral, HdTheme.BarBg) { vm.assignSampleToDrum(ch, item) }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// BOTTOM PIANO KEYBOARD (with real-time sounding key glow!)
// ---------------------------------------------------------------------------
@Composable
private fun HoneydewBottomKeyboard(vm: DawViewModel, soundingMidis: Set<Int>) {
    Row(modifier = Modifier.fillMaxWidth().height(54.dp).background(HdTheme.BarBg).horizontalScroll(rememberScrollState())) {
        PIANO_KEYS.reversed().forEach { k ->
            val sounding = k.midi in soundingMidis
            Box(
                modifier = Modifier.width(34.dp).fillMaxHeight()
                    .background(if (sounding) HdTheme.Accent else if (k.isBlack) HdTheme.Background else HdTheme.Text)
                    .border(0.5.dp, HdTheme.BarBg)
                    .clickable { vm.previewKey(k.midi) },
                contentAlignment = Alignment.BottomCenter
            ) {
                Text(k.name, color = if (sounding) HdTheme.TextOnAccent else if (k.isBlack) HdTheme.Dim else HdTheme.BarBg, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// + ADD CHANNEL / SYNTH MENU (exact 3-column Honeydew add_channel_menu.rs!)
// ---------------------------------------------------------------------------
@Composable
private fun AddChannelDialog(vm: DawViewModel) {
    Dialog(onDismissRequest = { vm.toggleAddChannel() }) {
        Column(modifier = Modifier.fillMaxWidth().background(HdTheme.ControlFill, RoundedCornerShape(8.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Add Channel / Synth", color = HdTheme.Text, fontSize = 12.sp, fontWeight = FontWeight.Black)
                Text("✕", color = HdTheme.Dim, modifier = Modifier.clickable { vm.toggleAddChannel() })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Channel:", color = HdTheme.Accent, fontSize = 9.sp, fontWeight = FontWeight.Black)
                    listOf("Drums", "Instrument", "Audio Clip", "Effect Track (AUX)", "Audio Record", "Rack").forEach { item ->
                        Text(item, color = HdTheme.Text, fontSize = 10.sp, modifier = Modifier.fillMaxWidth().background(HdTheme.ModuleFill, RoundedCornerShape(3.dp)).clickable { vm.addChannelOrSynth(item, item); vm.toggleAddChannel() }.padding(6.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Synth:", color = HdTheme.Accent, fontSize = 9.sp, fontWeight = FontWeight.Black)
                    listOf("MiniSynth", "DW Sampler", "GMSynth", "Transistor Bass", "SuperSaw", "Slicer", "3x Osc", "SoundFont Player").forEach { item ->
                        Text(item, color = HdTheme.Text, fontSize = 10.sp, modifier = Modifier.fillMaxWidth().background(HdTheme.ModuleFill, RoundedCornerShape(3.dp)).clickable { vm.addChannelOrSynth(item, item); vm.toggleAddChannel() }.padding(6.dp))
                    }
                }
            }
        }
    }
}
