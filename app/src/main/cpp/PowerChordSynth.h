#pragma once
#include <atomic>
#include <cmath>

class PowerChordSynth {
public:
    void setSampleRate(float sr) { sampleRate_ = sr > 0.f ? sr : 48000.f; }
    void noteOn(int midiNote, bool palmMute) {
        midiNote_.store(midiNote);
        palmMute_.store(palmMute);
        envelope_.store(1.0f);
        active_.store(true);
    }
    void noteOff() { active_.store(false); }
    float nextSample() {
        float env = envelope_.load();
        if (env < 0.0005f) return 0.0f;
        float fRoot = 440.0f * std::pow(2.0f, (midiNote_.load() - 69) / 12.0f);
        p1_ = adv(p1_, fRoot);
        p2_ = adv(p2_, fRoot * 1.498307f);
        p3_ = adv(p3_, fRoot * 2.0f);
        float raw = saw(p1_)*0.5f + saw(p2_)*0.35f + saw(p3_)*0.25f;
        float dist = std::tanh(raw * 6.5f);
        float decay = palmMute_.load() ? 0.9985f : (active_.load() ? 0.99993f : 0.9990f);
        envelope_.store(env * decay);
        return dist * env * 0.45f;
    }
private:
    float sampleRate_ = 48000.f, p1_ = 0.f, p2_ = 0.f, p3_ = 0.f;
    std::atomic<int> midiNote_{40};
    std::atomic<bool> palmMute_{false}, active_{false};
    std::atomic<float> envelope_{0.f};
    float adv(float p, float f) const { p += f / sampleRate_; return p >= 1.f ? p - 1.f : p; }
    static float saw(float p) { return (2.f * p) - 1.f; }
};
