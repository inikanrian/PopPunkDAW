package com.poppunkdaw.audio
object NativeBridge {
    init { System.loadLibrary("poppunkdaw") }
    external fun startEngine(): Boolean
    external fun stopEngine()
    external fun setPlaying(playing: Boolean)
    external fun setBpm(bpm: Float)
    external fun setMasterVolume(volume: Float)
    external fun setDrumVolume(volume: Float)
    external fun setGuitarVolume(volume: Float)
    external fun setDrumStep(channel: Int, step: Int, enabled: Boolean)
    external fun triggerPowerChord(midiNote: Int, palmMute: Boolean)
    external fun releasePowerChord()
}
