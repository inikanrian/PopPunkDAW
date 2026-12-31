#pragma once
#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <mutex>
#include "WavLoader.h"

class DrumSequencer {
public:
    static constexpr int kSteps = 16;
    static constexpr int kChannels = 4;
    static constexpr int kSongBars = 8;

    DrumSequencer() { loadPreset(0); }
    void setSampleRate(float sr) { sampleRate_ = sr > 0.f ? sr : 48000.f; }
    void setBpm(float bpm) { bpm_.store(std::clamp(bpm, 80.f, 240.f)); }
    float getBpm() const { return bpm_.load(); }

    void setStep(int ch, int step, bool on) {
        if (ch >= 0 && ch < kChannels && step >= 0 && step < kSteps) pattern_[ch][step].store(on);
    }
    bool getStep(int ch, int step) const {
        if (ch >= 0 && ch < kChannels && step >= 0 && step < kSteps) return pattern_[ch][step].load();
        return false;
    }

    void loadSamples(AAssetManager* mgr) {
        std::lock_guard<std::mutex> lk(sampleMutex_);
        samples_[0] = loadWavFromAssets(mgr, "samples/drums/kick.wav");
        samples_[1] = loadWavFromAssets(mgr, "samples/drums/snare.wav");
        samples_[2] = loadWavFromAssets(mgr, "samples/drums/hat.wav");
        samples_[3] = loadWavFromAssets(mgr, "samples/drums/crash.wav");
    }

    bool loadCustomSample(int ch, const char* path) {
        if (ch < 0 || ch >= kChannels || !path) return false;
        WavSample loaded = loadWavFromFile(path);
        if (!loaded.loaded()) return false;
        std::lock_guard<std::mutex> lk(sampleMutex_);
        samples_[ch] = std::move(loaded);
        playPos_[ch] = 9999999;
        return true;
    }

    void clearCustomSample(int ch) {
        if (ch < 0 || ch >= kChannels) return;
        std::lock_guard<std::mutex> lk(sampleMutex_);
        samples_[ch].data.clear();
        playPos_[ch] = 9999999;
    }

    void copyPatternAndSamplesTo(DrumSequencer& dst) const {
        dst.sampleRate_ = sampleRate_;
        dst.bpm_.store(bpm_.load());
        for (int c = 0; c < kChannels; ++c)
            for (int s = 0; s < kSteps; ++s)
                dst.pattern_[c][s].store(pattern_[c][s].load());
        std::lock_guard<std::mutex> lk(sampleMutex_);
        dst.samples_ = samples_;
    }

    void reset() { counter_ = 0.0; stepDue_ = true; step_.store(0); bar_.store(0); playPos_.fill(9999999); }
    int getCurrentStep() const { return step_.load(); }
    int getCurrentBar() const { return bar_.load(); }

    void loadPreset(int preset) {
        static const bool presets[3][4][16] = {
            { {1,0,0,0, 0,0,0,1, 1,0,1,0, 0,0,0,0},
              {0,0,0,0, 1,0,0,0, 0,0,0,0, 1,0,0,1},
              {1,0,1,0, 1,0,1,0, 1,0,1,0, 1,0,1,0},
              {1,0,0,0, 0,0,0,0, 0,0,0,0, 0,0,0,0} },
            { {1,0,0,1, 0,0,1,0, 1,0,0,1, 0,0,0,0},
              {0,0,1,0, 0,1,0,0, 0,0,1,0, 0,1,0,1},
              {1,1,1,1, 1,1,1,1, 1,1,1,1, 1,1,1,1},
              {1,0,0,0, 0,0,0,0, 1,0,0,0, 0,0,0,0} },
            { {1,0,1,0, 0,0,0,0, 0,0,1,0, 0,0,0,0},
              {0,0,0,0, 0,0,0,0, 1,0,0,0, 0,0,0,0},
              {1,0,0,0, 1,0,0,0, 1,0,0,0, 1,0,0,0},
              {1,0,0,0, 0,0,0,0, 1,0,0,0, 0,0,0,0} }
        };
        int p = std::clamp(preset, 0, 2);
        for (int c = 0; c < 4; ++c)
            for (int i = 0; i < 16; ++i)
                pattern_[c][i].store(presets[p][c][i]);
    }

