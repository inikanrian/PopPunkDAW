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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class DawTab { TRACKS, PIANO_ROLL, DRUMS, FILES }
enum class SamplerTab { SAMPLE, FILTER, FX }
enum class ChordStamp(val label: String, val intervals: List<Int>) {
    SINGLE("1-Note", listOf(0)), POWER("5th", listOf(0, 7, 12)),
    MAJOR("Maj", listOf(0, 4, 7)), MINOR("Min", listOf(0, 3, 7))
}

data class PianoKey(val name: String, val midi: Int, val isBlack: Boolean)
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
data class TrackChannel(val name: String, val type: String, val engineIndex: Int)

val PROG_PRESETS = listOf(
    "PopPunk"  to listOf(48 to listOf(0,7,12), 55 to listOf(0,7,12), 57 to listOf(0,7,12), 53 to listOf(0,7,12)),
    "Blink"    to listOf(50 to listOf(0,7,12), 57 to listOf(0,7,12), 59 to listOf(0,7,12), 55 to listOf(0,7,12)),
    "Triad Em" to listOf(52 to listOf(0,3,7),  48 to listOf(0,4,7),  55 to listOf(0,4,7),  50 to listOf(0,4,7)),
    "Sad Am"   to listOf(57 to listOf(0,3,7),  53 to listOf(0,4,7),  48 to listOf(0,4,7),  55 to listOf(0,4,7))
)

class DawViewModel : ViewModel() {
    private val _tab = MutableStateFlow(DawTab.PIANO_ROLL)
    val tab = _tab.asStateFlow()
    private val _showSampler = MutableStateFlow(true)
    val showSampler = _showSampler.asStateFlow()
    private val _samplerTab = MutableStateFlow(SamplerTab.SAMPLE)
    val samplerTab = _samplerTab.asStateFlow()
    private val _showSettings = MutableStateFlow(false)
    val showSettings = _showSettings.asStateFlow()
    private val _showSongs = MutableStateFlow(false)
    val showSongs = _showSongs.asStateFlow()
    private val _showAddChannel = MutableStateFlow(false)
    val showAddChannel = _showAddChannel.asStateFlow()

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

    // SONGS Project Manager
    private val _projectName = MutableStateFlow("PopPunk_Demo")
    val projectName = _projectName.asStateFlow()
    private val _projectList = MutableStateFlow<List<String>>(emptyList())
    val projectList = _projectList.asStateFlow()
    private val _projectStatus = MutableStateFlow("")
    val projectStatus = _projectStatus.asStateFlow()

    // Dynamic Channels list (+ Add Channel / Synth menu)
    private val _channels = MutableStateFlow(
        listOf(
            TrackChannel("Drums", "Drums", 0),
            TrackChannel("Guitar / DW", "DW Sampler", 1),
            TrackChannel("Bass", "Transistor Bass", 2),
            TrackChannel("Crash", "Layer", 3)
        )
    )
    val channels = _channels.asStateFlow()

    // DW Sampler State
    private val _samplerName = MutableStateFlow("Built-in Amp")
    val samplerName = _samplerName.asStateFlow()
    private val _synthMode = MutableStateFlow(0) // 0=Amp, 1=3x Osc, 2=SuperSaw
    val synthMode = _synthMode.asStateFlow()
    private val _sPitch = MutableStateFlow(0f)
    val sPitch = _sPitch.asStateFlow()
    private val _sFine = MutableStateFlow(0f)
    val sFine = _sFine.asStateFlow()
    private val _sAttack = MutableStateFlow(0.008f)
    val sAttack = _sAttack.asStateFlow()
    private val _sDecay = MutableStateFlow(0.25f)
    val sDecay = _sDecay.asStateFlow()
    private val _sSustain = MutableStateFlow(0.78f)
    val sSustain = _sSustain.asStateFlow()
    private val _sRelease = MutableStateFlow(0.18f)
    val sRelease = _sRelease.asStateFlow()
    private val _sReverse = MutableStateFlow(false)
    val sReverse = _sReverse.asStateFlow()
    private val _sLoop = MutableStateFlow(false)
    val sLoop = _sLoop.asStateFlow()
    private val _sMono = MutableStateFlow(false)
    val sMono = _sMono.asStateFlow()
    private val _sCutoff = MutableStateFlow(0.92f)
    val sCutoff = _sCutoff.asStateFlow()
    private val _sReso = MutableStateFlow(0.12f)
    val sReso = _sReso.asStateFlow()

