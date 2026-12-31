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

private val BgDark     = Color(0xFF141619)
private val PanelDark  = Color(0xFF1E2228)
private val PanelEdge  = Color(0xFF2D333B)
private val RowBg      = Color(0xFF1A1E24)
private val FlYellow   = Color(0xFFFBBF24) // exact FL Studio Mobile note head color!
private val FlTail     = Color(0xFF525866) // exact FL Studio Mobile sustain tail!
private val AccentCyan = Color(0xFF22D3EE)
private val AccentPink = Color(0xFFE91E63)
private val AccentLime = Color(0xFF84CC16)
private val AccentAmb  = Color(0xFFF59E0B)
private val AccentPurp = Color(0xFFC084FC)
private val TextMain   = Color(0xFFF1F5F9)
private val TextDim    = Color(0xFF94A3B8)

@Composable
fun DawScreen(vm: DawViewModel) {
    val context = LocalContext.current
    val tab by vm.tab.collectAsState()
    val showFx by vm.showFx.collectAsState()
    val showSettings by vm.showSettings.collectAsState()
    val playing by vm.isPlaying.collectAsState()
    val bpm by vm.bpm.collectAsState()
    val curStep by vm.curStep.collectAsState()
    val curBar by vm.curBar.collectAsState()
    val ramMb by vm.ramMb.collectAsState()
    val audioOk by vm.audioOk.collectAsState()
    val sr by vm.sampleRate.collectAsState()
    val lowLatency by vm.lowLatency.collectAsState()
    val previewOn by vm.previewOn.collectAsState()
    var showKeys by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) { vm.refreshMyFiles(context) }

    Column(modifier = Modifier.fillMaxSize().background(BgDark)) {
        // 1. TOP TOOLBAR
        Row(
            modifier = Modifier.fillMaxWidth().background(PanelDark).padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("PopPunk", color = AccentCyan, fontWeight = FontWeight.Black, fontSize = 13.sp)
                TopTabChip("TIMELINE", tab == DawTab.TRACKS, AccentPink) { vm.setTab(DawTab.TRACKS) }
                TopTabChip("PIANO ROLL", tab == DawTab.PIANO_ROLL, FlYellow) { vm.setTab(DawTab.PIANO_ROLL) }
                TopTabChip("DRUMS", tab == DawTab.DRUMS, AccentCyan) { vm.setTab(DawTab.DRUMS) }
                TopTabChip("FILES", tab == DawTab.FILES, AccentAmb) { vm.refreshMyFiles(context); vm.setTab(DawTab.FILES) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(if (audioOk) Color(0xFF4ADE80) else Color(0xFFEF4444)))
                Text("${sr / 1000}k ${if (lowLatency) "LL" else "STB"}", color = TextDim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text("B${curBar + 1}.${(curStep / 4) + 1}", color = TextMain, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                SmallBtn("SET / EXP", PanelEdge, AccentCyan) { vm.toggleSettings() }
            }
        }

        // 2. WORKSPACE + FX RACK
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                when (tab) {
                    DawTab.TRACKS     -> TimelinePanel(vm, curBar, curStep, playing)
                    DawTab.PIANO_ROLL -> PolyPianoRollPanel(vm, curBar, curStep, playing)
                    DawTab.DRUMS      -> DrumsPanel(vm, curStep, playing)
                    DawTab.FILES      -> MyFilesPanel(vm)
                }
            }
            if (showFx) FxRackPanel(vm)
        }

        // 3. BOTTOM HORIZONTAL PIANO KEYBOARD (matches FL Studio Mobile 1000153288.jpg)
        if (showKeys) BottomPianoKeyboard(vm)

        // 4. TRANSPORT BAR
        Row(
            modifier = Modifier.fillMaxWidth().background(PanelDark).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                SmallBtn("FX", if (showFx) AccentPurp else PanelEdge, Color.White) { vm.toggleFx() }
                SmallBtn("KEYS", if (showKeys) FlYellow else PanelEdge, if (showKeys) BgDark else TextMain) { showKeys = !showKeys }
                SmallBtn("Prev", if (previewOn) AccentCyan else PanelEdge, if (previewOn) BgDark else TextMain) { vm.togglePreview() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                SmallBtn("|<", PanelEdge, TextMain) { vm.rewind() }
                Box(
                    modifier = Modifier.size(32.dp).clip(CircleShape)
                        .background(if (playing) AccentPink else TextMain)
                        .clickable { vm.togglePlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (playing) "■" else "▶", color = if (playing) Color.White else BgDark, fontWeight = FontWeight.Black, fontSize = 13.sp)
                }
                SmallBtn("-", PanelEdge, TextMain) { vm.changeBpm(-5f) }
                Text("${bpm.toInt()} BPM", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                SmallBtn("+", PanelEdge, TextMain) { vm.changeBpm(5f) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                SmallBtn("Undo", PanelEdge, TextMain) { vm.undo() }
                Text("RAM ${ramMb}MB", color = Color(0xFF4ADE80), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showSettings) SettingsExportDialog(vm)
}

@Composable
private fun PolyPianoRollPanel(vm: DawViewModel, curBar: Int, curStep: Int, playing: Boolean) {
    val notes by vm.notes.collectAsState()
    val stamp by vm.stamp.collectAsState()
    val noteLen by vm.noteLen.collectAsState()
    val pmMode by vm.pmDrawMode.collectAsState()
    val activeCol = ((curBar % 4) * 8) + (curStep / 2)

    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState(initial = 180)
    val cellW = 36.dp
    val rowH = 22.dp
    val keyW = 42.dp

    // Lookup map: (step, midi) -> PolyNote
    val noteMap = remember(notes) { notes.associateBy { it.step to it.midi } }
    // Coverage map for FL-style gray sustain tails
    val tailSet = remember(notes) {
        buildSet {
            notes.forEach { n ->
                for (k in 1 until n.length) {
                    if (n.step + k < 32) add((n.step + k) to n.midi)
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(BgDark)) {
        // Compact FL Toolbar: Stamp Chord + Sustain Length + Presets
        Row(
            modifier = Modifier.fillMaxWidth().background(Color(0xFF1B1F25))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Stamp:", color = TextDim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            ChordStamp.entries.forEach { st ->
                SmallBtn(st.label, if (stamp == st) FlYellow else PanelEdge, if (stamp == st) BgDark else TextMain) { vm.setStamp(st) }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text("Len:", color = TextDim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            listOf(1, 2, 4).forEach { l ->
                SmallBtn("${l}x", if (noteLen == l) AccentCyan else PanelEdge, if (noteLen == l) BgDark else TextMain) { vm.setNoteLen(l) }
            }
            Spacer(modifier = Modifier.width(6.dp))
            SmallBtn(if (pmMode) "PM" else "OPEN", if (pmMode) AccentAmb else AccentLime, BgDark) { vm.togglePmDraw() }
            Spacer(modifier = Modifier.width(6.dp))
            PROG_PRESETS.forEachIndexed { idx, (name, _) ->
                SmallBtn(name, PanelEdge, TextMain) { vm.applyProgPreset(idx) }
            }
            SmallBtn("Clear", Color(0xFF7F1D1D), Color.White) { vm.clearRoll() }
        }

        // Bar ruler header (1 .. 4) — synced with horizontal scroll
        Row(modifier = Modifier.fillMaxWidth().height(20.dp).background(Color(0xFF181C21))) {
            Box(modifier = Modifier.width(keyW).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Text("BAR", color = TextDim, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
            Row(modifier = Modifier.weight(1f).horizontalScroll(hScroll)) {
                for (b in 0..3) {
                    Row(modifier = Modifier.width(cellW * 8).fillMaxHeight().border(0.5.dp, Color(0xFF334155))) {
                        Box(
                            modifier = Modifier.padding(start = 3.dp, top = 2.dp).size(15.dp).clip(CircleShape).background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${b + 1}", color = BgDark, fontSize = 9.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

        // Scrollable Polyphonic Piano Roll Grid with left piano keys
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Left vertical piano keys
            Column(modifier = Modifier.width(keyW).verticalScroll(vScroll)) {
                PIANO_KEYS.forEach { key ->
                    Box(
                        modifier = Modifier.fillMaxWidth().height(rowH)
                            .background(if (key.isBlack) Color(0xFF1B1F24) else Color(0xFFF1F5F9))
                            .border(0.5.dp, Color(0xFF0F1115))
                            .clickable { vm.previewKey(key.midi) },
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Text(
                            key.name,
                            color = if (key.isBlack) TextDim else Color(0xFF111827),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(end = 3.dp)
                        )
                    }
                }
            }

            // Right polyphonic note grid (stacked vertically + FL-style yellow head & gray sustain tail!)
            Box(modifier = Modifier.weight(1f).horizontalScroll(hScroll).verticalScroll(vScroll)) {
                Column {
                    PIANO_KEYS.forEach { key ->
                        Row(modifier = Modifier.height(rowH)) {
                            for (s in 0 until 32) {
                                val headNote = noteMap[s to key.midi]
                                val isTail = (s to key.midi) in tailSet
                                val isPlayhead = playing && s == activeCol
                                val isBarLine = (s % 8 == 0)
                                val bg = when {
                                    isPlayhead -> Color(0xFF334155)
                                    key.isBlack -> Color(0xFF16191E)
                                    else -> Color(0xFF1E2228)
                                }
                                Box(
                                    modifier = Modifier.width(cellW).fillMaxHeight()
                                        .background(bg)
                                        .border(0.5.dp, if (isBarLine) Color(0xFF475569) else Color(0xFF252A31))
                                        .clickable { vm.tapRollCell(s, key.midi) }
                                ) {
                                    if (isTail) {
                                        Box(
                                            modifier = Modifier.fillMaxSize()
                                                .padding(vertical = 3.dp)
                                                .background(FlTail)
                                        )
                                    }
                                    if (headNote != null) {
                                        Box(
                                            modifier = Modifier.fillMaxSize()
                                                .padding(vertical = 2.dp, horizontal = 1.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(if (headNote.palmMute) AccentAmb else FlYellow)
                                        ) {
                                            if (headNote.palmMute) {
                                                Text("M", color = BgDark, fontSize = 7.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.Center))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // Live moving white vertical playhead over Piano Roll
                if (playing) {
                    Canvas(modifier = Modifier.width(cellW * 32).height(rowH * PIANO_KEYS.size)) {
                        val x = size.width * (activeCol / 32f)
                        drawLine(Color.White.copy(alpha = 0.85f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.5f)
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomPianoKeyboard(vm: DawViewModel) {
    // Shows 16 white-ish/chromatic quick keys C3..E4 across the bottom like FL Studio Mobile
    val keys = remember { PIANO_KEYS.reversed().take(17) }
    Row(
        modifier = Modifier.fillMaxWidth().height(42.dp).background(Color(0xFF0C0E11)).padding(horizontal = 2.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        keys.forEach { key ->
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight()
                    .clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp))
                    .background(if (key.isBlack) Color(0xFF1F242B) else Color(0xFFF3F4F6))
                    .clickable { vm.previewKey(key.midi) },
                contentAlignment = Alignment.BottomCenter
            ) {
                Text(
                    key.name,
                    color = if (key.isBlack) TextDim else Color(0xFF111827),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun TimelinePanel(vm: DawViewModel, curBar: Int, curStep: Int, playing: Boolean) {
    val blocks by vm.songBlocks.collectAsState()
    val solo by vm.soloTrack.collectAsState()
    val drumV by vm.drumVol.collectAsState()
    val gtrV by vm.guitarVol.collectAsState()
    val bassV by vm.bassVol.collectAsState()
    val drumP by vm.drumPan.collectAsState()
    val gtrP by vm.guitarPan.collectAsState()
    val bassP by vm.bassPan.collectAsState()
    val selectedBar by vm.selectedBar.collectAsState()
    val copiedBar by vm.copiedBar.collectAsState()

    val names = listOf("Drums", "Guitar", "Bass", "Crash")
    val colors = listOf(AccentCyan, FlYellow, AccentLime, AccentAmb)
    val vols = listOf(drumV, gtrV, bassV, drumV)
    val pans = listOf(drumP, gtrP, bassP, 0f)
    val labels = listOf("1:INT", "2:V1", "3:V2", "4:PRE", "5:CH1", "6:CH2", "7:BRK", "8:OUT")

    Column(modifier = Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (selectedBar >= 0) {
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp)).background(Color(0xFF2D333B)).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("BAR ${selectedBar + 1}", color = AccentCyan, fontSize = 10.sp, fontWeight = FontWeight.Black)
                SmallBtn("Copy", PanelEdge, TextMain) { vm.copySelectedBar() }
                SmallBtn("Paste", if (copiedBar != null) AccentLime else PanelEdge, if (copiedBar != null) BgDark else TextDim) { vm.pasteToSelectedBar() }
                SmallBtn("Clear", Color(0xFF7F1D1D), Color.White) { vm.clearSelectedBar() }
                Spacer(modifier = Modifier.weight(1f))
                SmallBtn("✕", PanelEdge, TextMain) { vm.closeBarMenu() }
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            Text("TRACK / MIXER", color = TextDim, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(175.dp))
            for (b in 0..7) {
                val active = playing && b == curBar
                val sel = b == selectedBar
                Box(
                    modifier = Modifier.weight(1f).padding(horizontal = 1.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (sel) AccentAmb else if (active) AccentCyan else PanelEdge)
                        .clickable { vm.selectBar(b) }
                        .padding(vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(labels[b], color = if (active || sel) BgDark else TextDim, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                for (tr in 0..3) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(5.dp)).background(RowBg),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.width(3.dp).fillMaxHeight().background(colors[tr]))
                        Column(modifier = Modifier.width(62.dp).padding(horizontal = 5.dp)) {
                            Text(names[tr], color = colors[tr], fontWeight = FontWeight.Bold, fontSize = 10.sp)
                            if (tr < 3) {
                                Text(if (solo == tr) "SOLO" else "Solo", color = if (solo == tr) AccentAmb else TextDim, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.toggleSolo(tr) })
                            } else Text("Layer", color = TextDim, fontSize = 8.sp)
                        }
                        if (tr < 3) {
                            Column(modifier = Modifier.width(106.dp).padding(end = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ThinFlBar("Pan", (pans[tr] + 1f) * 0.5f, colors[tr], true) {
                                    val p = (it * 2f) - 1f
                                    if (tr == 0) vm.setDrumPan(p) else if (tr == 1) vm.setGuitarPan(p) else vm.setBassPan(p)
                                }
                                ThinFlBar("Vol ${(vols[tr] * 100).toInt()}", vols[tr], colors[tr], false) {
                                    if (tr == 0) vm.setDrumVol(it) else if (tr == 1) vm.setGuitarVol(it) else vm.setBassVol(it)
                                }
                            }
                        } else Spacer(modifier = Modifier.width(106.dp))

                        Row(modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 2.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (bar in 0..7) {
                                val on = blocks[tr][bar]
                                val isCur = playing && bar == curBar
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp))
                                        .background(if (on) colors[tr].copy(alpha = if (isCur) 0.92f else 0.58f) else Color(0xFF15181C))
                                        .clickable { vm.toggleSongBlock(tr, bar) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (on) Text("≡", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
            if (playing) {
                Canvas(modifier = Modifier.fillMaxSize().padding(start = 175.dp, end = 2.dp)) {
                    val progress = ((curBar * 16) + curStep) / (8f * 16f)
                    val x = size.width * progress.coerceIn(0f, 1f)
                    drawLine(Color.White.copy(alpha = 0.85f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.5f)
                }
            }
        }
    }
}

@Composable
private fun ThinFlBar(label: String, value: Float, color: Color, bipolar: Boolean, onChange: (Float) -> Unit) {
    Column {
        Text(label, color = TextDim, fontSize = 8.sp, lineHeight = 8.sp)
        Spacer(modifier = Modifier.height(2.dp))
        Canvas(
            modifier = Modifier.fillMaxWidth().height(12.dp)
                .pointerInput(Unit) { detectTapGestures { offset -> onChange((offset.x / size.width).coerceIn(0f, 1f)) } }
                .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> change.consume(); onChange((change.position.x / size.width).coerceIn(0f, 1f)) } }
        ) {
            val h = 3.dp.toPx()
            val y = (size.height - h) / 2f
            drawRect(Color(0xFF374151), Offset(0f, y), Size(size.width, h))
            if (bipolar) {
                val mid = size.width / 2f
                val x = size.width * value
                drawRect(color, Offset(minOf(mid, x), y), Size(kotlin.math.abs(x - mid), h))
                drawCircle(Color.White, 4.dp.toPx(), Offset(x, size.height / 2f))
            } else {
                val w = size.width * value
                drawRect(color, Offset(0f, y), Size(w, h))
                drawCircle(Color.White, 4.dp.toPx(), Offset(w, size.height / 2f))
            }
        }
    }
}

@Composable
private fun DrumsPanel(vm: DawViewModel, curStep: Int, playing: Boolean) {
    val grid by vm.drumGrid.collectAsState()
    val preset by vm.drumPreset.collectAsState()
    val assigned by vm.assignedDrumNames.collectAsState()
    val chNames = listOf("Kick", "Snare", "Hat", "Crash")
    val chColors = listOf(AccentCyan, AccentPink, AccentAmb, AccentLime)
    Column(modifier = Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Pop Punk", "D-Beat", "Half-Time").forEachIndexed { idx, label ->
                SmallBtn(label, if (preset == idx) AccentCyan else PanelEdge, if (preset == idx) BgDark else TextMain) { vm.selectPreset(idx) }
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (ch in 0..3) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.width(66.dp)) {
                        Text(chNames[ch], color = chColors[ch], fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        Text(assigned[ch], color = TextDim, fontSize = 8.sp, maxLines = 1)
                    }
                    Row(modifier = Modifier.weight(1f).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (s in 0..15) {
                            val on = grid[ch][s]
                            val head = playing && s == curStep
                            Box(modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(if (on) chColors[ch] else if (head) Color(0xFF475569) else PanelDark).clickable { vm.toggleDrumStep(ch, s) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MyFilesPanel(vm: DawViewModel) {
    val context = LocalContext.current
    val files by vm.myFiles.collectAsState()
    val assigned by vm.assignedDrumNames.collectAsState()
    val status by vm.fileStatus.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.importWavUri(context, uri) }

    Column(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("MY FILES (.WAV SAMPLE BROWSER)", color = AccentAmb, fontWeight = FontWeight.Black, fontSize = 11.sp)
                if (status.isNotEmpty()) Text(status, color = AccentLime, fontSize = 9.sp)
            }
            SmallBtn("+ Import .WAV", AccentAmb, BgDark) { picker.launch(arrayOf("audio/wav", "audio/x-wav", "audio/*")) }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Kick", "Snare", "Hat", "Crash").forEachIndexed { ch, label ->
                Row(modifier = Modifier.weight(1f).clip(RoundedCornerShape(4.dp)).background(PanelDark).padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(label, color = AccentCyan, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text(assigned[ch], color = TextDim, fontSize = 8.sp, maxLines = 1)
                    }
                    if (assigned[ch] != "Built-in") Text("✕", color = AccentPink, fontSize = 10.sp, modifier = Modifier.clickable { vm.resetDrumSample(ch) })
                }
            }
        }
        Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (files.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    Text("Belum ada file .WAV. Tap '+ Import .WAV' untuk ambil sample drum dari HP kamu.", color = TextDim, fontSize = 11.sp)
                }
            } else {
                files.forEach { item ->
                    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp)).background(RowBg).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, color = TextMain, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text("${item.sizeKb} KB", color = TextDim, fontSize = 9.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            SmallBtn("KICK", PanelEdge, AccentCyan) { vm.assignSampleToDrum(0, item) }
                            SmallBtn("SNR", PanelEdge, AccentPink) { vm.assignSampleToDrum(1, item) }
                            SmallBtn("HAT", PanelEdge, AccentAmb) { vm.assignSampleToDrum(2, item) }
                            SmallBtn("CRSH", PanelEdge, AccentLime) { vm.assignSampleToDrum(3, item) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsExportDialog(vm: DawViewModel) {
    val context = LocalContext.current
    val lowLatency by vm.lowLatency.collectAsState()
    val exportSr by vm.exportSampleRate.collectAsState()
    val isExporting by vm.isExporting.collectAsState()
    val progress by vm.exportProgress.collectAsState()
    val exportStatus by vm.exportStatus.collectAsState()

    Dialog(onDismissRequest = { vm.toggleSettings() }) {
        Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(PanelDark).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("AUDIO SETTINGS & EXPORT", color = AccentCyan, fontWeight = FontWeight.Black, fontSize = 13.sp)
                SmallBtn("✕", PanelEdge, TextMain) { vm.toggleSettings() }
            }
            Text("Android Sound Mode (Honeydew-style)", color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallBtn("Stable (Default)", if (!lowLatency) AccentLime else PanelEdge, if (!lowLatency) BgDark else TextMain) { vm.setLowLatency(false) }
                SmallBtn("Low Latency", if (lowLatency) AccentAmb else PanelEdge, if (lowLatency) BgDark else TextMain) { vm.setLowLatency(true) }
            }
            HorizontalDivider(color = PanelEdge)
            Text("Export Lagu ke WAV", color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallBtn("44.1 kHz", if (exportSr == 44100) AccentCyan else PanelEdge, if (exportSr == 44100) BgDark else TextMain) { vm.setExportSampleRate(44100) }
                SmallBtn("48 kHz", if (exportSr == 48000) AccentCyan else PanelEdge, if (exportSr == 48000) BgDark else TextMain) { vm.setExportSampleRate(48000) }
            }
            if (isExporting) {
                LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), color = AccentLime, trackColor = PanelEdge)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Exporting... $progress%", color = AccentLime, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    SmallBtn("Cancel", Color(0xFF7F1D1D), Color.White) { vm.cancelExport() }
                }
            } else {
                SmallBtn("EXPORT 8-BAR SONG (.WAV)", AccentPink, Color.White) { vm.exportSongWav(context) }
            }
            if (exportStatus.isNotEmpty()) Text(exportStatus, color = TextMain, fontSize = 9.sp)
        }
    }
}

@Composable
private fun FxRackPanel(vm: DawViewModel) {
    val drive by vm.guitarDrive.collectAsState()
    val tone by vm.guitarTone.collectAsState()
    val rev by vm.reverbMix.collectAsState()
    val gateOn by vm.gateOn.collectAsState()
    val bassOn by vm.bassBoostOn.collectAsState()
    val delayOn by vm.delayOn.collectAsState()

    Column(modifier = Modifier.width(205.dp).fillMaxHeight().background(Color(0xFF1E2228)).padding(8.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("FX RACK", color = AccentPurp, fontWeight = FontWeight.Black, fontSize = 11.sp)
        Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(PanelDark).padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob("DRIVE", (drive - 1f) / 15f, AccentPink) { vm.setGuitarDrive(1f + it * 15f) }
            RotaryKnob("TONE", tone, AccentCyan) { vm.setGuitarTone(it) }
            RotaryKnob("MIX", rev / 0.6f, AccentPurp) { vm.setReverbMix(it * 0.6f) }
        }
        Text("+ Add Module", color = TextDim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        FxModuleChip("Noise Gate", gateOn, AccentCyan) { vm.toggleGate() }
        FxModuleChip("Bass Drive", bassOn, AccentLime) { vm.toggleBassBoost() }
        FxModuleChip("Slap Delay", delayOn, AccentAmb) { vm.toggleDelay() }
    }
}

@Composable
private fun RotaryKnob(label: String, value: Float, color: Color, onChange: (Float) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(modifier = Modifier.size(44.dp).pointerInput(Unit) { detectVerticalDragGestures { change, drag -> change.consume(); onChange((value - drag * 0.008f).coerceIn(0f, 1f)) } }) {
            val stroke = 4.dp.toPx(); val inset = stroke
            drawArc(Color(0xFF334155), 135f, 270f, false, Offset(inset, inset), Size(size.width - inset * 2, size.height - inset * 2), style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(color, 135f, 270f * value, false, Offset(inset, inset), Size(size.width - inset * 2, size.height - inset * 2), style = Stroke(stroke, cap = StrokeCap.Round))
            val angleRad = ((135f + 270f * value) * PI / 180.0)
            val r = size.width * 0.28f; val cx = size.width / 2f; val cy = size.height / 2f
            drawLine(Color.White, Offset(cx, cy), Offset(cx + cos(angleRad).toFloat() * r, cy + sin(angleRad).toFloat() * r), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        }
        Text("${(value * 100).toInt()}%", color = TextMain, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        Text(label, color = TextDim, fontSize = 8.sp)
    }
}

@Composable
private fun FxModuleChip(name: String, on: Boolean, color: Color, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp)).background(if (on) color.copy(alpha = 0.25f) else PanelDark).clickable { onClick() }.padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = if (on) color else TextMain, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(if (on) "ON" else "OFF", color = if (on) color else TextDim, fontSize = 9.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun TopTabChip(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Box(modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(if (selected) accent else PanelEdge).clickable { onClick() }.padding(horizontal = 8.dp, vertical = 4.dp)) {
        Text(label, color = if (selected) BgDark else TextMain, fontWeight = FontWeight.Bold, fontSize = 9.sp)
    }
}

@Composable
private fun SmallBtn(label: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(bg).clickable { onClick() }.padding(horizontal = 8.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        Text(label, color = fg, fontWeight = FontWeight.Bold, fontSize = 10.sp)
    }
}
