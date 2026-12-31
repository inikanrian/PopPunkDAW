package com.poppunkdaw.state
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.poppunkdaw.audio.NativeBridge
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

val CHORD_OPTIONS = listOf(
    "C5" to 48, "D5" to 50, "E5" to 40, "F5" to 41,
    "G5" to 43, "A5" to 45, "B5" to 47, "C#5" to 49, "OFF" to 0
)

class DawViewModel : ViewModel() {
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying = _isPlaying.asStateFlow()
    private val _bpm = MutableStateFlow(140f)
    val bpm = _bpm.asStateFlow()
    private val _palmMute = MutableStateFlow(false)
    val palmMute = _palmMute.asStateFlow()
    private val _autoChords = MutableStateFlow(true)
    val autoChords = _autoChords.asStateFlow()
    private val _currentStep = MutableStateFlow(0)
    val currentStep = _currentStep.asStateFlow()
    private val _currentBar = MutableStateFlow(0)
    val currentBar = _currentBar.asStateFlow()
    private val _drumVol = MutableStateFlow(0.82f)
    val drumVol = _drumVol.asStateFlow()
    private val _guitarVol = MutableStateFlow(0.78f)
    val guitarVol = _guitarVol.asStateFlow()
    private val _drumPreset = MutableStateFlow(0)
    val drumPreset = _drumPreset.asStateFlow()

    private val _grid = MutableStateFlow(presetGrid(0))
    val grid = _grid.asStateFlow()
    private val _chordSlots = MutableStateFlow(listOf(0, 4, 5, 3))
    val chordSlots = _chordSlots.asStateFlow()

    init {
        viewModelScope.launch {
            while (true) {
                if (_isPlaying.value) {
                    _currentStep.value = NativeBridge.getCurrentStep()
                    _currentBar.value = NativeBridge.getCurrentBar()
                }
                delay(35)
            }
        }
    }

    fun togglePlay() {
        val next = !_isPlaying.value
        _isPlaying.value = next
        NativeBridge.setPlaying(next)
    }
    fun changeBpm(delta: Float) {
        val next = (_bpm.value + delta).coerceIn(80f, 240f)
        _bpm.value = next
        NativeBridge.setBpm(next)
    }
    fun togglePalmMute() {
        val next = !_palmMute.value
        _palmMute.value = next
        NativeBridge.setPalmMute(next)
    }
    fun toggleAutoChords() {
        val next = !_autoChords.value
        _autoChords.value = next
        NativeBridge.setAutoChords(next)
    }
    fun setDrumVolume(v: Float) { _drumVol.value = v; NativeBridge.setDrumVolume(v) }
    fun setGuitarVolume(v: Float) { _guitarVol.value = v; NativeBridge.setGuitarVolume(v) }
    fun selectPreset(id: Int) {
        _drumPreset.value = id
        _grid.value = presetGrid(id)
        NativeBridge.setDrumPreset(id)
    }
    fun toggleStep(ch: Int, step: Int) {
        val copy = _grid.value.map { it.toMutableList() }.toMutableList()
        val next = !copy[ch][step]
        copy[ch][step] = next
        _grid.value = copy
        NativeBridge.setDrumStep(ch, step, next)
    }
    fun cycleChordSlot(slot: Int) {
        val copy = _chordSlots.value.toMutableList()
        val nextIdx = (copy[slot] + 1) % CHORD_OPTIONS.size
        copy[slot] = nextIdx
        _chordSlots.value = copy
        NativeBridge.setChordSlot(slot, CHORD_OPTIONS[nextIdx].second)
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
