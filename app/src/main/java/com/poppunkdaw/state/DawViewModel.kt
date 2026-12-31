package com.poppunkdaw.state
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.poppunkdaw.audio.NativeBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

enum class DawTab { TRACKS, PIANO_ROLL, DRUMS, FILES }

enum class ChordStamp(val label: String, val intervals: List<Int>) {
    SINGLE("1-Note", listOf(0)),
    POWER("5th", listOf(0, 7, 12)),
    MAJOR("Maj", listOf(0, 4, 7)),
    MINOR("Min", listOf(0, 3, 7))
}

data class PianoKey(val name: String, val midi: Int, val isBlack: Boolean)

// 25 Chromatic Keys C5 (72) down to C3 (48) — matches FL Studio Mobile vertical layout
val PIANO_KEYS: List<PianoKey> = listOf(
    PianoKey("C5", 72, false), PianoKey("B4", 71, false), PianoKey("A#4", 70, true),
    PianoKey("A4", 69, false), PianoKey("G#4", 68, true),  PianoKey("G4", 67, false),
    PianoKey("F#4", 66, true), PianoKey("F4", 65, false), PianoKey("E4", 64, false),
    PianoKey("D#4", 63, true), PianoKey("D4", 62, false), PianoKey("C#4", 61, true),
    PianoKey("C4", 60, false), PianoKey("B3", 59, false), PianoKey("A#3", 58, true),
    PianoKey("A3", 57, false), PianoKey("G#3", 56, true),  PianoKey("G3", 55, false),
    PianoKey("F#3", 54, true), PianoKey("F3", 53, false), PianoKey("E3", 52, false),
    PianoKey("D#3", 51, true), PianoKey("D3", 50, false), PianoKey("C#3", 49, true),
    PianoKey("C3", 48, false)
)

data class PolyNote(val step: Int, val midi: Int, val length: Int = 2, val palmMute: Boolean = false)
data class SampleFileItem(val name: String, val path: String, val sizeKb: Long)

val PROG_PRESETS = listOf(
    "PopPunk"  to listOf(48 to listOf(0,7,12), 55 to listOf(0,7,12), 57 to listOf(0,7,12), 53 to listOf(0,7,12)),
    "Blink"    to listOf(50 to listOf(0,7,12), 57 to listOf(0,7,12), 59 to listOf(0,7,12), 55 to listOf(0,7,12)),
    "Triad Em" to listOf(52 to listOf(0,3,7),  48 to listOf(0,4,7),  55 to listOf(0,4,7),  50 to listOf(0,4,7)),
    "Sad Am"   to listOf(57 to listOf(0,3,7),  53 to listOf(0,4,7),  48 to listOf(0,4,7),  55 to listOf(0,4,7))
)

class DawViewModel : ViewModel() {
    private val _tab = MutableStateFlow(DawTab.PIANO_ROLL) // open directly into FL-style Piano Roll!
    val tab = _tab.asStateFlow()
    private val _showFx = MutableStateFlow(false)
    val showFx = _showFx.asStateFlow()
    private val _showSettings = MutableStateFlow(false)
    val showSettings = _showSettings.asStateFlow()
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying = _isPlaying.asStateFlow()
    private val _bpm = MutableStateFlow(138f)
    val bpm = _bpm.asStateFlow()
    private val _previewOn = MutableStateFlow(true)
    val previewOn = _previewOn.asStateFlow()
    private val _curStep = MutableStateFlow(0)
    val curStep = _curStep.asStateFlow()
    private val _curBar = MutableStateFlow(0)
    val curBar = _curBar.asStateFlow()
    private val _ramMb = MutableStateFlow(0L)
    val ramMb = _ramMb.asStateFlow()
    private val _audioOk = MutableStateFlow(true)
    val audioOk = _audioOk.asStateFlow()
    private val _sampleRate = MutableStateFlow(48000)
    val sampleRate = _sampleRate.asStateFlow()
    private val _lowLatency = MutableStateFlow(false)
    val lowLatency = _lowLatency.asStateFlow()