    // Polyphonic Piano Roll
    private val _stamp = MutableStateFlow(ChordStamp.POWER)
    val stamp = _stamp.asStateFlow()
    private val _noteLen = MutableStateFlow(2)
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

    // Full Honeydew FX Rack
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
    private val _chorusOn = MutableStateFlow(false)
    val chorusOn = _chorusOn.asStateFlow()
    private val _softClipOn = MutableStateFlow(true)
    val softClipOn = _softClipOn.asStateFlow()
    private val _limiterOn = MutableStateFlow(true)
    val limiterOn = _limiterOn.asStateFlow()
    private val _eqLow = MutableStateFlow(1.0f)
    val eqLow = _eqLow.asStateFlow()
    private val _eqMid = MutableStateFlow(1.0f)
    val eqMid = _eqMid.asStateFlow()
    private val _eqHigh = MutableStateFlow(1.0f)
    val eqHigh = _eqHigh.asStateFlow()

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
    fun toggleSampler() { _showSampler.value = !_showSampler.value }
    fun setSamplerTab(t: SamplerTab) { _samplerTab.value = t }
    fun toggleSettings() { _showSettings.value = !_showSettings.value }
    fun toggleSongs(ctx: Context) { if (!_showSongs.value) refreshProjects(ctx); _showSongs.value = !_showSongs.value }
    fun toggleAddChannel() { _showAddChannel.value = !_showAddChannel.value }
    fun togglePmDraw() { _pmDrawMode.value = !_pmDrawMode.value }
    fun togglePreview() { _previewOn.value = !_previewOn.value }
    fun setStamp(s: ChordStamp) { _stamp.value = s }
    fun setNoteLen(len: Int) { _noteLen.value = len.coerceIn(1, 8) }
    fun setLowLatency(on: Boolean) { _lowLatency.value = on; NativeBridge.setLowLatencyMode(on) }
    fun setExportSampleRate(sr: Int) { _exportSampleRate.value = sr }

    // + Add Channel / Synth (mirrors FL Studio Mobile 1000153290.jpg)
    fun addChannelOrSynth(label: String, type: String) {
        when (type) {
            "DW Sampler"      -> { setSynthMode(0); _tab.value = DawTab.PIANO_ROLL; _showSampler.value = true; _samplerTab.value = SamplerTab.SAMPLE }
            "3x Osc"          -> { setSynthMode(1); _tab.value = DawTab.PIANO_ROLL; _showSampler.value = true }
            "SuperSaw"        -> { setSynthMode(2); _tab.value = DawTab.PIANO_ROLL; _showSampler.value = true }
            "Drums"           -> _tab.value = DawTab.DRUMS
            "Transistor Bass" -> { _bassBoostOn.value = true; NativeBridge.setBassBoostOn(true); _tab.value = DawTab.TRACKS }
            "AUX FX"          -> { _showSampler.value = true; _samplerTab.value = SamplerTab.FX }
            else              -> _tab.value = DawTab.FILES
        }
        val curr = _channels.value.toMutableList()
        if (curr.size < 8) {
            curr.add(TrackChannel(label, type, 1))
            _channels.value = curr
        }
        _showAddChannel.value = false
    }

    // DW Sampler Controls
    fun setSynthMode(m: Int) { _synthMode.value = m; NativeBridge.setSynthMode(m) }
    fun setSPitch(v: Float)   { _sPitch.value = v; NativeBridge.setSamplerPitch(v) }
    fun setSFine(v: Float)    { _sFine.value = v; NativeBridge.setSamplerFine(v) }
    fun setSAttack(v: Float)  { _sAttack.value = v; NativeBridge.setSamplerAttack(v) }
    fun setSDecay(v: Float)   { _sDecay.value = v; NativeBridge.setSamplerDecay(v) }
    fun setSSustain(v: Float) { _sSustain.value = v; NativeBridge.setSamplerSustain(v) }
    fun setSRelease(v: Float) { _sRelease.value = v; NativeBridge.setSamplerRelease(v) }
    fun setSCutoff(v: Float)  { _sCutoff.value = v; NativeBridge.setSamplerCutoff(v) }
    fun setSReso(v: Float)    { _sReso.value = v; NativeBridge.setSamplerReso(v) }
    fun toggleSReverse()      { val n = !_sReverse.value; _sReverse.value = n; NativeBridge.setSamplerReverse(n) }
    fun toggleSLoop()         { val n = !_sLoop.value; _sLoop.value = n; NativeBridge.setSamplerLoop(n) }
    fun toggleSMono()         { val n = !_sMono.value; _sMono.value = n; NativeBridge.setSamplerMono(n) }

