#pragma once
#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>

class DrumSequencer {
public:
    static constexpr int kSteps = 16;
    static constexpr int kChannels = 4;
    DrumSequencer() { loadPopPunkPreset(); }
    void setSampleRate(float sr) { sampleRate_ = sr > 0.f ? sr : 48000.f; }
    void setBpm(float bpm) { bpm_.store(std::clamp(bpm, 80.f, 240.f)); }
    void setStep(int ch, int step, bool on) {
        if (ch >= 0 && ch < kChannels && step >= 0 && step < kSteps) pattern_[ch][step].store(on);
    }
    void reset() { counter_ = 0.0; step_.store(0); }
    int getCurrentStep() const { return step_.load(); }
    void loadPopPunkPreset() {
        const bool k[16] = {1,0,0,0, 0,0,0,1, 1,0,1,0, 0,0,0,0};
        const bool s[16] = {0,0,0,0, 1,0,0,0, 0,0,0,0, 1,0,0,1};
        const bool h[16] = {1,0,1,0, 1,0,1,0, 1,0,1,0, 1,0,1,0};
        const bool c[16] = {1,0,0,0, 0,0,0,0, 0,0,0,0, 0,0,0,0};
        for (int i = 0; i < 16; ++i) {
            pattern_[0][i].store(k[i]); pattern_[1][i].store(s[i]);
            pattern_[2][i].store(h[i]); pattern_[3][i].store(c[i]);
        }
    }
    float nextSample() {
        double sp16 = (sampleRate_ * 60.0) / (bpm_.load() * 4.0);
        if (counter_ == 0.0) trig(step_.load());
        if (++counter_ >= sp16) { counter_ -= sp16; step_.store((step_.load() + 1) % 16); }
        float m = 0.f;
        if (kEnv_ > 0.001f) { kPh_ += (55.f + kEnv_ * 120.f) / sampleRate_; m += std::sin(kPh_ * 6.283185f) * kEnv_ * 0.7f; kEnv_ *= 0.9990f; }
        if (sEnv_ > 0.001f) { m += noise() * sEnv_ * 0.55f; sEnv_ *= 0.9985f; }
        if (hEnv_ > 0.001f) { m += noise() * hEnv_ * 0.25f; hEnv_ *= 0.9970f; }
        if (cEnv_ > 0.001f) { m += noise() * cEnv_ * 0.30f; cEnv_ *= 0.99975f; }
        return m;
    }
private:
    float sampleRate_ = 48000.f, kEnv_ = 0.f, kPh_ = 0.f, sEnv_ = 0.f, hEnv_ = 0.f, cEnv_ = 0.f;
    std::atomic<float> bpm_{140.f};
    std::atomic<int> step_{0};
    double counter_ = 0.0;
    uint32_t ns_ = 0x12345678u;
    std::array<std::array<std::atomic<bool>, kSteps>, kChannels> pattern_{};
    void trig(int s) {
        if (pattern_[0][s].load()) { kEnv_ = 1.f; kPh_ = 0.f; }
        if (pattern_[1][s].load()) sEnv_ = 1.f;
        if (pattern_[2][s].load()) hEnv_ = 1.f;
        if (pattern_[3][s].load()) cEnv_ = 1.f;
    }
    float noise() { ns_ = ns_ * 1664525u + 1013904223u; return ((float(ns_ >> 8) / 16777216.f) * 2.f) - 1.f; }
};
