#pragma once
#include <algorithm>
#include <atomic>
#include <cmath>

class PowerChordSynth {
public:
    void setSampleRate(float sr) { sampleRate_ = sr > 0.f ? sr : 48000.f; }
    void noteOn(int midiNote, bool palmMute) {
        if (midiNote <= 0) { noteOff(); return; }
        midiNote_.store(midiNote);
        palmMute_.store(palmMute);
        env_.store(1.0f);
        bassEnv_.store(1.0f);
        active_.store(true);
    }
    void noteOff() { active_.store(false); }
    void setDrive(float d) { drive_.store(d); }

    float nextSample() {
        float e = env_.load();
        if (e < 0.0005f) return 0.0f;

        float fR = 440.0f * std::pow(2.0f, (midiNote_.load() - 69) / 12.0f);
        p1L_ = adv(p1L_, fR * 0.997f);
        p1R_ = adv(p1R_, fR * 1.003f);
        p2_  = adv(p2_, fR * 1.4983f);
        p3_  = adv(p3_, fR * 2.0f);
        pBass_ = adv(pBass_, fR * 0.5f);

        float gtr = (saw(p1L_) + saw(p1R_)) * 0.25f + saw(p2_) * 0.30f + saw(p3_) * 0.20f;
        float dist = std::tanh(gtr * drive_.load());
        dist = dist * 0.85f + std::tanh(dist * 1.8f) * 0.25f;

        bool pm = palmMute_.load();
        float cutoff = pm ? 1100.0f : 3200.0f;
        float alpha = std::min(0.95f, (6.283185f * cutoff) / sampleRate_);
        lp1_ += alpha * (dist - lp1_);
        lp2_ += alpha * (lp1_ - lp2_);

        float be = bassEnv_.load();
        float bass = std::tanh(std::sin(pBass_ * 6.283185f) * 2.2f) * be * 0.30f;

        float decay = pm ? 0.9986f : (active_.load() ? 0.99993f : 0.9991f);
        env_.store(e * decay);
        bassEnv_.store(be * (pm ? 0.9988f : 0.99992f));

        return (lp2_ * e * 0.65f) + bass;
    }

private:
    float sampleRate_ = 48000.f;
    float p1L_ = 0.f, p1R_ = 0.f, p2_ = 0.f, p3_ = 0.f, pBass_ = 0.f;
    float lp1_ = 0.f, lp2_ = 0.f;
    std::atomic<int> midiNote_{48};
    std::atomic<bool> palmMute_{false}, active_{false};
    std::atomic<float> env_{0.f}, bassEnv_{0.f}, drive_{7.5f};

    float adv(float p, float f) const { p += f / sampleRate_; return p >= 1.f ? p - 1.f : p; }
    static float saw(float p) { return (2.f * p) - 1.f; }
};