    // Polyphonic Piano Roll state
    private val _stamp = MutableStateFlow(ChordStamp.POWER)
    val stamp = _stamp.asStateFlow()
    private val _noteLen = MutableStateFlow(2) // FL-style sustain tail length (1, 2, or 4 steps)
    val noteLen = _noteLen.asStateFlow()
    private val _pmDrawMode = MutableStateFlow(false)
    val pmDrawMode = _pmDrawMode.asStateFlow()
    private val _notes = MutableStateFlow(buildDefaultPolyNotes())
    val notes = _notes.asStateFlow()
    private val undoStack = ArrayDeque<List<PolyNote>>()

    // Timeline bar menu
    private val _selectedBar = MutableStateFlow(-1)
    val selectedBar = _selectedBar.asStateFlow()
    private val _copiedBar = MutableStateFlow<List<Boolean>?>(null)
    val copiedBar = _copiedBar.asStateFlow()

    // My Files sample library
    private val _myFiles = MutableStateFlow<List<SampleFileItem>>(emptyList())
    val myFiles = _myFiles.asStateFlow()
    private val _assignedDrumNames = MutableStateFlow(listOf("Built-in", "Built-in", "Built-in", "Built-in"))
    val assignedDrumNames = _assignedDrumNames.asStateFlow()
    private val _fileStatus = MutableStateFlow("")
    val fileStatus = _fileStatus.asStateFlow()

    // WAV Export
    private val _isExporting = MutableStateFlow(false)
    val isExporting = _isExporting.asStateFlow()
    private val _exportProgress = MutableStateFlow(0)
    val exportProgress = _exportProgress.asStateFlow()
    private val _exportSampleRate = MutableStateFlow(48000)
    val exportSampleRate = _exportSampleRate.asStateFlow()
    private val _exportStatus = MutableStateFlow("")
    val exportStatus = _exportStatus.asStateFlow()

    // Mixer
    private val _drumVol = MutableStateFlow(0.82f)
    val drumVol = _drumVol.asStateFlow()
    private val _guitarVol = MutableStateFlow(0.80f)
    val guitarVol = _guitarVol.asStateFlow()
    private val _bassVol = MutableStateFlow(0.76f)
    val bassVol = _bassVol.asStateFlow()
    private val _drumPan = MutableStateFlow(0f)
    val drumPan = _drumPan.asStateFlow()
    private val _guitarPan = MutableStateFlow(0f)
    val guitarPan = _guitarPan.asStateFlow()
    private val _bassPan = MutableStateFlow(0f)
    val bassPan = _bassPan.asStateFlow()
    private val _soloTrack = MutableStateFlow(-1)
    val soloTrack = _soloTrack.asStateFlow()

    // FX
    private val _guitarDrive = MutableStateFlow(7.5f)
    val guitarDrive = _guitarDrive.asStateFlow()
    private val _guitarTone = MutableStateFlow(0.68f)
    val guitarTone = _guitarTone.asStateFlow()
    private val _reverbMix = MutableStateFlow(0.16f)
    val reverbMix = _reverbMix.asStateFlow()
    private val _gateOn = MutableStateFlow(false)
    val gateOn = _gateOn.asStateFlow()
    private val _bassBoostOn = MutableStateFlow(true)
    val bassBoostOn = _bassBoostOn.asStateFlow()
    private val _delayOn = MutableStateFlow(false)
    val delayOn = _delayOn.asStateFlow()

    private val _songBlocks = MutableStateFlow(
        listOf(
            listOf(false, true, true, true, true, true, true, true),
            listOf(true,  true, true, true, true, true, true, true),
            listOf(false, true, true, false, true, true, false, true),
            listOf(false, false, false, false, true, true, false, true)
        )
    )
    val songBlocks = _songBlocks.asStateFlow()

    private val _drumPreset = MutableStateFlow(0)
    val drumPreset = _drumPreset.asStateFlow()
    private val _drumGrid = MutableStateFlow(presetGrid(0))
    val drumGrid = _drumGrid.asStateFlow()

    init {
        viewModelScope.launch {
            var tick = 0
            while (true) {
                if (_isPlaying.value) {
                    _curStep.value = NativeBridge.getCurrentStep()
                    _curBar.value = NativeBridge.getCurrentBar()
                }
                if (_isExporting.value) _exportProgress.value = NativeBridge.getExportProgress()
                if (tick % 15 == 0) {
                    val rt = Runtime.getRuntime()
                    _ramMb.value = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
                    _audioOk.value = NativeBridge.isStreamRunning()
                    _sampleRate.value = NativeBridge.getSampleRate()
                }
                tick++
                delay(30)
            }
        }
    }

