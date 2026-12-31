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
enum class StrumStyle(val label: String) {
    POP_PUNK("8th Punk"),
    FAST_CHUG("PM Chug"),
    POWER_HOLD("Hold")
}

val ROLL_NOTES = listOf(
    "B5" to 47, "A5" to 45, "G5" to 43, "F5" to 41,
    "E5" to 40, "D5" to 50, "C#5" to 49, "C5" to 48
)

val CHORD_PRESETS = listOf(
    "Pop Punk" to listOf(48, 43, 45, 41),   // C5 G5 A5 F5
    "Blink"    to listOf(50, 45, 47, 43),   // D5 A5 B5 G5
    "GreenDay" to listOf(43, 50, 40, 48),   // G5 D5 E5 C5
    "Sad Emo"  to listOf(45, 41, 48, 43),   // A5 F5 C5 G5
    "Chug"     to listOf(48, 48, 43, 41)    // C5 C5 G5 F5
)

fun midiToChordName(midi: Int): String = ROLL_NOTES.firstOrNull { it.second == midi }?.first ?: "-"

data class RollCell(val midi: Int = 0, val palmMute: Boolean = false)
data class SampleFileItem(val name: String, val path: String, val sizeKb: Long)

class DawViewModel : ViewModel() {
    private val _tab = MutableStateFlow(DawTab.TRACKS)
    val tab = _tab.asStateFlow()
    private val _showFx = MutableStateFlow(false)
    val showFx = _showFx.asStateFlow()
    private val _showSettings = MutableStateFlow(false)
    val showSettings = _showSettings.asStateFlow()
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying = _isPlaying.asStateFlow()
    private val _bpm = MutableStateFlow(140f)
    val bpm = _bpm.asStateFlow()
    private val _pmDrawMode = MutableStateFlow(false)
    val pmDrawMode = _pmDrawMode.asStateFlow()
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

    // Easy Pop-Punk Chord Builder
    private val _barChords = MutableStateFlow(listOf(48, 43, 45, 41))
    val barChords = _barChords.asStateFlow()
    private val _strumStyle = MutableStateFlow(StrumStyle.POP_PUNK)
    val strumStyle = _strumStyle.asStateFlow()
    private val _activeChordPreset = MutableStateFlow(0)
    val activeChordPreset = _activeChordPreset.asStateFlow()

    // Clip Copy / Paste / Delete bar selection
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

    // Export WAV state
    private val _isExporting = MutableStateFlow(false)
    val isExporting = _isExporting.asStateFlow()
    private val _exportProgress = MutableStateFlow(0)
    val exportProgress = _exportProgress.asStateFlow()
    private val _exportSampleRate = MutableStateFlow(48000)
    val exportSampleRate = _exportSampleRate.asStateFlow()
    private val _exportStatus = MutableStateFlow("")
    val exportStatus = _exportStatus.asStateFlow()

    // Mixer
    private val _masterVol = MutableStateFlow(0.85f)
    val masterVol = _masterVol.asStateFlow()
    private val _drumVol = MutableStateFlow(0.82f)
    val drumVol = _drumVol.asStateFlow()
    private val _guitarVol = MutableStateFlow(0.80f)
    val guitarVol = _guitarVol.asStateFlow()
    private val _bassVol = MutableStateFlow(0.78f)
    val bassVol = _bassVol.asStateFlow()
    private val _drumPan = MutableStateFlow(0f)
    val drumPan = _drumPan.asStateFlow()
    private val _guitarPan = MutableStateFlow(0f)
    val guitarPan = _guitarPan.asStateFlow()
    private val _bassPan = MutableStateFlow(0f)
    val bassPan = _bassPan.asStateFlow()
    private val _soloTrack = MutableStateFlow(-1)
    val soloTrack = _soloTrack.asStateFlow()

    // FX Rack modules
    private val _guitarDrive = MutableStateFlow(9.5f)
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
    private val _roll = MutableStateFlow(buildRollFromChords(listOf(48, 43, 45, 41), StrumStyle.POP_PUNK))
    val roll = _roll.asStateFlow()
    private val undoStack = ArrayDeque<List<RollCell>>()

