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

// Exact Honeydew / FL Mobile Slate Palette (from user screenshots 1000153401..1000153418)
private val HdCanvas   = Color(0xFF282D32)
private val HdBarBg    = Color(0xFF212529)
private val HdRackBg   = Color(0xFF23272C)
private val HdGridLine = Color(0xFF363C42)
private val HdTrackBg  = Color(0xFF2E3339)
private val HdText     = Color(0xFFE6EDF3)
private val HdDim      = Color(0xFF8B949E)

private val HdCoral    = Color(0xFFFF6B4A) // Drums
private val HdMagenta  = Color(0xFFE84AF0) // Guitar / DW Sampler
private val HdCyan     = Color(0xFF29D8FF) // Bass
private val HdLime     = Color(0xFF8CE632) // Keys / FX
private val HdYellow   = Color(0xFFF5D033) // Crash / Notes

private enum class RightMenuTab { SONGS, PROJECT, SETTINGS }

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

    var showMixer by remember { mutableStateOf(false) }
    var showRack by remember { mutableStateOf(false) }
    var showKeys by remember { mutableStateOf(false) }
    var showRightMenu by remember { mutableStateOf(false) }
    var menuTab by remember { mutableStateOf(RightMenuTab.SONGS) }
    var selectedTrack by remember { mutableStateOf(1) } // 0=Drums(Coral), 1=Guitar(Magenta), 2=Bass(Cyan), 3=Crash(Yellow)

    val trackColors = listOf(HdCoral, HdMagenta, HdCyan, HdYellow)
    val rackAccent = trackColors[selectedTrack.coerceIn(0, 3)]

    LaunchedEffect(Unit) {
        vm.refreshMyFiles(context)
        vm.refreshProjects(context)
        vm.setTab(DawTab.TRACKS)
    }

    Column(modifier = Modifier.fillMaxSize().background(HdCanvas)) {
        // 1. ULTRA-SLIM HONEYDEW TOP BAR (like 1000153401.jpg)
        Row(
            modifier = Modifier.fillMaxWidth().height(30.dp).background(HdBarBg).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(projectName, color = HdText, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                HdMiniNav("PLAYLIST", !showMixer && tab == DawTab.TRACKS, HdText) { showMixer = false; vm.setTab(DawTab.TRACKS) }
                HdMiniNav("PIANO", !showMixer && tab == DawTab.PIANO_ROLL, HdYellow) { showMixer = false; vm.setTab(DawTab.PIANO_ROLL) }
                HdMiniNav("DRUMS", !showMixer && tab == DawTab.DRUMS, HdCoral) { showMixer = false; vm.setTab(DawTab.DRUMS) }
                HdMiniNav("MIXER", showMixer, HdLime) { showMixer = true }
                HdMiniNav("FILES", !showMixer && tab == DawTab.FILES, HdCyan) { showMixer = false; vm.refreshMyFiles(context); vm.setTab(DawTab.FILES) }
                Box(
                    modifier = Modifier.size(18.dp).clip(CircleShape).background(HdGridLine).clickable { vm.toggleAddChannel() },
                    contentAlignment = Alignment.Center
                ) { Text("+", color = HdText, fontSize = 12.sp, fontWeight = FontWeight.Black) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(if (audioOk) Color(0xFF4ADE80) else Color(0xFFEF4444)))
                Text("${sr / 1000}k  B${curBar + 1}.${(curStep / 4) + 1}", color = HdDim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                // Honeydew circular right menu button (opens SONGS | PROJECT | SETTINGS drawer)
                Box(
                    modifier = Modifier.size(22.dp).clip(CircleShape).background(if (showRightMenu) HdText else HdGridLine)
                        .clickable {
                            vm.refreshProjects(context)
                            showRightMenu = !showRightMenu
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("≡", color = if (showRightMenu) HdBarBg else HdText, fontSize = 12.sp, fontWeight = FontWeight.Black)
                }
            }
        }

        // 2. EDGE-TO-EDGE WORKSPACE + OPTIONAL COLOR-SYNCED RIGHT RACK OR MENU DRAWER
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                when {
                    showMixer                -> HoneydewMixerView(vm)
                    tab == DawTab.TRACKS     -> HoneydewPlaylist(vm, curBar, curStep, playing, selectedTrack) { selectedTrack = it }
                    tab == DawTab.PIANO_ROLL -> HoneydewPianoRoll(vm, curBar, curStep, playing, rackAccent)
                    tab == DawTab.DRUMS      -> HoneydewDrumsView(vm, curStep, playing)
                    tab == DawTab.FILES      -> HoneydewFilesView(vm)
                }
            }
            if (showRack && !showRightMenu) {
                HoneydewRightRack(vm, rackAccent) { showRack = false }
            }
            if (showRightMenu) {
                HoneydewRightMenuDrawer(vm, menuTab, { menuTab = it }) { showRightMenu = false }
            }
        }

        // 3. ULTRA-THIN CENTERED HONEYDEW TRANSPORT BAR (exact 1000153401.jpg layout)
        Row(
            modifier = Modifier.fillMaxWidth().height(36.dp).background(HdBarBg).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                HdCircleToggle("MIX", showMixer) { showMixer = !showMixer }
                HdCircleToggle("RACK", showRack) { showRightMenu = false; showRack = !showRack }
                HdCircleToggle("KEYS", showKeys) { showKeys = !showKeys }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("|<", color = HdDim, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.rewind() }.padding(4.dp))
                Box(
                    modifier = Modifier.size(28.dp).clip(CircleShape)
                        .border(1.5.dp, if (playing) HdCoral else HdText, CircleShape)
                        .clickable { vm.togglePlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (playing) "‖" else "▶", color = if (playing) HdCoral else HdText, fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("−", color = HdDim, fontSize = 13.sp, modifier = Modifier.clickable { vm.changeBpm(-5f) }.padding(horizontal = 4.dp))
                    Text("${bpm.toInt()}", color = HdText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("BPM", color = HdDim, fontSize = 8.sp)
                    Text("+", color = HdDim, fontSize = 13.sp, modifier = Modifier.clickable { vm.changeBpm(5f) }.padding(horizontal = 4.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("UNDO", color = HdDim, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.undo() })
                Text("RAM ${ramMb}MB", color = Color(0xFF4ADE80), fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 4. OPTIONAL FULL-BLEED HONEYDEW PIANO KEYBOARD
        if (showKeys) HoneydewBottomKeys(vm)
    }

    if (showAdd) AddChannelDialog(vm)
}

// ---------------------------------------------------------------------------
// PLAYLIST (exact flat neon blocks + slim track headers from 1000153401.jpg)
// ---------------------------------------------------------------------------
@Composable
private fun HoneydewPlaylist(
    vm: DawViewModel, curBar: Int, curStep: Int, playing: Boolean,
    selectedTrack: Int, onSelectTrack: (Int) -> Unit
) {
    val blocks by vm.songBlocks.collectAsState()
    val channels by vm.channels.collectAsState()
    val solo by vm.soloTrack.collectAsState()
    val drumV by vm.drumVol.collectAsState(); val gtrV by vm.guitarVol.collectAsState(); val bassV by vm.bassVol.collectAsState()
    val drumP by vm.drumPan.collectAsState(); val gtrP by vm.guitarPan.collectAsState(); val bassP by vm.bassPan.collectAsState()
    val selectedBar by vm.selectedBar.collectAsState(); val copiedBar by vm.copiedBar.collectAsState()
    val colors = listOf(HdCoral, HdMagenta, HdCyan, HdYellow, HdLime, Color(0xFFF472B6))
    val vols = listOf(drumV, gtrV, bassV, drumV)
    val pans = listOf(drumP, gtrP, bassP, 0f)
    val headerW = 166.dp

    Column(modifier = Modifier.fillMaxSize().background(HdCanvas)) {
        if (selectedBar >= 0) {
            Row(modifier = Modifier.fillMaxWidth().background(Color(0xFF1C2024)).padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("BAR ${selectedBar + 1}", color = HdYellow, fontSize = 9.sp, fontWeight = FontWeight.Black)
                HdChip("Copy", HdText, HdBarBg) { vm.copySelectedBar() }
                HdChip("Paste", if (copiedBar != null) HdLime else HdGridLine, HdBarBg) { vm.pasteToSelectedBar() }
                HdChip("Clear", HdCoral, Color.White) { vm.clearSelectedBar() }
                Spacer(modifier = Modifier.weight(1f))
                Text("✕", color = HdDim, fontSize = 11.sp, modifier = Modifier.clickable { vm.closeBarMenu() })
            }
        }
        // Subtle numbered bar ruler (circles like Honeydew!)
        Row(modifier = Modifier.fillMaxWidth().height(20.dp).background(Color(0xFF24282D)), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.width(headerW).padding(start = 8.dp)) {
                Text("TRACKS", color = HdDim, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
            for (b in 0..7) {
                val active = playing && b == curBar
                val sel = b == selectedBar
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight().border(0.5.dp, HdGridLine).clickable { vm.selectBar(b) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier.size(14.dp).clip(CircleShape)
                            .background(if (sel) HdYellow else if (active) HdText else HdGridLine),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${b + 1}", color = if (sel || active) HdBarBg else HdText, fontSize = 8.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
        // Edge-to-edge tracks + neon blocks + white vertical playhead
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                channels.forEachIndexed { idx, ch ->
                    val tr = ch.engineIndex.coerceIn(0, 3)
                    val col = colors[idx % colors.size]
                    val isSel = selectedTrack == tr
                    Row(
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                            .background(if (isSel) Color(0xFF31373E) else HdTrackBg)
                            .border(0.5.dp, Color(0xFF212529))
                            .clickable { onSelectTrack(tr) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left colored strip icon
                        Box(modifier = Modifier.width(18.dp).fillMaxHeight().background(if (isSel) col else col.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                            Text(if (tr == 0) "▦" else if (tr == 1) "♪" else if (tr == 2) "≈" else "✦", color = if (isSel) HdBarBg else col, fontSize = 10.sp)
                        }
                        // Solo + Pan dot + thin Vol bar
                        Column(modifier = Modifier.width(148.dp).padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(ch.name, color = col, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                if (tr < 3) {
                                    Text(if (solo == tr) "SOLO" else "Solo", color = if (solo == tr) HdYellow else HdDim, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.toggleSolo(tr) })
                                }
                            }
                            if (tr < 3) {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    // Tiny pan slider
                                    HdSlimBar((pans[tr] + 1f) * 0.5f, col, Modifier.width(36.dp), true) {
                                        val p = (it * 2f) - 1f
                                        if (tr == 0) vm.setDrumPan(p) else if (tr == 1) vm.setGuitarPan(p) else vm.setBassPan(p)
                                    }
                                    // Thin neon volume bar
                                    HdSlimBar(vols[tr], col, Modifier.weight(1f), false) {
                                        if (tr == 0) vm.setDrumVol(it) else if (tr == 1) vm.setGuitarVol(it) else vm.setBassVol(it)
                                    }
                                }
                            }
                        }
                        // Neon flat playlist clips with subtle inner pattern lines
                        Row(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            for (bar in 0..7) {
                                val on = blocks[tr][bar]
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                        .border(0.5.dp, HdGridLine)
                                        .clickable { onSelectTrack(tr); vm.toggleSongBlock(tr, bar) }
                                        .background(if (on) col else Color.Transparent)
                                        .padding(horizontal = 3.dp, vertical = 3.dp)
                                ) {
                                    if (on) {
                                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                                            Text(ch.name.take(8), color = HdBarBg.copy(alpha = 0.85f), fontSize = 7.sp, fontWeight = FontWeight.Bold)
                                            // Decorative mini MIDI dashes like Honeydew playlist clips
                                            Canvas(modifier = Modifier.fillMaxWidth().height(14.dp)) {
                                                val y1 = size.height * 0.25f; val y2 = size.height * 0.72f
                                                drawLine(Color.Black.copy(alpha = 0.28f), Offset(0f, y1), Offset(size.width * 0.35f, y1), 2.dp.toPx())
                                                drawLine(Color.Black.copy(alpha = 0.28f), Offset(size.width * 0.45f, y2), Offset(size.width * 0.9f, y2), 2.dp.toPx())
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // Razor-sharp vertical white playhead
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
        drawRect(Color(0xFF1A1D21), Offset(0f, y), Size(size.width, h))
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
// FULL-SCREEN VERTICAL MIXER (exact Honeydew 1000153408.jpg layout!)
// ---------------------------------------------------------------------------
@Composable
private fun HoneydewMixerView(vm: DawViewModel) {
    val drumV by vm.drumVol.collectAsState(); val gtrV by vm.guitarVol.collectAsState(); val bassV by vm.bassVol.collectAsState()
    val drumP by vm.drumPan.collectAsState(); val gtrP by vm.guitarPan.collectAsState(); val bassP by vm.bassPan.collectAsState()
    val solo by vm.soloTrack.collectAsState()
    val strips = listOf(
        Triple("Drums", HdCoral, 0),
        Triple("Guitar / DW", HdMagenta, 1),
        Triple("Bass", HdCyan, 2)
    )
    Row(modifier = Modifier.fillMaxSize().background(HdCanvas).padding(horizontal = 24.dp, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        strips.forEach { (name, col, id) ->
            val vol = when (id) { 0 -> drumV; 1 -> gtrV; else -> bassV }
            val pan = when (id) { 0 -> drumP; 1 -> gtrP; else -> bassP }
            Column(modifier = Modifier.width(86.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, color = col, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                // Tall Honeydew vertical fader with rectangular cap
                Box(
                    modifier = Modifier.weight(1f).width(36.dp).clipToBounds()
                        .pointerInput(id) { detectTapGestures { o -> val nv = (1f - (o.y / size.height)).coerceIn(0f, 1f); if (id == 0) vm.setDrumVol(nv) else if (id == 1) vm.setGuitarVol(nv) else vm.setBassVol(nv) } }
                        .pointerInput(id) { detectVerticalDragGestures { c, _ -> c.consume(); val nv = (1f - (c.position.y / size.height)).coerceIn(0f, 1f); if (id == 0) vm.setDrumVol(nv) else if (id == 1) vm.setGuitarVol(nv) else vm.setBassVol(nv) } }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 10.dp)) {
                        val cx = size.width / 2f; val h = size.height
                        drawLine(Color(0xFF1A1E22), Offset(cx, 0f), Offset(cx, h), strokeWidth = 3.dp.toPx())
                        val y = h * (1f - vol)
                        drawLine(col, Offset(cx, h), Offset(cx, y), strokeWidth = 3.dp.toPx())
                        drawRect(col, Offset(cx - 10.dp.toPx(), y - 8.dp.toPx()), Size(20.dp.toPx(), 16.dp.toPx()))
                    }
                }
                HdRingKnob("", "${(pan * 100).toInt()}", (pan + 1f) * 0.5f, col, 36.dp) {
                    val np = (it * 2f) - 1f
                    if (id == 0) vm.setDrumPan(np) else if (id == 1) vm.setGuitarPan(np) else vm.setBassPan(np)
                }
                Text(if (solo == id) "SOLO" else "Solo", color = if (solo == id) HdYellow else HdDim, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.toggleSolo(id) })
            }
        }
    }
}

// ---------------------------------------------------------------------------
// COLOR-SYNCED RIGHT RACK (exact Honeydew ring knobs with values inside!)
// ---------------------------------------------------------------------------
@Composable
private fun HoneydewRightRack(vm: DawViewModel, accent: Color, onClose: () -> Unit) {
    val sTab by vm.samplerTab.collectAsState()
    val sName by vm.samplerName.collectAsState()
    val synthMode by vm.synthMode.collectAsState()
    val pitch by vm.sPitch.collectAsState(); val fine by vm.sFine.collectAsState()
    val atk by vm.sAttack.collectAsState(); val dec by vm.sDecay.collectAsState(); val sus by vm.sSustain.collectAsState(); val rel by vm.sRelease.collectAsState()
    val rev by vm.sReverse.collectAsState(); val loop by vm.sLoop.collectAsState(); val mono by vm.sMono.collectAsState()
    val cutoff by vm.sCutoff.collectAsState(); val reso by vm.sReso.collectAsState()
    val drive by vm.guitarDrive.collectAsState(); val tone by vm.guitarTone.collectAsState(); val rMix by vm.reverbMix.collectAsState()
    val eqL by vm.eqLow.collectAsState(); val eqM by vm.eqMid.collectAsState(); val eqH by vm.eqHigh.collectAsState()
    val gateOn by vm.gateOn.collectAsState(); val bassOn by vm.bassBoostOn.collectAsState()
    val delayOn by vm.delayOn.collectAsState(); val chorusOn by vm.chorusOn.collectAsState()
    val softClip by vm.softClipOn.collectAsState(); val limiter by vm.limiterOn.collectAsState()

    Column(modifier = Modifier.width(248.dp).fillMaxHeight().background(HdRackBg).border(0.5.dp, HdGridLine)) {
        // Solid track-colored rack header (matches 1000153401.jpg Magenta / 1000153403.jpg Lime)
        Row(modifier = Modifier.fillMaxWidth().background(accent).padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if (synthMode == 1) "3x Osc" else if (synthMode == 2) "SuperSaw" else "DW Sampler", color = HdBarBg, fontWeight = FontWeight.Black, fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(sName, color = HdBarBg, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.setTab(DawTab.FILES) })
                Text("✕", color = HdBarBg, fontSize = 11.sp, fontWeight = FontWeight.Black, modifier = Modifier.clickable { onClose() })
            }
        }
        // Thin underline tabs (SAMPLE | FILTER | FX)
        Row(modifier = Modifier.fillMaxWidth().background(HdBarBg).padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            HdMiniNav("SAMPLE", sTab == SamplerTab.SAMPLE, accent) { vm.setSamplerTab(SamplerTab.SAMPLE) }
            HdMiniNav("FILTER", sTab == SamplerTab.FILTER, accent) { vm.setSamplerTab(SamplerTab.FILTER) }
            HdMiniNav("EFFECTS", sTab == SamplerTab.FX, accent) { vm.setSamplerTab(SamplerTab.FX) }
        }
        Column(modifier = Modifier.weight(1f).fillMaxWidth().padding(8.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (sTab) {
                SamplerTab.SAMPLE -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        HdRingKnob("Pitch", "${pitch.toInt()}", (pitch + 24f) / 48f, accent, 48.dp) { vm.setSPitch((it * 48f) - 24f) }
                        HdRingKnob("Fine", "${fine.toInt()}", (fine + 100f) / 200f, accent, 48.dp) { vm.setSFine((it * 200f) - 100f) }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        HdVertSlider("Attack", (atk / 1f).coerceIn(0f, 1f), accent) { vm.setSAttack(0.002f + it * 0.998f) }
                        HdVertSlider("Decay", (dec / 1.5f).coerceIn(0f, 1f), accent) { vm.setSDecay(0.01f + it * 1.49f) }
                        HdVertSlider("Sustain", sus.coerceIn(0f, 1f), accent) { vm.setSSustain(it) }
                        HdVertSlider("Release", (rel / 1.5f).coerceIn(0f, 1f), accent) { vm.setSRelease(0.01f + it * 1.49f) }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Text("Reverse", color = if (rev) accent else HdDim, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.toggleSReverse() })
                        Text("Loop", color = if (loop) accent else HdDim, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.toggleSLoop() })
                        Text("Mono", color = if (mono) accent else HdDim, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.toggleSMono() })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        HdChip("Load .WAV Sample", accent, HdBarBg) { vm.setTab(DawTab.FILES) }
                    }
                }
                SamplerTab.FILTER -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        HdRingKnob("Cutoff", "${(cutoff * 100).toInt()}", cutoff, accent, 52.dp) { vm.setSCutoff(it) }
                        HdRingKnob("Reso", "${(reso * 100).toInt()}", reso / 0.85f, accent, 52.dp) { vm.setSReso(it * 0.85f) }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        HdChip("Amp", if (synthMode == 0) accent else HdGridLine, if (synthMode == 0) HdBarBg else HdText) { vm.setSynthMode(0) }
                        HdChip("3x Osc", if (synthMode == 1) accent else HdGridLine, if (synthMode == 1) HdBarBg else HdText) { vm.setSynthMode(1) }
                        HdChip("SuperSaw", if (synthMode == 2) accent else HdGridLine, if (synthMode == 2) HdBarBg else HdText) { vm.setSynthMode(2) }
                    }
                }
                SamplerTab.FX -> {
                    Text("Distortion / Reverb", color = HdDim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        HdRingKnob("Drive", "${drive.toInt()}", (drive - 1f) / 15f, accent, 46.dp) { vm.setGuitarDrive(1f + it * 15f) }
                        HdRingKnob("Tone", "${(tone * 100).toInt()}", tone, accent, 46.dp) { vm.setGuitarTone(it) }
                        HdRingKnob("Reverb", "${(rMix * 100 / 0.6f).toInt()}", rMix / 0.6f, accent, 46.dp) { vm.setReverbMix(it * 0.6f) }
                    }
                    HorizontalDivider(color = HdGridLine)
                    Text("Equalizer", color = HdDim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        HdRingKnob("Low", "${(eqL * 50).toInt()}", eqL / 2f, accent, 46.dp) { vm.setEqLow(it * 2f) }
                        HdRingKnob("Mid", "${(eqM * 50).toInt()}", eqM / 2f, accent, 46.dp) { vm.setEqMid(it * 2f) }
                        HdRingKnob("High", "${(eqH * 50).toInt()}", eqH / 2f, accent, 46.dp) { vm.setEqHigh(it * 2f) }
                    }
                    HorizontalDivider(color = HdGridLine)
                    HdFxToggle("Chorus / Stereo", chorusOn, accent) { vm.toggleChorus() }
                    HdFxToggle("Slap Delay", delayOn, accent) { vm.toggleDelay() }
                    HdFxToggle("Noise Gate", gateOn, accent) { vm.toggleGate() }
                    HdFxToggle("Bass Drive", bassOn, accent) { vm.toggleBassBoost() }
                    HdFxToggle("Soft Clipper", softClip, accent) { vm.toggleSoftClip() }
                    HdFxToggle("Master Limiter", limiter, accent) { vm.toggleLimiter() }
                }
            }
        }
    }
}

@Composable
private fun HdRingKnob(label: String, valueText: String, value: Float, color: Color, sizeDp: androidx.compose.ui.unit.Dp, onChange: (Float) -> Unit) {
    val v = value.coerceIn(0f, 1f)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (label.isNotEmpty()) Text(label, color = HdDim, fontSize = 8.sp)
        Box(
            modifier = Modifier.size(sizeDp).pointerInput(Unit) { detectVerticalDragGestures { c, drag -> c.consume(); onChange((v - drag * 0.008f).coerceIn(0f, 1f)) } },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 3.dp.toPx(); val pad = stroke
                drawArc(Color(0xFF3A4149), 135f, 270f, false, Offset(pad, pad), Size(size.width - pad * 2, size.height - pad * 2), style = Stroke(stroke, cap = StrokeCap.Round))
                drawArc(color, 135f, 270f * v, false, Offset(pad, pad), Size(size.width - pad * 2, size.height - pad * 2), style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Text(valueText, color = HdText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun HdVertSlider(label: String, value: Float, color: Color, onChange: (Float) -> Unit) {
    val v = value.coerceIn(0f, 1f)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier.width(26.dp).height(64.dp).clipToBounds()
                .pointerInput(Unit) { detectTapGestures { o -> onChange((1f - (o.y / size.height)).coerceIn(0f, 1f)) } }
                .pointerInput(Unit) { detectVerticalDragGestures { c, _ -> c.consume(); onChange((1f - (c.position.y / size.height)).coerceIn(0f, 1f)) } }
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 6.dp)) {
                val cx = size.width / 2f; val h = size.height
                drawLine(Color(0xFF3A4149), Offset(cx, 0f), Offset(cx, h), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                val y = h * (1f - v)
                drawLine(color, Offset(cx, h), Offset(cx, y), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(color, 4.dp.toPx(), Offset(cx, y))
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(label, color = HdDim, fontSize = 8.sp)
    }
}

// ---------------------------------------------------------------------------
// RIGHT SLIDE-OVER MENU (exact Honeydew 1000153414.jpg: SONGS | PROJECT | SETTINGS)
// ---------------------------------------------------------------------------
@Composable
private fun HoneydewRightMenuDrawer(vm: DawViewModel, tab: RightMenuTab, onTab: (RightMenuTab) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val name by vm.projectName.collectAsState(); val list by vm.projectList.collectAsState(); val status by vm.projectStatus.collectAsState()
    val lowLatency by vm.lowLatency.collectAsState(); val exportSr by vm.exportSampleRate.collectAsState()
    val isExporting by vm.isExporting.collectAsState(); val progress by vm.exportProgress.collectAsState(); val exportStatus by vm.exportStatus.collectAsState()

    Column(modifier = Modifier.width(260.dp).fillMaxHeight().background(Color(0xFF32373D)).border(0.5.dp, HdGridLine).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HdMiniNav("SONGS", tab == RightMenuTab.SONGS, HdText) { onTab(RightMenuTab.SONGS) }
                HdMiniNav("EXPORT", tab == RightMenuTab.PROJECT, HdText) { onTab(RightMenuTab.PROJECT) }
                HdMiniNav("SETTINGS", tab == RightMenuTab.SETTINGS, HdText) { onTab(RightMenuTab.SETTINGS) }
            }
            Text("✕", color = HdDim, fontSize = 12.sp, modifier = Modifier.clickable { onClose() })
        }
        HorizontalDivider(color = HdGridLine)
        when (tab) {
            RightMenuTab.SONGS -> {
                OutlinedTextField(value = name, onValueChange = { vm.setProjectName(it) }, label = { Text("Nama Song", fontSize = 9.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HdChip("New", HdText, HdBarBg) { vm.newProject() }
                    HdChip("Save", HdLime, HdBarBg) { vm.saveProject(context) }
                }
                if (status.isNotEmpty()) Text(status, color = HdYellow, fontSize = 9.sp)
                Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    list.forEach { p ->
                        Row(modifier = Modifier.fillMaxWidth().background(HdTrackBg).padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(p, color = HdText, fontSize = 10.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Load", color = HdCyan, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.loadProject(context, p) })
                                Text("Del", color = HdCoral, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.deleteProject(context, p) })
                            }
                        }
                    }
                }
            }
            RightMenuTab.PROJECT -> {
                Text("Export WAV (Background Thread)", color = HdDim, fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HdChip("44.1 kHz", if (exportSr == 44100) HdCyan else HdGridLine, if (exportSr == 44100) HdBarBg else HdText) { vm.setExportSampleRate(44100) }
                    HdChip("48 kHz", if (exportSr == 48000) HdCyan else HdGridLine, if (exportSr == 48000) HdBarBg else HdText) { vm.setExportSampleRate(48000) }
                }
                if (isExporting) {
                    LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth(), color = HdLime, trackColor = HdGridLine)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("$progress%", color = HdLime, fontSize = 10.sp)
                        HdChip("Cancel", HdCoral, Color.White) { vm.cancelExport() }
                    }
                } else HdChip("EXPORT .WAV", HdMagenta, HdBarBg) { vm.exportSongWav(context) }
                if (exportStatus.isNotEmpty()) Text(exportStatus, color = HdText, fontSize = 9.sp)
            }
            RightMenuTab.SETTINGS -> {
                Text("Android Sound Mode", color = HdDim, fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HdChip("Stable (Default)", if (!lowLatency) HdLime else HdGridLine, if (!lowLatency) HdBarBg else HdText) { vm.setLowLatency(false) }
                    HdChip("Low Latency", if (lowLatency) HdYellow else HdGridLine, if (lowLatency) HdBarBg else HdText) { vm.setLowLatency(true) }
                }
                Text("Stable = minim kresek, hemat CPU, aman rekam layar.", color = HdDim, fontSize = 9.sp)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// PIANO ROLL (exact Honeydew 1000153404.jpg: flat slate grid + neon bars)
// ---------------------------------------------------------------------------
@Composable
private fun HoneydewPianoRoll(vm: DawViewModel, curBar: Int, curStep: Int, playing: Boolean, noteColor: Color) {
    val notes by vm.notes.collectAsState(); val stamp by vm.stamp.collectAsState(); val noteLen by vm.noteLen.collectAsState(); val pmMode by vm.pmDrawMode.collectAsState()
    val activeCol = ((curBar % 4) * 8) + (curStep / 2)
    val hScroll = rememberScrollState(); val vScroll = rememberScrollState(initial = 180)
    val cellW = 34.dp; val rowH = 20.dp; val keyW = 38.dp
    val noteMap = remember(notes) { notes.associateBy { it.step to it.midi } }
    val tailSet = remember(notes) { buildSet { notes.forEach { n -> for (k in 1 until n.length) if (n.step + k < 32) add((n.step + k) to n.midi) } } }

    Column(modifier = Modifier.fillMaxSize().background(HdCanvas)) {
        Row(modifier = Modifier.fillMaxWidth().background(HdBarBg).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            ChordStamp.entries.forEach { st -> HdChip(st.label, if (stamp == st) HdYellow else HdGridLine, if (stamp == st) HdBarBg else HdText) { vm.setStamp(st) } }
            listOf(1, 2, 4).forEach { l -> HdChip("${l}x", if (noteLen == l) HdCyan else HdGridLine, if (noteLen == l) HdBarBg else HdText) { vm.setNoteLen(l) } }
            HdChip(if (pmMode) "PM" else "OPEN", if (pmMode) HdCoral else HdLime, HdBarBg) { vm.togglePmDraw() }
            PROG_PRESETS.forEachIndexed { idx, (name, _) -> HdChip(name, HdGridLine, HdText) { vm.applyProgPreset(idx) } }
            HdChip("Clear", Color(0xFF7F1D1D), Color.White) { vm.clearRoll() }
        }
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(modifier = Modifier.width(keyW).verticalScroll(vScroll)) {
                PIANO_KEYS.forEach { key ->
                    Box(modifier = Modifier.fillMaxWidth().height(rowH).background(if (key.isBlack) Color(0xFF1A1E22) else Color(0xFFE6EBF0)).border(0.5.dp, Color(0xFF111417)).clickable { vm.previewKey(key.midi) }, contentAlignment = Alignment.CenterEnd) {
                        Text(key.name, color = if (key.isBlack) HdDim else Color(0xFF1A1E22), fontSize = 7.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 3.dp))
                    }
                }
            }
            Box(modifier = Modifier.weight(1f).horizontalScroll(hScroll).verticalScroll(vScroll)) {
                Column {
                    PIANO_KEYS.forEach { key ->
                        Row(modifier = Modifier.height(rowH)) {
                            for (s in 0 until 32) {
                                val headNote = noteMap[s to key.midi]; val isTail = (s to key.midi) in tailSet
                                val bg = if (key.isBlack) Color(0xFF23272C) else HdCanvas
                                Box(modifier = Modifier.width(cellW).fillMaxHeight().background(bg).border(0.5.dp, if (s % 8 == 0) Color(0xFF4B5563) else HdGridLine).clickable { vm.tapRollCell(s, key.midi) }) {
                                    if (isTail) Box(modifier = Modifier.fillMaxSize().padding(vertical = 2.dp).background(noteColor.copy(alpha = 0.45f)))
                                    if (headNote != null) Box(modifier = Modifier.fillMaxSize().padding(vertical = 1.dp, horizontal = 1.dp).background(if (headNote.palmMute) HdCoral else HdYellow))
                                }
                            }
                        }
                    }
                }
                if (playing) Canvas(modifier = Modifier.width(cellW * 32).height(rowH * PIANO_KEYS.size)) {
                    val x = size.width * (activeCol / 32f)
                    drawLine(Color.White.copy(alpha = 0.9f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// DRUM EDITOR + PAD STRIP (exact Honeydew 1000153406.jpg coral style!)
// ---------------------------------------------------------------------------
@Composable
private fun HoneydewDrumsView(vm: DawViewModel, curStep: Int, playing: Boolean) {
    val grid by vm.drumGrid.collectAsState(); val preset by vm.drumPreset.collectAsState(); val assigned by vm.assignedDrumNames.collectAsState()
    val chNames = listOf("Kick", "Snare", "Hat", "Crash")

    Column(modifier = Modifier.fillMaxSize().background(HdCanvas)) {
        Row(modifier = Modifier.fillMaxWidth().background(HdBarBg).padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Pop Punk", "D-Beat", "Half-Time").forEachIndexed { idx, label ->
                HdChip(label, if (preset == idx) HdCoral else HdGridLine, if (preset == idx) HdBarBg else HdText) { vm.selectPreset(idx) }
            }
        }
        Column(modifier = Modifier.weight(1f).padding(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (ch in 0..3) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.width(66.dp).padding(start = 6.dp)) {
                        Text(chNames[ch], color = HdCoral, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(assigned[ch], color = HdDim, fontSize = 7.sp, maxLines = 1)
                    }
                    Row(modifier = Modifier.weight(1f).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        for (s in 0..15) {
                            val on = grid[ch][s]; val head = playing && s == curStep
                            Box(
                                modifier = Modifier.weight(1f).fillMaxHeight()
                                    .background(if (on) HdCoral else if (head) Color(0xFF475569) else Color(0xFF23272C))
                                    .border(0.5.dp, HdGridLine)
                                    .clickable { vm.toggleDrumStep(ch, s) }
                            )
                        }
                    }
                }
            }
        }
        // Bottom tactile drum pads strip like 1000153406.jpg
        Row(modifier = Modifier.fillMaxWidth().background(HdBarBg).padding(6.dp), horizontalArrangement = Arrangement.Center) {
            chNames.forEachIndexed { ch, label ->
                Box(
                    modifier = Modifier.padding(horizontal = 5.dp).width(70.dp).height(34.dp).clip(RoundedCornerShape(6.dp)).background(HdCoral),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = HdBarBg, fontSize = 10.sp, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

@Composable
private fun HoneydewFilesView(vm: DawViewModel) {
    val context = LocalContext.current; val files by vm.myFiles.collectAsState(); val assigned by vm.assignedDrumNames.collectAsState(); val status by vm.fileStatus.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.importWavUri(context, uri) }
    Column(modifier = Modifier.fillMaxSize().background(HdCanvas).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column { Text("MY SAMPLES (.WAV)", color = HdCyan, fontWeight = FontWeight.Black, fontSize = 11.sp); if (status.isNotEmpty()) Text(status, color = HdLime, fontSize = 9.sp) }
            HdChip("+ Import .WAV", HdYellow, HdBarBg) { picker.launch(arrayOf("audio/wav", "audio/x-wav", "audio/*")) }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Kick", "Snare", "Hat", "Crash").forEachIndexed { ch, label ->
                Row(modifier = Modifier.weight(1f).background(HdTrackBg).padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column { Text(label, color = HdCoral, fontSize = 9.sp, fontWeight = FontWeight.Bold); Text(assigned[ch], color = HdDim, fontSize = 7.sp, maxLines = 1) }
                    if (assigned[ch] != "Built-in") Text("✕", color = HdCoral, fontSize = 9.sp, modifier = Modifier.clickable { vm.resetDrumSample(ch) })
                }
            }
        }
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (files.isEmpty()) Text("Tap '+ Import .WAV' untuk ambil sample gitar/drum asli dari HP kamu.", color = HdDim, fontSize = 10.sp)
            else files.forEach { item ->
                Row(modifier = Modifier.fillMaxWidth().background(HdTrackBg).padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) { Text(item.name, color = HdText, fontSize = 10.sp, fontWeight = FontWeight.Bold); Text("${item.sizeKb} KB", color = HdDim, fontSize = 8.sp) }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        HdChip("DW SMP", HdMagenta, HdBarBg) { vm.loadSamplerWav(item) }
                        HdChip("KICK", HdGridLine, HdCoral) { vm.assignSampleToDrum(0, item) }
                        HdChip("SNR", HdGridLine, HdCoral) { vm.assignSampleToDrum(1, item) }
                        HdChip("HAT", HdGridLine, HdCoral) { vm.assignSampleToDrum(2, item) }
                        HdChip("CRSH", HdGridLine, HdCoral) { vm.assignSampleToDrum(3, item) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HoneydewBottomKeys(vm: DawViewModel) {
    val keys = remember { PIANO_KEYS.reversed().take(18) }
    Row(modifier = Modifier.fillMaxWidth().height(48.dp).background(Color(0xFF1A1E22)).padding(horizontal = 1.dp, vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        keys.forEach { key ->
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight()
                    .background(if (key.isBlack) Color(0xFF1E2226) else Color(0xFFDDE3E9))
                    .clickable { vm.previewKey(key.midi) },
                contentAlignment = Alignment.BottomCenter
            ) {
                Text(key.name, color = if (key.isBlack) HdDim else Color(0xFF1E2226), fontSize = 7.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 2.dp))
            }
        }
    }
}

@Composable
private fun AddChannelDialog(vm: DawViewModel) {
    Dialog(onDismissRequest = { vm.toggleAddChannel() }) {
        Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFFF3F4F6)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Add Channel / Synth", color = Color(0xFF111827), fontWeight = FontWeight.Black, fontSize = 13.sp)
                Text("✕", color = Color(0xFF111827), fontWeight = FontWeight.Black, modifier = Modifier.clickable { vm.toggleAddChannel() })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Channel:", color = Color(0xFF374151), fontWeight = FontWeight.Black, fontSize = 11.sp)
                    listOf("Drums", "Instrument", "Audio Clip", "AUX FX").forEach { item ->
                        Text(item, color = Color(0xFF1F2937), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().clickable { vm.addChannelOrSynth(item, item) }.padding(vertical = 3.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Synth:", color = Color(0xFF374151), fontWeight = FontWeight.Black, fontSize = 11.sp)
                    listOf("DW Sampler", "3x Osc", "SuperSaw", "Transistor Bass").forEach { item ->
                        Text(item, color = Color(0xFF1F2937), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().clickable { vm.addChannelOrSynth(item, item) }.padding(vertical = 3.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun HdMiniNav(label: String, active: Boolean, color: Color, onClick: () -> Unit) {
    Text(label, color = if (active) color else HdDim, fontSize = 9.sp, fontWeight = if (active) FontWeight.Black else FontWeight.Bold, modifier = Modifier.clickable { onClick() }.padding(vertical = 2.dp))
}

@Composable
private fun HdCircleToggle(label: String, active: Boolean, onClick: () -> Unit) {
    Box(modifier = Modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, if (active) HdText else HdGridLine, RoundedCornerShape(10.dp)).clickable { onClick() }.padding(horizontal = 7.dp, vertical = 2.dp)) {
        Text(label, color = if (active) HdText else HdDim, fontSize = 8.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HdChip(label: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(bg).clickable { onClick() }.padding(horizontal = 7.dp, vertical = 3.dp), contentAlignment = Alignment.Center) {
        Text(label, color = fg, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HdFxToggle(name: String, on: Boolean, accent: Color, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = if (on) accent else HdText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(if (on) accent else HdGridLine))
    }
}
