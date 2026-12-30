#pragma once
#include <oboe/Oboe.h>
#include <atomic>
#include <memory>
#include "DrumSequencer.h"
#include "PowerChordSynth.h"

class PopPunkAudioEngine : public oboe::AudioStreamDataCallback {
public:
    bool start();
    void stop();
    void setPlaying(bool p);
    void setBpm(float bpm) { drums_.setBpm(bpm); }
    void setMasterVolume(float v) { masterVol_.store(v); }
    void setDrumVolume(float v) { drumVol_.store(v); }
    void setGuitarVolume(float v) { guitarVol_.store(v); }
    void setDrumStep(int ch, int step, bool on) { drums_.setStep(ch, step, on); }
    void triggerPowerChord(int midi, bool pm) { guitar_.noteOn(midi, pm); }
    void releasePowerChord() { guitar_.noteOff(); }
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void* data, int32_t frames) override;
private:
    std::shared_ptr<oboe::AudioStream> stream_;
    DrumSequencer drums_;
    PowerChordSynth guitar_;
    std::atomic<bool> playing_{false};
    std::atomic<float> masterVol_{0.85f}, drumVol_{0.8f}, guitarVol_{0.75f};
};
