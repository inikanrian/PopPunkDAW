#pragma once
#include <oboe/Oboe.h>
#include <android/asset_manager.h>
#include <algorithm>
#include <array>
#include <atomic>
#include <cstdint>
#include <memory>
#include "DrumSequencer.h"
#include "PowerChordSynth.h"

class PopPunkAudioEngine : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    static constexpr int kRollSteps = 32;
    static constexpr int kRollNotes = 25;
    static constexpr int kBaseMidi  = 48;
    static constexpr int kSongBars  = 8;

    PopPunkAudioEngine() {
        int roots[4] = {48, 55, 57, 53};
        for (int b = 0; b < 4; ++b) {
            int r = roots[b];
            for (int st = 0; st < 8; ++st) {
                int s = b * 8 + st;
                if (st == 1 || st == 5) continue;
                bool pm = (st != 0 && st != 4);
                int len = (st == 0 || st == 4) ? 2 : 1;
                setPolyNote(s, r, len, pm);
                setPolyNote(s, r + 7, len, pm);
                setPolyNote(s, r + 12, len, pm);
            }
        }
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
    void rewind() { drums_.reset(); guitar_.releaseAll(); }
    void setBpm(float bpm) { drums_.setBpm(bpm); }

    void setLowLatencyMode(bool on);
    bool isLowLatencyMode() const { return lowLatencyMode_.load(); }

    void setMasterVolume(float v) { masterVol_.store(v); }
    void setDrumVolume(float v)   { drumVol_.store(v); }
    void setGuitarVolume(float v) { guitarVol_.store(v); }
    void setBassVolume(float v)   { bassVol_.store(v); }
    void setDrumPan(float p)      { drumPan_.store(std::clamp(p, -1.f, 1.f)); }
    void setGuitarPan(float p)    { guitarPan_.store(std::clamp(p, -1.f, 1.f)); }
    void setBassPan(float p)      { bassPan_.store(std::clamp(p, -1.f, 1.f)); }
    void setSoloTrack(int id)     { soloTrack_.store(id); }

    // DW Sampler
    bool loadSamplerWav(const char* path) { return guitar_.loadSamplerWav(path); }
    void clearSamplerWav() { guitar_.clearSamplerWav(); }
    void setSamplerPitch(float st)     { guitar_.setPitchOffset(st); }
    void setSamplerFine(float c)       { guitar_.setFineTune(c); }
    void setSamplerAttack(float s)     { guitar_.setAttack(s); }
    void setSamplerDecay(float s)      { guitar_.setDecay(s); }
    void setSamplerSustain(float l)    { guitar_.setSustain(l); }
    void setSamplerRelease(float s)    { guitar_.setRelease(s); }
    void setSamplerReverse(bool on)    { guitar_.setReverse(on); }
    void setSamplerLoop(bool on)       { guitar_.setLoop(on); }
    void setSamplerMono(bool on)       { guitar_.setMono(on); }
    void setSamplerCutoff(float c)     { guitar_.setFilterCutoff(c); }
    void setSamplerReso(float r)       { guitar_.setFilterReso(r); }
    void setSynthMode(int mode)        { guitar_.setSynthMode(mode); }

    // Full Honeydew FX Rack
    void setGuitarDrive(float d)   { guitarDriveCache_.store(d); guitar_.setDrive(d); }
    void setGuitarTone(float t)    { guitarToneCache_.store(t); guitar_.setTone(t); }
    void setReverbMix(float m)     { reverbMix_.store(std::clamp(m, 0.f, 0.6f)); }
    void setGateOn(bool on)        { gateOnCache_.store(on); guitar_.setGateOn(on); }
    void setBassBoostOn(bool on)   { bassBoostCache_.store(on); guitar_.setBassBoostOn(on); }
    void setDelayOn(bool on)       { delayOn_.store(on); }
    void setChorusOn(bool on)      { chorusOn_.store(on); }
    void setSoftClipOn(bool on)    { softClipOn_.store(on); }
    void setLimiterOn(bool on)     { limiterOn_.store(on); }
    void setEqLow(float v)         { eqLow_.store(std::clamp(v, 0.f, 2.f)); }
    void setEqMid(float v)         { eqMid_.store(std::clamp(v, 0.f, 2.f)); }
    void setEqHigh(float v)        { eqHigh_.store(std::clamp(v, 0.f, 2.f)); }

    void setDrumStep(int ch, int step, bool on) { drums_.setStep(ch, step, on); }
    void setDrumPreset(int id) { drums_.loadPreset(id); }
    bool loadCustomDrumSample(int ch, const char* path) { return drums_.loadCustomSample(ch, path); }
    void clearCustomDrumSample(int ch) { drums_.clearCustomSample(ch); }

    void setSongBlock(int track, int bar, bool on) {
        if (track >= 0 && track < 4 && bar >= 0 && bar < kSongBars)
            blockActive_[track][bar].store(on);
    }
    void setPolyNote(int step, int midi, int length, bool pm) {
        int nIdx = midi - kBaseMidi;
        if (step < 0 || step >= kRollSteps || nIdx < 0 || nIdx >= kRollNotes) return;
        polyLen_[nIdx][step].store(static_cast<uint8_t>(std::clamp(length, 0, 8)));
        polyPm_[nIdx][step].store(pm);
    }
    void clearPolyRoll() {
        for (int n = 0; n < kRollNotes; ++n)
            for (int s = 0; s < kRollSteps; ++s)
                polyLen_[n][s].store(0);
    }
    void setRollStep(int step, int midi, bool pm) {
        if (step < 0 || step >= kRollSteps) return;
        for (int n = 0; n < kRollNotes; ++n) polyLen_[n][step].store(0);
        if (midi > 0) setPolyNote(step, midi, 1, pm);
    }
    void triggerPolyNote(int midi, bool pm, int lenSteps) {
        float sr = currentSr_.load() > 0 ? static_cast<float>(currentSr_.load()) : 48000.f;
        int stepSamples = static_cast<int>((sr * 60.0f) / (drums_.getBpm() * 2.0f));
        guitar_.triggerNote(midi, pm, stepSamples * std::max(1, lenSteps));
    }
    void triggerPowerChord(int midi, bool pm) { guitar_.noteOn(midi, pm); guitar_.bassNoteOn(midi); }
    void releasePowerChord() { guitar_.noteOff(); }

    bool renderSongToWav(const char* outPath, int sampleRate);
    int getExportProgress() const { return exportProgress_.load(); }
    void cancelExport() { exportCancel_.store(true); }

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

    std::array<float, 16384> delayBuf_{};
    std::array<float, 2048> chorusBuf_{};
    size_t delayIdx_ = 0, chorusIdx_ = 0;
    float chorusLfo_ = 0.f;
    float eqLowL_ = 0.f, eqHighL_ = 0.f, eqLowR_ = 0.f, eqHighR_ = 0.f;
    int delaySleepFrames_ = 0;

    std::atomic<bool> playing_{false}, streamRunning_{false}, delayOn_{false};
    std::atomic<bool> chorusOn_{false}, softClipOn_{true}, limiterOn_{true};
    std::atomic<bool> lowLatencyMode_{false}, exportCancel_{false};
    std::atomic<int> exportProgress_{0}, soloTrack_{-1}, currentSr_{0};

    std::atomic<float> masterVol_{0.85f}, drumVol_{0.82f}, guitarVol_{0.80f}, bassVol_{0.76f};
    std::atomic<float> drumPan_{0.0f}, guitarPan_{0.0f}, bassPan_{0.0f}, reverbMix_{0.16f};
    std::atomic<float> eqLow_{1.0f}, eqMid_{1.0f}, eqHigh_{1.0f};
    std::atomic<float> guitarDriveCache_{7.5f}, guitarToneCache_{0.68f};
    std::atomic<bool> gateOnCache_{false}, bassBoostCache_{true};

    std::array<std::array<std::atomic<uint8_t>, kRollSteps>, kRollNotes> polyLen_{};
    std::array<std::array<std::atomic<bool>, kRollSteps>, kRollNotes> polyPm_{};
    std::array<std::array<std::atomic<bool>, kSongBars>, 4> blockActive_{};
};
