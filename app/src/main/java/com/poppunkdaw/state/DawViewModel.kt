package com.poppunkdaw.state
import androidx.lifecycle.ViewModel
import com.poppunkdaw.audio.NativeBridge
import com.poppunkdaw.model.defaultPopPunkTracks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class DawViewModel : ViewModel() {
    private val _tracks = MutableStateFlow(defaultPopPunkTracks)
    val tracks = _tracks.asStateFlow()
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying = _isPlaying.asStateFlow()
    private val _bpm = MutableStateFlow(140f)
    val bpm = _bpm.asStateFlow()
    private val _palmMute = MutableStateFlow(false)
    val palmMute = _palmMute.asStateFlow()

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
    fun togglePalmMute() { _palmMute.value = !_palmMute.value }
    fun setTrackVolume(id: String, vol: Float) {
        _tracks.value = _tracks.value.map { if (it.id == id) it.copy(volume = vol) else it }
        when (id) {
            "master" -> NativeBridge.setMasterVolume(vol)
            "drums" -> NativeBridge.setDrumVolume(vol)
            "guitar" -> NativeBridge.setGuitarVolume(vol)
        }
    }
}