    bool advance(bool playDrums, bool playRideCrash, float& outSample) {
        bool triggered = false;
        double sp16 = (sampleRate_ * 60.0) / (bpm_.load() * 4.0);
        if (stepDue_) {
            stepDue_ = false;
            if (playDrums) trig(step_.load(), playRideCrash);
            triggered = true;
        }
        counter_ += 1.0;
        if (counter_ >= sp16) {
            counter_ -= sp16;
            int nextStep = (step_.load() + 1) % 16;
            step_.store(nextStep);
            if (nextStep == 0) bar_.store((bar_.load() + 1) % kSongBars);
            stepDue_ = true;
        }

        float m = 0.f;
        std::unique_lock<std::mutex> lk(sampleMutex_, std::try_to_lock);
        bool haveSamples = lk.owns_lock();
        if (haveSamples) {
            for (int c = 0; c < 4; ++c) {
                if (samples_[c].loaded()) {
                    size_t p = playPos_[c];
                    if (p < samples_[c].data.size()) {
                        m += samples_[c].data[p] * (c == 0 ? 0.9f : (c == 1 ? 0.85f : 0.48f));
                        playPos_[c]++;
                    }
                }
            }
        }
        if ((!haveSamples || !samples_[0].loaded()) && kEnv_ > 0.001f) {
            kPh_ += (52.f + kEnv_ * 145.f) / sampleRate_;
            m += (std::sin(kPh_ * 6.283185f) + noise() * kEnv_ * kEnv_ * 0.2f) * kEnv_ * 0.88f;
            kEnv_ *= 0.9989f;
        }
        if ((!haveSamples || !samples_[1].loaded()) && sEnv_ > 0.001f) {
            sPh_ += 185.f / sampleRate_;
            float n = noise();
            sHp_ = n - sPrev_ + 0.72f * sHp_; sPrev_ = n;
            m += (std::sin(sPh_ * 6.283185f) * 0.35f + sHp_ * 0.65f) * sEnv_ * 0.74f;
            sEnv_ *= 0.9986f;
        }
        if ((!haveSamples || !samples_[2].loaded()) && hEnv_ > 0.001f) {
            float n = noise();
            hHp_ = n - hPrev_ + 0.88f * hHp_; hPrev_ = n;
            m += hHp_ * hEnv_ * 0.26f;
            hEnv_ *= 0.9968f;
        }
        if ((!haveSamples || !samples_[3].loaded()) && cEnv_ > 0.001f) {
            float n = noise();
            cHp_ = n - cPrev_ + 0.82f * cHp_; cPrev_ = n;
            m += cHp_ * cEnv_ * 0.32f;
            cEnv_ *= 0.99972f;
        }
        outSample = m;
        return triggered;
    }

private:
    float sampleRate_ = 48000.f;
    float kEnv_ = 0.f, kPh_ = 0.f, sEnv_ = 0.f, sPh_ = 0.f, sHp_ = 0.f, sPrev_ = 0.f;
    float hEnv_ = 0.f, hHp_ = 0.f, hPrev_ = 0.f, cEnv_ = 0.f, cHp_ = 0.f, cPrev_ = 0.f;
    std::atomic<float> bpm_{140.f};
    std::atomic<int> step_{0}, bar_{0};
    double counter_ = 0.0;
    bool stepDue_ = true;
    uint32_t ns_ = 0x12345678u;
    std::array<std::array<std::atomic<bool>, kSteps>, kChannels> pattern_{};
    mutable std::mutex sampleMutex_;
    std::array<WavSample, 4> samples_{};
    std::array<size_t, 4> playPos_{9999999, 9999999, 9999999, 9999999};

    void trig(int s, bool playCrash) {
        for (int c = 0; c < 4; ++c) {
            if (c == 3 && !playCrash) continue;
            if (pattern_[c][s].load()) {
                playPos_[c] = 0;
                if (c == 0) { kEnv_ = 1.f; kPh_ = 0.f; }
                if (c == 1) { sEnv_ = 1.f; sPh_ = 0.f; }
                if (c == 2) hEnv_ = 1.f;
                if (c == 3) cEnv_ = 1.f;
            }
        }
    }
    float noise() { ns_ = ns_ * 1664525u + 1013904223u; return ((float(ns_ >> 8) / 16777216.f) * 2.f) - 1.f; }
};