    init {
        viewModelScope.launch {
            var tick = 0
            while (true) {
                if (_isPlaying.value) {
                    _curStep.value = NativeBridge.getCurrentStep()
                    _curBar.value = NativeBridge.getCurrentBar()
                }
                if (_isExporting.value) {
                    _exportProgress.value = NativeBridge.getExportProgress()
                }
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
    fun setLowLatency(on: Boolean) { _lowLatency.value = on; NativeBridge.setLowLatencyMode(on) }
    fun setExportSampleRate(sr: Int) { _exportSampleRate.value = sr }

    // 1-Tap Chord Progression & Strummer helpers
    fun applyChordPreset(idx: Int) {
        val safe = idx.coerceIn(0, CHORD_PRESETS.lastIndex)
        _activeChordPreset.value = safe
        val chords = CHORD_PRESETS[safe].second
        _barChords.value = chords
        applyRoll(buildRollFromChords(chords, _strumStyle.value))
        if (_previewOn.value) NativeBridge.triggerPowerChord(chords[0], false)
    }

    fun setStrumStyle(style: StrumStyle) {
        _strumStyle.value = style
        applyRoll(buildRollFromChords(_barChords.value, style))
    }

    fun cycleBarChord(barIdx: Int) {
        val safe = barIdx.coerceIn(0, 3)
        val curr = _barChords.value.toMutableList()
        val order = listOf(48, 49, 50, 40, 41, 43, 45, 47) // C5 C#5 D5 E5 F5 G5 A5 B5
        val pos = order.indexOf(curr[safe])
        val nextMidi = order[(pos + 1) % order.size]
        curr[safe] = nextMidi
        _barChords.value = curr
        applyRoll(buildRollFromChords(curr, _strumStyle.value))
        if (_previewOn.value) NativeBridge.triggerPowerChord(nextMidi, false)
    }

    private fun applyRoll(newRoll: List<RollCell>) {
        undoStack.addLast(_roll.value.toList())
        if (undoStack.size > 20) undoStack.removeFirst()
        _roll.value = newRoll
        newRoll.forEachIndexed { s, c -> NativeBridge.setRollStep(s, c.midi, c.palmMute) }
    }

    private fun buildRollFromChords(chords: List<Int>, style: StrumStyle): List<RollCell> {
        return List(32) { s ->
            val midi = chords.getOrElse(s / 8) { 48 }
            val stepInBar = s % 8
            when (style) {
                StrumStyle.POP_PUNK   -> RollCell(midi, stepInBar != 0 && stepInBar != 4)
                StrumStyle.FAST_CHUG  -> RollCell(midi, stepInBar != 0)
                StrumStyle.POWER_HOLD -> RollCell(if (stepInBar == 0) midi else 0, false)
            }
        }
    }

    fun exportSongWav(context: Context) {
        if (_isExporting.value) return
        _isExporting.value = true
        _exportProgress.value = 0
        _exportStatus.value = "Rendering..."
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "exports")
        dir.mkdirs()
        val outFile = File(dir, "PopPunkDAW_${System.currentTimeMillis() % 10000}.wav")
        val sr = _exportSampleRate.value
        viewModelScope.launch(Dispatchers.IO) {
            val ok = NativeBridge.renderSongToWav(outFile.absolutePath, sr)
            _isExporting.value = false
            if (ok) {
                _exportProgress.value = 100
                _exportStatus.value = "Saved: exports/${outFile.name} (${outFile.length() / 1024} KB)"
            } else {
                _exportProgress.value = 0
                _exportStatus.value = "Export dibatalkan / gagal."
            }
        }
    }
    fun cancelExport() { NativeBridge.cancelExport() }

    fun refreshMyFiles(context: Context) {
        val dir = File(context.filesDir, "my_samples")
        dir.mkdirs()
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
                val dir = File(context.filesDir, "my_samples")
                dir.mkdirs()
                val dst = File(dir, safeName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dst.outputStream().use { output -> input.copyTo(output) }
                }
                refreshMyFiles(context)
                _fileStatus.value = "Imported: $safeName"
            } catch (e: Exception) {
                _fileStatus.value = "Gagal import: ${e.message ?: "error"}"
            }
        }
    }

    fun assignSampleToDrum(ch: Int, item: SampleFileItem) {
        val ok = NativeBridge.loadCustomDrumSample(ch, item.path)
        if (ok) {
            val copy = _assignedDrumNames.value.toMutableList()
            copy[ch] = item.name.take(14)
            _assignedDrumNames.value = copy
            val label = listOf("Kick", "Snare", "Hat", "Crash").getOrElse(ch) { "Drum" }
            _fileStatus.value = "$label ← ${item.name}"
        } else {
            _fileStatus.value = "Format WAV tidak didukung (pakai 16-bit PCM WAV)."
        }
    }

    fun resetDrumSample(ch: Int) {
        NativeBridge.clearCustomDrumSample(ch)
        val copy = _assignedDrumNames.value.toMutableList()
        copy[ch] = "Built-in"
        _assignedDrumNames.value = copy
        _fileStatus.value = "Reset ke suara bawaan."
    }

    fun togglePlay() {
        val next = !_isPlaying.value
        _isPlaying.value = next
        NativeBridge.setPlaying(next)
    }
    fun rewind() { NativeBridge.rewind(); _curStep.value = 0; _curBar.value = 0 }
    fun changeBpm(delta: Float) { val n = (_bpm.value + delta).coerceIn(80f, 240f); _bpm.value = n; NativeBridge.setBpm(n) }

