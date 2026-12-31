package com.poppunkdaw.state
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.poppunkdaw.audio.NativeBridge
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class DawTab { TRACKS, PIANO_ROLL, DRUMS }

val ROLL_NOTES = listOf(
    "B5" to 47, "A5" to 45, "G5" to 43, "F5" to 41,
    "E5" to 40, "D5" to 50, "C#5" to 49, "C5" to 48
)

data class RollCell(val midi: Int = 0, val palmMute: Boolean = false)

class DawViewModel : ViewModel() {
    private val _tab = MutableStateFlow(DawTab.TRACKS)
    val tab = _tab.asStateFlow()
    private val _showFx = MutableStateFlow(false)
    val showFx = _showFx.asStateFlow()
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

    // Mixer
    private val _masterVol = MutableStateFlow(0.85f)
    val masterVol = _masterVol.asStateFlow()
    private val _drumVol = MutableStateFlow(0.82f)
    val drumVol = _drumVol.asStateFlow()
    private val _guitarVol = MutableStateFlow(0.78f)
    val guitarVol = _guitarVol.asStateFlow()
    private val _bassVol = MutableStateFlow(0.75f)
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
    private val _guitarDrive = MutableStateFlow(8.5f)
    val guitarDrive = _guitarDrive.asStateFlow()
    private val _guitarTone = MutableStateFlow(0.65f)
    val guitarTone = _guitarTone.asStateFlow()
    private val _reverbMix = MutableStateFlow(0.18f)
    val reverbMix = _reverbMix.asStateFlow()
    private val _gateOn = MutableStateFlow(false)
    val gateOn = _gateOn.asStateFlow()
    private val _bassBoostOn = MutableStateFlow(false)
    val bassBoostOn = _bassBoostOn.asStateFlow()
    private val _delayOn = MutableStateFlow(false)
    val delayOn = _delayOn.asStateFlow()

    // 8-Bar Song Arrangement Blocks (0=Drums, 1=Guitar, 2=Bass, 3=Crash)
    private val _songBlocks = MutableStateFlow(
        listOf(
            listOf(false, true, true, true, true, true, true, true),
            listOf(true,  true, true, true, true, true, true, true),
            listOf(false, true, true, false, true, true, false, true),
            listOf(false, false, false, false, true, true, false, true)
        )
    )
    val songBlocks = _songBlocks.asStateFlow()

    // Drums & 32-step Piano Roll
    private val _drumPreset = MutableStateFlow(0)
    val drumPreset = _drumPreset.asStateFlow()
    private val _drumGrid = MutableStateFlow(presetGrid(0))
    val drumGrid = _drumGrid.asStateFlow()
    private val _roll = MutableStateFlow(defaultRoll())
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
    fun togglePmDraw() { _pmDrawMode.value = !_pmDrawMode.value }
    fun togglePreview() { _previewOn.value = !_previewOn.value }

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
        NativeBridge.setSongBlock(track, bar, next)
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
        undoStack.addLast(_roll.value.toList())
        _roll.value = List(32) { RollCell(0, false) }
        for (s in 0 until 32) NativeBridge.setRollStep(s, 0, false)
    }

    fun selectPreset(id: Int) { _drumPreset.value = id; _drumGrid.value = presetGrid(id); NativeBridge.setDrumPreset(id) }
    fun toggleDrumStep(ch: Int, step: Int) {
        val copy = _drumGrid.value.map { it.toMutableList() }.toMutableList()
        val next = !copy[ch][step]
        copy[ch][step] = next
        _drumGrid.value = copy
        NativeBridge.setDrumStep(ch, step, next)
    }

    private fun defaultRoll(): List<RollCell> {
        val prog = listOf(48, 43, 45, 41)
        return List(32) { s -> RollCell(prog[s / 8], (s % 8) != 0 && (s % 8) != 4) }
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