    fun loadSamplerWav(item: SampleFileItem) {
        if (NativeBridge.loadSamplerWav(item.path)) {
            _samplerName.value = item.name.take(18)
            _fileStatus.value = "DW Sampler ← ${item.name}"
        } else _fileStatus.value = "Format WAV tidak didukung (pakai 16-bit PCM WAV)."
    }
    fun resetSamplerWav() { NativeBridge.clearSamplerWav(); _samplerName.value = "Built-in Amp" }

    // SONGS Project Manager (JSON Save / Load / New / Delete)
    fun setProjectName(n: String) { _projectName.value = n.take(28) }
    fun refreshProjects(ctx: Context) {
        val dir = File(ctx.filesDir, "projects").apply { mkdirs() }
        _projectList.value = dir.listFiles()?.filter { it.extension == "json" }?.map { it.nameWithoutExtension }?.sorted() ?: emptyList()
    }
    fun saveProject(ctx: Context) {
        try {
            val dir = File(ctx.filesDir, "projects").apply { mkdirs() }
            val safe = _projectName.value.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "Untitled" }
            val obj = JSONObject()
            obj.put("bpm", _bpm.value.toDouble())
            obj.put("synthMode", _synthMode.value)
            obj.put("drive", _guitarDrive.value.toDouble())
            obj.put("tone", _guitarTone.value.toDouble())
            obj.put("rev", _reverbMix.value.toDouble())
            obj.put("eqLow", _eqLow.value.toDouble()); obj.put("eqMid", _eqMid.value.toDouble()); obj.put("eqHigh", _eqHigh.value.toDouble())
            obj.put("chorus", _chorusOn.value); obj.put("delay", _delayOn.value); obj.put("gate", _gateOn.value)
            obj.put("softClip", _softClipOn.value); obj.put("limiter", _limiterOn.value)
            val blocksArr = JSONArray()
            _songBlocks.value.forEach { row -> blocksArr.put(JSONArray(row)) }
            obj.put("blocks", blocksArr)
            val drumArr = JSONArray()
            _drumGrid.value.forEach { row -> drumArr.put(JSONArray(row)) }
            obj.put("drums", drumArr)
            val notesArr = JSONArray()
            _notes.value.forEach { n ->
                notesArr.put(JSONObject().put("s", n.step).put("m", n.midi).put("l", n.length).put("p", n.palmMute))
            }
            obj.put("notes", notesArr)
            File(dir, "$safe.json").writeText(obj.toString())
            refreshProjects(ctx)
            _projectStatus.value = "Saved: $safe"
        } catch (e: Exception) {
            _projectStatus.value = "Gagal save: ${e.message}"
        }
    }
    fun loadProject(ctx: Context, name: String) {
        try {
            val f = File(File(ctx.filesDir, "projects"), "$name.json")
            if (!f.exists()) return
            val obj = JSONObject(f.readText())
            _projectName.value = name
            val newBpm = obj.optDouble("bpm", 138.0).toFloat()
            _bpm.value = newBpm; NativeBridge.setBpm(newBpm)
            setSynthMode(obj.optInt("synthMode", 0))
            setGuitarDrive(obj.optDouble("drive", 7.5).toFloat())
            setGuitarTone(obj.optDouble("tone", 0.68).toFloat())
            setReverbMix(obj.optDouble("rev", 0.16).toFloat())
            setEqLow(obj.optDouble("eqLow", 1.0).toFloat())
            setEqMid(obj.optDouble("eqMid", 1.0).toFloat())
            setEqHigh(obj.optDouble("eqHigh", 1.0).toFloat())
            _chorusOn.value = obj.optBoolean("chorus", false); NativeBridge.setChorusOn(_chorusOn.value)
            _delayOn.value = obj.optBoolean("delay", false); NativeBridge.setDelayOn(_delayOn.value)
            _gateOn.value = obj.optBoolean("gate", false); NativeBridge.setGateOn(_gateOn.value)
            _softClipOn.value = obj.optBoolean("softClip", true); NativeBridge.setSoftClipOn(_softClipOn.value)
            _limiterOn.value = obj.optBoolean("limiter", true); NativeBridge.setLimiterOn(_limiterOn.value)
            obj.optJSONArray("blocks")?.let { ba ->
                val list = mutableListOf<List<Boolean>>()
                for (tr in 0 until minOf(4, ba.length())) {
                    val rowA = ba.getJSONArray(tr)
                    val row = List(8) { b -> val v = rowA.optBoolean(b, false); NativeBridge.setSongBlock(tr, b, v); v }
                    list.add(row)
                }
                if (list.size == 4) _songBlocks.value = list
            }
            obj.optJSONArray("drums")?.let { da ->
                val list = mutableListOf<List<Boolean>>()
                for (ch in 0 until minOf(4, da.length())) {
                    val rowA = da.getJSONArray(ch)
                    val row = List(16) { s -> val v = rowA.optBoolean(s, false); NativeBridge.setDrumStep(ch, s, v); v }
                    list.add(row)
                }
                if (list.size == 4) _drumGrid.value = list
            }
            obj.optJSONArray("notes")?.let { na ->
                val list = mutableListOf<PolyNote>()
                for (i in 0 until na.length()) {
                    val o = na.getJSONObject(i)
                    list.add(PolyNote(o.getInt("s"), o.getInt("m"), o.optInt("l", 1), o.optBoolean("p", false)))
                }
                replaceNotes(list)
            }
            _projectStatus.value = "Loaded: $name"
        } catch (e: Exception) {
            _projectStatus.value = "Gagal load: ${e.message}"
        }
    }
    fun deleteProject(ctx: Context, name: String) {
        File(File(ctx.filesDir, "projects"), "$name.json").delete()
        refreshProjects(ctx)
        _projectStatus.value = "Deleted: $name"
    }
    fun newProject() {
        _projectName.value = "New_Song"
        replaceNotes(emptyList())
        _projectStatus.value = "Project baru siap."
    }

    // Polyphonic Piano Roll
    fun tapRollCell(step: Int, rootMidi: Int) {
        val prev = _notes.value
        undoStack.addLast(prev); if (undoStack.size > 20) undoStack.removeFirst()
        val curr = prev.toMutableList()
        val pm = _pmDrawMode.value; val len = _noteLen.value; val intervals = _stamp.value.intervals
        val existing = curr.firstOrNull { it.step == step && it.midi == rootMidi }
        if (existing != null && intervals.size == 1) {
            curr.removeAll { it.step == step && it.midi == rootMidi }
            NativeBridge.setPolyNote(step, rootMidi, 0, false)
        } else if (existing != null) {
            intervals.forEach { iv -> val m = rootMidi + iv; curr.removeAll { it.step == step && it.midi == m }; NativeBridge.setPolyNote(step, m, 0, false) }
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
        _stamp.value.intervals.forEach { iv -> val m = midi + iv; if (m in 48..72) NativeBridge.triggerPolyNote(m, _pmDrawMode.value, _noteLen.value) }
    }
    fun applyProgPreset(idx: Int) {
        val prog = PROG_PRESETS.getOrElse(idx) { PROG_PRESETS[0] }.second
        val list = mutableListOf<PolyNote>()
        for (b in 0..3) {
            val (root, intervals) = prog[b]
            for (st in listOf(0, 2, 3, 4, 6, 7)) {
                val s = b * 8 + st; val pm = (st != 0 && st != 4); val len = if (st == 0 || st == 4) 2 else 1
                intervals.forEach { iv -> val m = root + iv; if (m in 48..72) list.add(PolyNote(s, m, len, pm)) }
            }
        }
        replaceNotes(list)
    }
    private fun replaceNotes(list: List<PolyNote>) {
        undoStack.addLast(_notes.value); if (undoStack.size > 20) undoStack.removeFirst()
        _notes.value = list; NativeBridge.clearPolyRoll()
        list.forEach { n -> NativeBridge.setPolyNote(n.step, n.midi, n.length, n.palmMute) }
    }
    fun clearRoll() { replaceNotes(emptyList()) }
    fun undo() {
        if (undoStack.isEmpty()) return
        val prev = undoStack.removeLast(); _notes.value = prev; NativeBridge.clearPolyRoll()
        prev.forEach { n -> NativeBridge.setPolyNote(n.step, n.midi, n.length, n.palmMute) }
    }
    private fun buildDefaultPolyNotes(): List<PolyNote> {
        val roots = listOf(48, 55, 57, 53); val list = mutableListOf<PolyNote>()
        for (b in 0..3) {
            val r = roots[b]
            for (st in listOf(0, 2, 3, 4, 6, 7)) {
                val s = b * 8 + st; val pm = (st != 0 && st != 4); val len = if (st == 0 || st == 4) 2 else 1
                list.add(PolyNote(s, r, len, pm)); list.add(PolyNote(s, r + 7, len, pm)); list.add(PolyNote(s, r + 12, len, pm))
            }
        }
        return list
    }

    // Export WAV
    fun exportSongWav(context: Context) {
        if (_isExporting.value) return
        _isExporting.value = true; _exportProgress.value = 0; _exportStatus.value = "Rendering..."
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "exports").apply { mkdirs() }
        val outFile = File(dir, "${_projectName.value.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.wav")
        val sr = _exportSampleRate.value
        viewModelScope.launch(Dispatchers.IO) {
            val ok = NativeBridge.renderSongToWav(outFile.absolutePath, sr)
            _isExporting.value = false; _exportProgress.value = if (ok) 100 else 0
            _exportStatus.value = if (ok) "Saved: exports/${outFile.name} (${outFile.length() / 1024} KB)" else "Export dibatalkan / gagal."
        }
    }
    fun cancelExport() { NativeBridge.cancelExport() }

    // My Files
    fun refreshMyFiles(context: Context) {
        val dir = File(context.filesDir, "my_samples").apply { mkdirs() }
        _myFiles.value = dir.listFiles()?.filter { it.isFile && it.name.lowercase().endsWith(".wav") }?.sortedBy { it.name.lowercase() }
            ?.map { SampleFileItem(it.name, it.absolutePath, (it.length() / 1024L).coerceAtLeast(1L)) } ?: emptyList()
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
                refreshMyFiles(context); _fileStatus.value = "Imported: $safeName"
            } catch (e: Exception) { _fileStatus.value = "Gagal import: ${e.message ?: "error"}" }
        }
    }
    fun assignSampleToDrum(ch: Int, item: SampleFileItem) {
        if (NativeBridge.loadCustomDrumSample(ch, item.path)) {
            val copy = _assignedDrumNames.value.toMutableList(); copy[ch] = item.name.take(14); _assignedDrumNames.value = copy
            _fileStatus.value = "${listOf("Kick","Snare","Hat","Crash").getOrElse(ch){"Drum"}} ← ${item.name}"
        } else _fileStatus.value = "Pakai 16-bit PCM WAV."
    }
    fun resetDrumSample(ch: Int) { NativeBridge.clearCustomDrumSample(ch); val copy = _assignedDrumNames.value.toMutableList(); copy[ch] = "Built-in"; _assignedDrumNames.value = copy }

    // Transport / Mixer / FX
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
    fun setGuitarTone(t: Float)  { _guitarTone.value = t; NativeBridge.setGuitarTone(t) }
    fun setReverbMix(m: Float)   { _reverbMix.value = m; NativeBridge.setReverbMix(m) }
    fun toggleGate()      { val n = !_gateOn.value; _gateOn.value = n; NativeBridge.setGateOn(n) }
    fun toggleBassBoost() { val n = !_bassBoostOn.value; _bassBoostOn.value = n; NativeBridge.setBassBoostOn(n) }
    fun toggleDelay()     { val n = !_delayOn.value; _delayOn.value = n; NativeBridge.setDelayOn(n) }
    fun toggleChorus()    { val n = !_chorusOn.value; _chorusOn.value = n; NativeBridge.setChorusOn(n) }
    fun toggleSoftClip()  { val n = !_softClipOn.value; _softClipOn.value = n; NativeBridge.setSoftClipOn(n) }
    fun toggleLimiter()   { val n = !_limiterOn.value; _limiterOn.value = n; NativeBridge.setLimiterOn(n) }
    fun setEqLow(v: Float)  { _eqLow.value = v; NativeBridge.setEqLow(v) }
    fun setEqMid(v: Float)  { _eqMid.value = v; NativeBridge.setEqMid(v) }
    fun setEqHigh(v: Float) { _eqHigh.value = v; NativeBridge.setEqHigh(v) }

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
        1 -> listOf(listOf(true,false,false,true,false,false,true,false,true,false,false,true,false,false,false,false), listOf(false,false,true,false,false,true,false,false,false,false,true,false,false,true,false,true), List(16){true}, listOf(true,false,false,false,false,false,false,false,true,false,false,false,false,false,false,false))
        2 -> listOf(listOf(true,false,true,false,false,false,false,false,false,false,true,false,false,false,false,false), listOf(false,false,false,false,false,false,false,false,true,false,false,false,false,false,false,false), listOf(true,false,false,false,true,false,false,false,true,false,false,false,true,false,false,false), listOf(true,false,false,false,false,false,false,false,true,false,false,false,false,false,false,false))
        else -> listOf(listOf(true,false,false,false,false,false,false,true,true,false,true,false,false,false,false,false), listOf(false,false,false,false,true,false,false,false,false,false,false,false,true,false,false,true), listOf(true,false,true,false,true,false,true,false,true,false,true,false,true,false,true,false), listOf(true,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false))
    }
}