    fun setTab(t: DawTab) { _tab.value = t }
    fun toggleFx() { _showFx.value = !_showFx.value }
    fun toggleSettings() { _showSettings.value = !_showSettings.value }
    fun togglePmDraw() { _pmDrawMode.value = !_pmDrawMode.value }
    fun togglePreview() { _previewOn.value = !_previewOn.value }
    fun setStamp(s: ChordStamp) { _stamp.value = s }
    fun setNoteLen(len: Int) { _noteLen.value = len.coerceIn(1, 8) }
    fun setLowLatency(on: Boolean) { _lowLatency.value = on; NativeBridge.setLowLatencyMode(on) }
    fun setExportSampleRate(sr: Int) { _exportSampleRate.value = sr }

    // Tap ANY cell: stacks multiple notes vertically (true polyphony!) or removes if already there
    fun tapRollCell(step: Int, rootMidi: Int) {
        val prev = _notes.value
        undoStack.addLast(prev)
        if (undoStack.size > 20) undoStack.removeFirst()

        val curr = prev.toMutableList()
        val pm = _pmDrawMode.value
        val len = _noteLen.value
        val intervals = _stamp.value.intervals

        // If the tapped root note already exists at this step, remove it
        val existing = curr.firstOrNull { it.step == step && it.midi == rootMidi }
        if (existing != null && intervals.size == 1) {
            curr.removeAll { it.step == step && it.midi == rootMidi }
            NativeBridge.setPolyNote(step, rootMidi, 0, false)
        } else if (existing != null) {
            // Remove entire chord stamp from this step
            intervals.forEach { iv ->
                val m = rootMidi + iv
                curr.removeAll { it.step == step && it.midi == m }
                NativeBridge.setPolyNote(step, m, 0, false)
            }
        } else {
            intervals.forEach { iv ->
                val m = rootMidi + iv
                if (m in 48..72) {
                    curr.removeAll { it.step == step && it.midi == m }
                    curr.add(PolyNote(step, m, len, pm))
                    NativeBridge.setPolyNote(step, m, len, pm)
                    if (_previewOn.value) NativeBridge.triggerPolyNote(m, pm, len)
                }
            }
        }
        _notes.value = curr
    }

    fun previewKey(midi: Int) {
        val pm = _pmDrawMode.value
        val len = _noteLen.value
        _stamp.value.intervals.forEach { iv ->
            val m = midi + iv
            if (m in 48..72) NativeBridge.triggerPolyNote(m, pm, len)
        }
    }

    fun applyProgPreset(idx: Int) {
        val prog = PROG_PRESETS.getOrElse(idx) { PROG_PRESETS[0] }.second
        val list = mutableListOf<PolyNote>()
        for (b in 0..3) {
            val (root, intervals) = prog[b]
            for (st in listOf(0, 2, 3, 4, 6, 7)) {
                val s = b * 8 + st
                val pm = (st != 0 && st != 4)
                val len = if (st == 0 || st == 4) 2 else 1
                intervals.forEach { iv ->
                    val m = root + iv
                    if (m in 48..72) list.add(PolyNote(s, m, len, pm))
                }
            }
        }
        replaceNotes(list)
    }

    private fun replaceNotes(list: List<PolyNote>) {
        undoStack.addLast(_notes.value)
        if (undoStack.size > 20) undoStack.removeFirst()
        _notes.value = list
        NativeBridge.clearPolyRoll()
        list.forEach { n -> NativeBridge.setPolyNote(n.step, n.midi, n.length, n.palmMute) }
    }

    fun clearRoll() { replaceNotes(emptyList()) }

    fun undo() {
        if (undoStack.isEmpty()) return
        val prev = undoStack.removeLast()
        _notes.value = prev
        NativeBridge.clearPolyRoll()
        prev.forEach { n -> NativeBridge.setPolyNote(n.step, n.midi, n.length, n.palmMute) }
    }

