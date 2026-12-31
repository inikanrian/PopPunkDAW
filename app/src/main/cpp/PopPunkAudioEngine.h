#pragma once
#include <oboe/Oboe.h>
#include <android/asset_manager.h>
#include <array>
#include <atomic>
#include <memory>
#include "DrumSequencer.h"
#include "PowerChordSynth.h"

class PopPunkAudioEngine : public oboe::AudioStreamDataCallback {
public:
    PopPunkAudioEngine() {
        chords_[0].store(48); chords_[1].store(43); chords_[2].store(45); chords_[3].store(41);
    }
    bool start();
    void stop();
    void initAssets(AAssetManager* mgr) { drums_.loadSamples(mgr); }
    void setPlaying(bool p);
    void setBpm(float bpm) { drums_.setBpm(bpm); }
    void setMasterVolume(float v) { masterVol_.store(v); }
    void setDrumVolume(float v) { drumVol_.store(v); }
    void setGuitarVolume(float v) { guitarVol_.store(v); }
    void setDrumStep(int ch, int step, bool on) { drums_.setStep(ch, step, on); }
    void setDrumPreset(int id) { drums_.loadPreset(id); }
    void setAutoChords(bool on) { autoChords_.store(on); }
    void setPalmMute(bool pm) { autoPalmMute_.store(pm); }
    void setChordSlot(int slot, int midi) { if (slot >= 0 && slot < 4) chords_[slot].store(midi); }
    void triggerPowerChord(int midi, bool pm) { guitar_.noteOn(midi, pm); }
    void releasePowerChord() { guitar_.noteOff(); }
    int getCurrentStep() const { return drums_.getCurrentStep(); }
    int getCurrentBar() const { return drums_.getCurrentBar(); }
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void* data, int32_t frames) override;

private:
    std::shared_ptr<oboe::AudioStream> stream_;
    DrumSequencer drums_;
    PowerChordSynth guitar_;
    std::atomic<bool> playing_{false}, autoChords_{true}, autoPalmMute_{false};
    std::atomic<float> masterVol_{0.85f}, drumVol_{0.82f}, guitarVol_{0.78f};
    std::array<std::atomic<int>, 4> chords_{};
};
