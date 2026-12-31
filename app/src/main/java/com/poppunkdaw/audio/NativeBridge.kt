package com.poppunkdaw.audio
import android.content.res.AssetManager
object NativeBridge {
    init { System.loadLibrary("poppunkdaw") }
    external fun initAssets(assetManager: AssetManager)
    external fun startEngine(): Boolean
    external fun stopEngine()
    external fun setPlaying(playing: Boolean)
    external fun rewind()
    external fun setBpm(bpm: Float)
    external fun setLowLatencyMode(on: Boolean)
    external fun isLowLatencyMode(): Boolean
    external fun setMasterVolume(volume: Float)
    external fun setDrumVolume(volume: Float)
    external fun setGuitarVolume(volume: Float)
    external fun setBassVolume(volume: Float)
    external fun setDrumPan(pan: Float)
    external fun setGuitarPan(pan: Float)
    external fun setBassPan(pan: Float)
    external fun setSoloTrack(trackId: Int)

    external fun loadSamplerWav(path: String): Boolean
    external fun clearSamplerWav()
    external fun setSamplerPitch(semitones: Float)
    external fun setSamplerFine(cents: Float)
    external fun setSamplerAttack(sec: Float)
    external fun setSamplerDecay(sec: Float)
    external fun setSamplerSustain(level: Float)
    external fun setSamplerRelease(sec: Float)
    external fun setSamplerReverse(on: Boolean)
    external fun setSamplerLoop(on: Boolean)
    external fun setSamplerMono(on: Boolean)
    external fun setSamplerCutoff(cutoff: Float)
    external fun setSamplerReso(reso: Float)
    external fun setSynthMode(mode: Int)

    external fun setGuitarDrive(drive: Float)
    external fun setGuitarTone(tone: Float)
    external fun setReverbMix(mix: Float)
    external fun setGateOn(on: Boolean)
    external fun setBassBoostOn(on: Boolean)
    external fun setDelayOn(on: Boolean)
    external fun setChorusOn(on: Boolean)
    external fun setSoftClipOn(on: Boolean)
    external fun setLimiterOn(on: Boolean)
    external fun setEqLow(value: Float)
    external fun setEqMid(value: Float)
    external fun setEqHigh(value: Float)

    external fun setDrumStep(channel: Int, step: Int, enabled: Boolean)
    external fun setDrumPreset(id: Int)
    external fun loadCustomDrumSample(channel: Int, path: String): Boolean
    external fun clearCustomDrumSample(channel: Int)
    external fun setSongBlock(track: Int, bar: Int, enabled: Boolean)
    external fun setPolyNote(step: Int, midi: Int, length: Int, palmMute: Boolean)
    external fun clearPolyRoll()
    external fun triggerPolyNote(midi: Int, palmMute: Boolean, lengthSteps: Int)
    external fun setRollStep(step: Int, midiNote: Int, palmMute: Boolean)
    external fun triggerPowerChord(midiNote: Int, palmMute: Boolean)
    external fun releasePowerChord()
    external fun renderSongToWav(outPath: String, sampleRate: Int): Boolean
    external fun getExportProgress(): Int
    external fun cancelExport()
    external fun getCurrentStep(): Int
    external fun getCurrentBar(): Int
    external fun getSampleRate(): Int
    external fun isStreamRunning(): Boolean
}