    fun setMasterVol(v: Float) { _masterVol.value = v; NativeBridge.setMasterVolume(v) }
    fun setDrumVol(v: Float) { _drumVol.value = v; NativeBridge.setDrumVolume(v) }
    fun setGuitarVol(v: Float) { _guitarVol.value = v; NativeBridge.setGuitarVolume(v) }
    fun setBassVol(v: Float) { _bassVol.value = v; NativeBridge.setBassVolume(v) }
    fun setDrumPan(p: Float) { _drumPan.value = p; NativeBridge.setDrumPan(p) }
    fun setGuitarPan(p: Float) { _guitarPan.value = p; NativeBridge.setGuitarPan(p) }
    fun setBassPan(p: Float) { _bassPan.value = p; NativeBridge.setBassPan(p) }

    fun toggleSolo(trackId: Int) {
        val next = if (_soloTrack.value == trackId) -1 else trackId
        _soloTrack.value = next
        NativeBridge.setSoloTrack(next)
    }

    fun setGuitarDrive(d: Float) { _guitarDrive.value = d; NativeBridge.setGuitarDrive(d) }
    fun setGuitarTone(t: Float) { _guitarTone.value = t; NativeBridge.setGuitarTone(t) }
    fun setReverbMix(m: Float) { _reverbMix.value = m; NativeBridge.setReverbMix(m) }
    fun toggleGate() { val n = !_gateOn.value; _gateOn.value = n; NativeBridge.setGateOn(n) }
    fun toggleBassBoost() { val n = !_bassBoostOn.value; _bassBoostOn.value = n; NativeBridge.setBassBoostOn(n) }
    fun toggleDelay() { val n = !_delayOn.value; _delayOn.value = n; NativeBridge.setDelayOn(n) }

    fun toggleSongBlock(track: Int, bar: Int) {
        val copy = _songBlocks.value.map { it.toMutableList() }.toMutableList()
        val next = !copy[track][bar]
        copy[track][bar] = next
        _songBlocks.value = copy
        _selectedBar.value = bar
        NativeBridge.setSongBlock(track, bar, next)
    }

    fun selectBar(bar: Int) { _selectedBar.value = if (_selectedBar.value == bar) -1 else bar }
    fun closeBarMenu() { _selectedBar.value = -1 }

    fun copySelectedBar() {
        val b = _selectedBar.value
        if (b < 0 || b >= 8) return
        _copiedBar.value = List(4) { tr -> _songBlocks.value[tr][b] }
    }

    fun pasteToSelectedBar() {
        val b = _selectedBar.value
        val src = _copiedBar.value ?: return
        if (b < 0 || b >= 8) return
        val copy = _songBlocks.value.map { it.toMutableList() }.toMutableList()
        for (tr in 0..3) {
            copy[tr][b] = src[tr]
            NativeBridge.setSongBlock(tr, b, src[tr])
        }
        _songBlocks.value = copy
    }

    fun clearSelectedBar() {
        val b = _selectedBar.value
        if (b < 0 || b >= 8) return
        val copy = _songBlocks.value.map { it.toMutableList() }.toMutableList()
        for (tr in 0..3) {
            copy[tr][b] = false
            NativeBridge.setSongBlock(tr, b, false)
        }
        _songBlocks.value = copy
    }

    fun toggleRollCell(step: Int, midi: Int) {
        val curr = _roll.value.toMutableList()
        undoStack.addLast(curr.toList())
        if (undoStack.size > 20) undoStack.removeFirst()
        val pm = _pmDrawMode.value
        val existing = curr[step]
        val next = if (existing.midi == midi && existing.palmMute == pm) RollCell(0, false) else RollCell(midi, pm)
        curr[step] = next
        _roll.value = curr
        NativeBridge.setRollStep(step, next.midi, next.palmMute)
        if (next.midi > 0 && _previewOn.value) NativeBridge.triggerPowerChord(next.midi, next.palmMute)
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val prev = undoStack.removeLast()
        _roll.value = prev
        prev.forEachIndexed { s, c -> NativeBridge.setRollStep(s, c.midi, c.palmMute) }
    }

    fun clearRoll() {
        applyRoll(List(32) { RollCell(0, false) })
    }

    fun selectPreset(id: Int) { _drumPreset.value = id; _drumGrid.value = presetGrid(id); NativeBridge.setDrumPreset(id) }
    fun toggleDrumStep(ch: Int, step: Int) {
        val copy = _drumGrid.value.map { it.toMutableList() }.toMutableList()
        val next = !copy[ch][step]
        copy[ch][step] = next
        _drumGrid.value = copy
        NativeBridge.setDrumStep(ch, step, next)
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
