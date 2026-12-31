#pragma once
#include <oboe/Oboe.h>
#include <android/asset_manager.h>
#include <algorithm>
#include <array>
#include <atomic>
#include <memory>
#include "DrumSequencer.h"
#include "PowerChordSynth.h"

class PopPunkAudioEngine : public oboe::AudioStreamDataCallback {
public:
    static constexpr int kRollSteps = 32; // 4 bars x 8 eighth-notes

    PopPunkAudioEngine() {
        // Default Pop Punk Piano Roll riff: C5 -> G5 -> A5 -> F5 (open downbeat + palm mute chugs)
        int defaultMidi[4] = {48, 43, 45, 41};
        for (int s = 0; s < kRollSteps; ++s) {
            rollMidi_[s].store(defaultMidi[s / 8]);
            rollPm_[s].store((s % 8) != 0 && (s % 8) != 4);
        }
    }
    bool start();
    void stop();
    void initAssets(AAssetManager* mgr) {
        drums_.loadSamples(mgr);
        guitar_.loadSamples(mgr);
    }
    void setPlaying(bool p);
    void rewind();
    void setBpm(float bpm) { drums_.setBpm(bpm); }
    void setMasterVolume(float v) { masterVol_.store(v); }
    void setDrumVolume(float v) { drumVol_.store(v); }
    void setGuitarVolume(float v) { guitarVol_.store(v); }
    void setDrumPan(float p) { drumPan_.store(std::clamp(p, -1.f, 1.f)); }
    void setGuitarPan(float p) { guitarPan_.store(std::clamp(p, -1.f, 1.f)); }
    void setDrumMute(bool m) { drumMute_.store(m); }
    void setGuitarMute(bool m) { guitarMute_.store(m); }
    void setGuitarDrive(float d) { guitar_.setDrive(d); }
    void setGuitarTone(float t) { guitar_.setTone(t); }
    void setDrumStep(int ch, int step, bool on) { drums_.setStep(ch, step, on); }
    void setDrumPreset(int id) { drums_.loadPreset(id); }
    void setRollStep(int step, int midi, bool pm) {
        if (step >= 0 && step < kRollSteps) {
            rollMidi_[step].store(midi);
            rollPm_[step].store(pm);
        }
    }
    void triggerPowerChord(int midi, bool pm) { guitar_.noteOn(midi, pm); }
    void releasePowerChord() { guitar_.noteOff(); }
    int getCurrentStep() const { return drums_.getCurrentStep(); }
    int getCurrentBar() const { return drums_.getCurrentBar(); }
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void* data, int32_t frames) override;

private:
    std::shared_ptr<oboe::AudioStream> stream_;
    DrumSequencer drums_;
    PowerChordSynth guitar_;
    std::atomic<bool> playing_{false}, drumMute_{false}, guitarMute_{false};
    std::atomic<float> masterVol_{0.85f}, drumVol_{0.82f}, guitarVol_{0.78f};
    std::atomic<float> drumPan_{0.0f}, guitarPan_{0.0f};
    std::array<std::atomic<int>, kRollSteps> rollMidi_{};
    std::array<std::atomic<bool>, kRollSteps> rollPm_{};
};
