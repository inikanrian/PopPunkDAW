#pragma once
#include <oboe/Oboe.h>
#include <android/asset_manager.h>
#include <algorithm>
#include <array>
#include <atomic>
#include <memory>
#include "DrumSequencer.h"
#include "PowerChordSynth.h"

class PopPunkAudioEngine : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    static constexpr int kRollSteps = 32; // 4 bars x 8 eighth-notes (repeats across 8-bar song)
    static constexpr int kSongBars = 8;

    PopPunkAudioEngine() {
        int defaultMidi[4] = {48, 43, 45, 41}; // C5 G5 A5 F5
        for (int s = 0; s < kRollSteps; ++s) {
            rollMidi_[s].store(defaultMidi[s / 8]);
            rollPm_[s].store((s % 8) != 0 && (s % 8) != 4);
        }
        // Default 8-bar Pop Punk arrangement (like FL Studio Mobile blocks!)
        // Intro (bar 0): Guitar only | Verse (1-2): Drums + Guitar + Bass | Pre (3): Drums + Guitar
        // Chorus (4-5): ALL + Crash | Breakdown (6): Drums + Guitar | Outro (7): ALL
        bool d[8] = {0,1,1,1, 1,1,1,1};
        bool g[8] = {1,1,1,1, 1,1,1,1};
        bool b[8] = {0,1,1,0, 1,1,0,1};
        bool c[8] = {0,0,0,0, 1,1,0,1};
        for (int i = 0; i < 8; ++i) {
            blockActive_[0][i].store(d[i]);
            blockActive_[1][i].store(g[i]);
            blockActive_[2][i].store(b[i]);
            blockActive_[3][i].store(c[i]);
        }
    }

    bool start();
    void stop();
    void initAssets(AAssetManager* mgr) { drums_.loadSamples(mgr); guitar_.loadSamples(mgr); }
    void setPlaying(bool p);
    void rewind() { drums_.reset(); }
    void setBpm(float bpm) { drums_.setBpm(bpm); }

    void setMasterVolume(float v) { masterVol_.store(v); }
    void setDrumVolume(float v) { drumVol_.store(v); }
    void setGuitarVolume(float v) { guitarVol_.store(v); }
    void setBassVolume(float v) { bassVol_.store(v); }
    void setDrumPan(float p) { drumPan_.store(std::clamp(p, -1.f, 1.f)); }
    void setGuitarPan(float p) { guitarPan_.store(std::clamp(p, -1.f, 1.f)); }
    void setBassPan(float p) { bassPan_.store(std::clamp(p, -1.f, 1.f)); }
    void setSoloTrack(int trackId) { soloTrack_.store(trackId); } // -1=none, 0=drums, 1=guitar, 2=bass

    void setGuitarDrive(float d) { guitar_.setDrive(d); }
    void setGuitarTone(float t) { guitar_.setTone(t); }
    void setReverbMix(float m) { reverbMix_.store(std::clamp(m, 0.f, 0.6f)); }
    void setGateOn(bool on) { guitar_.setGateOn(on); }
    void setBassBoostOn(bool on) { guitar_.setBassBoostOn(on); }
    void setDelayOn(bool on) { delayOn_.store(on); }

    void setDrumStep(int ch, int step, bool on) { drums_.setStep(ch, step, on); }
    void setDrumPreset(int id) { drums_.loadPreset(id); }
    void setSongBlock(int track, int bar, bool on) {
        if (track >= 0 && track < 4 && bar >= 0 && bar < kSongBars)
            blockActive_[track][bar].store(on);
    }
    void setRollStep(int step, int midi, bool pm) {
        if (step >= 0 && step < kRollSteps) {
            rollMidi_[step].store(midi);
            rollPm_[step].store(pm);
        }
    }
    void triggerPowerChord(int midi, bool pm) { guitar_.noteOn(midi, pm); guitar_.bassNoteOn(midi); }
    void releasePowerChord() { guitar_.noteOff(); }

    int getCurrentStep() const { return drums_.getCurrentStep(); }
    int getCurrentBar() const { return drums_.getCurrentBar(); }
    int getSampleRate() const { return currentSr_.load(); }
    bool isStreamRunning() const { return streamRunning_.load(); }

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void* data, int32_t frames) override;
    void onErrorAfterClose(oboe::AudioStream*, oboe::Result error) override;

private:
    std::shared_ptr<oboe::AudioStream> stream_;
    DrumSequencer drums_;
    PowerChordSynth guitar_;

    // Simple fixed-size circular delay line (slapback / room reverb feel)
    std::array<float, 16384> delayBuf_{};
    size_t delayIdx_ = 0;

    std::atomic<bool> playing_{false}, streamRunning_{false}, delayOn_{false};
    std::atomic<int> soloTrack_{-1}, currentSr_{0};
    std::atomic<float> masterVol_{0.85f}, drumVol_{0.82f}, guitarVol_{0.78f}, bassVol_{0.75f};
    std::atomic<float> drumPan_{0.0f}, guitarPan_{0.0f}, bassPan_{0.0f}, reverbMix_{0.18f};
    std::array<std::atomic<int>, kRollSteps> rollMidi_{};
    std::array<std::atomic<bool>, kRollSteps> rollPm_{};
    std::array<std::array<std::atomic<bool>, kSongBars>, 4> blockActive_{};
};