    private fun buildDefaultPolyNotes(): List<PolyNote> {
        val roots = listOf(48, 55, 57, 53)
        val list = mutableListOf<PolyNote>()
        for (b in 0..3) {
            val r = roots[b]
            for (st in listOf(0, 2, 3, 4, 6, 7)) {
                val s = b * 8 + st
                val pm = (st != 0 && st != 4)
                val len = if (st == 0 || st == 4) 2 else 1
                list.add(PolyNote(s, r, len, pm))
                list.add(PolyNote(s, r + 7, len, pm))
                list.add(PolyNote(s, r + 12, len, pm))
            }
        }
        return list
    }

    fun exportSongWav(context: Context) {
        if (_isExporting.value) return
        _isExporting.value = true; _exportProgress.value = 0; _exportStatus.value = "Rendering..."
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "exports").apply { mkdirs() }
        val outFile = File(dir, "PopPunkDAW_${System.currentTimeMillis() % 10000}.wav")
        val sr = _exportSampleRate.value
        viewModelScope.launch(Dispatchers.IO) {
            val ok = NativeBridge.renderSongToWav(outFile.absolutePath, sr)
            _isExporting.value = false
            _exportProgress.value = if (ok) 100 else 0
            _exportStatus.value = if (ok) "Saved: exports/${outFile.name} (${outFile.length() / 1024} KB)" else "Export dibatalkan / gagal."
        }
    }
    fun cancelExport() { NativeBridge.cancelExport() }

    fun refreshMyFiles(context: Context) {
        val dir = File(context.filesDir, "my_samples").apply { mkdirs() }
        _myFiles.value = dir.listFiles()
            ?.filter { it.isFile && it.name.lowercase().endsWith(".wav") }
            ?.sortedBy { it.name.lowercase() }
            ?.map { SampleFileItem(it.name, it.absolutePath, (it.length() / 1024L).coerceAtLeast(1L)) }
            ?: emptyList()
    }

    fun importWavUri(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                var displayName = "sample_${System.currentTimeMillis() % 10000}.wav"
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && c.moveToFirst()) displayName = c.getString(idx) ?: displayName
                }
                if (!displayName.lowercase().endsWith(".wav")) displayName += ".wav"
                val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val dir = File(context.filesDir, "my_samples").apply { mkdirs() }
                val dst = File(dir, safeName)
                context.contentResolver.openInputStream(uri)?.use { i -> dst.outputStream().use { o -> i.copyTo(o) } }
                refreshMyFiles(context)
                _fileStatus.value = "Imported: $safeName"
            } catch (e: Exception) {
                _fileStatus.value = "Gagal import: ${e.message ?: "error"}"
            }
        }
    }

    fun assignSampleToDrum(ch: Int, item: SampleFileItem) {
        if (NativeBridge.loadCustomDrumSample(ch, item.path)) {
            val copy = _assignedDrumNames.value.toMutableList(); copy[ch] = item.name.take(14); _assignedDrumNames.value = copy
            _fileStatus.value = "${listOf("Kick","Snare","Hat","Crash").getOrElse(ch){"Drum"}} ← ${item.name}"
        } else _fileStatus.value = "Pakai 16-bit PCM WAV."
    }

    fun resetDrumSample(ch: Int) {
        NativeBridge.clearCustomDrumSample(ch)
        val copy = _assignedDrumNames.value.toMutableList(); copy[ch] = "Built-in"; _assignedDrumNames.value = copy
    }

    fun togglePlay() { val n = !_isPlaying.value; _isPlaying.value = n; NativeBridge.setPlaying(n) }
    fun rewind() { NativeBridge.rewind(); _curStep.value = 0; _curBar.value = 0 }
    fun changeBpm(delta: Float) { val n = (_bpm.value + delta).coerceIn(80f, 240f); _bpm.value = n; NativeBridge.setBpm(n) }

    fun setDrumVol(v: Float) { _drumVol.value = v; NativeBridge.setDrumVolume(v) }
    fun setGuitarVol(v: Float) { _guitarVol.value = v; NativeBridge.setGuitarVolume(v) }
    fun setBassVol(v: Float) { _bassVol.value = v; NativeBridge.setBassVolume(v) }
    fun setDrumPan(p: Float) { _drumPan.value = p; NativeBridge.setDrumPan(p) }
    fun setGuitarPan(p: Float) { _guitarPan.value = p; NativeBridge.setGuitarPan(p) }
    fun setBassPan(p: Float) { _bassPan.value = p; NativeBridge.setBassPan(p) }
    fun toggleSolo(id: Int) { val n = if (_soloTrack.value == id) -1 else id; _soloTrack.value = n; NativeBridge.setSoloTrack(n) }

    fun setGuitarDrive(d: Float) { _guitarDrive.value = d; NativeBridge.setGuitarDrive(d) }
    fun setGuitarTone(t: Float) { _guitarTone.value = t; NativeBridge.setGuitarTone(t) }
    fun setReverbMix(m: Float) { _reverbMix.value = m; NativeBridge.setReverbMix(m) }
    fun toggleGate() { val n = !_gateOn.value; _gateOn.value = n; NativeBridge.setGateOn(n) }
    fun toggleBassBoost() { val n = !_bassBoostOn.value; _bassBoostOn.value = n; NativeBridge.setBassBoostOn(n) }
    fun toggleDelay() { val n = !_delayOn.value; _delayOn.value = n; NativeBridge.setDelayOn(n) }

    fun toggleSongBlock(tr: Int, bar: Int) {
        val copy = _songBlocks.value.map { it.toMutableList() }.toMutableList()
        val n = !copy[tr][bar]; copy[tr][bar] = n; _songBlocks.value = copy; _selectedBar.value = bar
        NativeBridge.setSongBlock(tr, bar, n)
    }
    fun selectBar(bar: Int) { _selectedBar.value = if (_selectedBar.value == bar) -1 else bar }
    fun closeBarMenu() { _selectedBar.value = -1 }
    fun copySelectedBar() { val b = _selectedBar.value; if (b in 0..7) _copiedBar.value = List(4) { _songBlocks.value[it][b] } }
    fun pasteToSelectedBar() {
        val b = _selectedBar.value; val src = _copiedBar.value ?: return; if (b !in 0..7) return
        val copy = _songBlocks.value.map { it.toMutableList() }.toMutableList()
        for (tr in 0..3) { copy[tr][b] = src[tr]; NativeBridge.setSongBlock(tr, b, src[tr]) }
        _songBlocks.value = copy
    }
    fun clearSelectedBar() {
        val b = _selectedBar.value; if (b !in 0..7) return
        val copy = _songBlocks.value.map { it.toMutableList() }.toMutableList()
        for (tr in 0..3) { copy[tr][b] = false; NativeBridge.setSongBlock(tr, b, false) }
        _songBlocks.value = copy
    }

    fun selectPreset(id: Int) { _drumPreset.value = id; _drumGrid.value = presetGrid(id); NativeBridge.setDrumPreset(id) }
    fun toggleDrumStep(ch: Int, step: Int) {
        val copy = _drumGrid.value.map { it.toMutableList() }.toMutableList()
        val n = !copy[ch][step]; copy[ch][step] = n; _drumGrid.value = copy; NativeBridge.setDrumStep(ch, step, n)
    }

    private fun presetGrid(id: Int): List<List<Boolean>> = when (id) {
        1 -> listOf(
            listOf(true,false,false,true, false,false,true,false, true,false,false,true, false,false,false,false),
            listOf(false,false,true,false, false,true,false,false, false,false,true,false, false,true,false,true),
            List(16) { true },
            listOf(true,false,false,false, false,false,false,false, true,false,false,false, false,false,false,false)
        )
        2 -> listOf(
            listOf(true,false,true,false, false,false,false,false, false,false,true,false, false,false,false,false),
            listOf(false,false,false,false, false,false,false,false, true,false,false,false, false,false,false,false),
            listOf(true,false,false,false, true,false,false,false, true,false,false,false, true,false,false,false),
            listOf(true,false,false,false, false,false,false,false, true,false,false,false, false,false,false,false)
        )
        else -> listOf(
            listOf(true,false,false,false, false,false,false,true, true,false,true,false, false,false,false,false),
            listOf(false,false,false,false, true,false,false,false, false,false,false,false, true,false,false,true),
            listOf(true,false,true,false, true,false,true,false, true,false,true,false, true,false,true,false),
            listOf(true,false,false,false, false,false,false,false, false,false,false,false, false,false,false,false)
        )
    }
}
