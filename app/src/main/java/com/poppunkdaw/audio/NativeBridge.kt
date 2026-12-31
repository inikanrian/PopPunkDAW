package com.poppunkdaw.audio
import android.content.res.AssetManager
object NativeBridge {
    init { System.loadLibrary("poppunkdaw") }
    external fun initAssets(assetManager: AssetManager)
    external fun startEngine(): Boolean
    external fun stopEngine()
    external fun setPlaying(playing: Boolean)
    external fun setBpm(bpm: Float)
    external fun setMasterVolume(volume: Float)
    external fun setDrumVolume(volume: Float)
    external fun setGuitarVolume(volume: Float)
    external fun setDrumStep(channel: Int, step: Int, enabled: Boolean)
    external fun setDrumPreset(id: Int)
    external fun setAutoChords(enabled: Boolean)
    external fun setPalmMute(enabled: Boolean)
    external fun setChordSlot(slot: Int, midiNote: Int)
    external fun triggerPowerChord(midiNote: Int, palmMute: Boolean)
    external fun releasePowerChord()
    external fun getCurrentStep(): Int
    external fun getCurrentBar(): Int
}
