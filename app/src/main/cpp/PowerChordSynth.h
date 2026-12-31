#pragma once
#include <android/asset_manager.h>
#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include "WavLoader.h"

// Zero-allocation real-time safe hybrid Guitar + Bass engine
class PowerChordSynth {
public:
    static constexpr int kNotes = 8; // C5 C#5 D5 E5 F5 G5 A5 B5

    void setSampleRate(float sr) {
        sampleRate_ = sr > 0.f ? sr : 48000.f;
        for (auto& s : strings_) s.init(sampleRate_);
    }

    void loadSamples(AAssetManager* mgr) {
        static const char* paths[kNotes] = {
            "samples/guitar/c5.wav", "samples/guitar/cs5.wav",
            "samples/guitar/d5.wav", "samples/guitar/e5.wav",
            "samples/guitar/f5.wav", "samples/guitar/g5.wav",
            "samples/guitar/a5.wav", "samples/guitar/b5.wav"
        };
        for (int i = 0; i < kNotes; ++i) {
            samples_[i] = loadWavFromAssets(mgr, paths[i]);
        }
    }

    void noteOn(int midiNote, bool palmMute) {
        if (midiNote <= 0) { noteOff(); return; }
        palmMute_.store(palmMute);
        active_.store(true);

        int idx = midiToSampleIndex(midiNote);
        if (idx >= 0 && samples_[idx].loaded()) {
            activeWavIdx_.store(idx);
            wavPos_.store(0);
            useWav_.store(true);
            return;
        }
        useWav_.store(false);

        float fRoot = 440.0f * std::pow(2.0f, (midiNote - 69) / 12.0f);
        float damp = palmMute ? 0.960f : 0.9965f;
        strings_[0].pluck(fRoot, damp, palmMute ? 0.65f : 0.95f);
        strings_[1].pluck(fRoot * 1.4983f, damp, palmMute ? 0.55f : 0.80f);
        strings_[2].pluck(fRoot * 2.0f, damp, palmMute ? 0.40f : 0.65f);
        env_.store(1.0f);
    }

    void bassNoteOn(int midiNote) {
        if (midiNote <= 0) return;
        float fRoot = 440.0f * std::pow(2.0f, (midiNote - 69) / 12.0f);
        bassFreq_.store(fRoot * 0.5f);
        bassEnv_.store(1.0f);
    }

    void noteOff() { active_.store(false); }
    void setDrive(float d) { drive_.store(std::clamp(d, 1.0f, 16.0f)); }
    void setTone(float t) { tone_.store(std::clamp(t, 0.1f, 1.0f)); }
    void setGateOn(bool on) { gateOn_.store(on); }
    void setBassBoostOn(bool on) { bassBoostOn_.store(on); }

    float nextGuitarSample() {
        float gtr = 0.0f;
        if (useWav_.load()) {
            int idx = activeWavIdx_.load();
            if (idx >= 0 && idx < kNotes && samples_[idx].loaded()) {
                size_t p = wavPos_.load();
                if (p < samples_[idx].data.size()) {
                    wavPos_.store(p + 1);
                    gtr = samples_[idx].data[p] * (palmMute_.load() ? 0.72f : 0.92f);
                }
            }
        } else {
            float raw = (strings_[0].tick() * 0.55f)
                      + (strings_[1].tick() * 0.38f)
                      + (strings_[2].tick() * 0.28f);

            float tightened = 0.985f * (hpPrev_ + raw - rawPrev_);
            rawPrev_ = raw;
            hpPrev_ = tightened;

            float drive = drive_.load();
            float s1 = std::tanh(tightened * drive * 2.1f);
            float asym = s1 + 0.14f * s1 * s1;
            float s2 = std::tanh(asym * 2.0f);

            bool pm = palmMute_.load();
            float maxCut = 1800.0f + (tone_.load() * 2400.0f);
            float cutoff = pm ? std::min(1300.0f, maxCut * 0.45f) : maxCut;
            float a = std::min(0.90f, (6.283185f * cutoff) / sampleRate_);
            lp1_ += a * (s2 - lp1_);
            lp2_ += a * (lp1_ - lp2_);

            float e = env_.load();
            gtr = lp2_ * e * 0.70f;
            env_.store(e * (pm ? 0.9991f : (active_.load() ? 0.99996f : 0.9992f)));
        }

        if (gateOn_.load() && std::fabs(gtr) < 0.015f) return 0.0f;
        return gtr;
    }

    float nextBassSample() {
        float be = bassEnv_.load();
        if (be <= 0.001f) return 0.0f;
        bassPhase_ += bassFreq_.load() / sampleRate_;
        if (bassPhase_ >= 1.0f) bassPhase_ -= 1.0f;
        float drive = bassBoostOn_.load() ? 3.2f : 2.0f;
        float bass = std::tanh(std::sin(bassPhase_ * 6.283185f) * drive) * be * (bassBoostOn_.load() ? 0.52f : 0.36f);
        bassEnv_.store(be * 0.99991f);
        return bass;
    }

private:
    // Fixed-size buffer: ZERO heap allocations inside Oboe audio callback!
    struct KarplusString {
        std::array<float, 2048> buf{};
        size_t len = 256;
        size_t idx = 0;
        float damping = 0.995f, prev = 0.f, sr = 48000.f;
        uint32_t rng = 0x9E3779B9u;

        void init(float sampleRate) {
            sr = sampleRate;
            buf.fill(0.f);
            len = 256;
            idx = 0;
            prev = 0.f;
        }
        float nextNoise() {
            rng = rng * 1664525u + 1013904223u;
            return ((static_cast<float>(rng >> 8) / 16777216.0f) * 2.0f) - 1.0f;
        }
        void pluck(float freq, float damp, float gain) {
            if (freq < 55.f) freq = 55.f;
            len = std::clamp<size_t>(static_cast<size_t>(sr / freq), 16, 2048);
            idx = 0;
            prev = 0.f;
            damping = damp;
            for (size_t i = 0; i < len; ++i) {
                float shape = 1.0f - (static_cast<float>(i) / static_cast<float>(len)) * 0.35f;
                buf[i] = nextNoise() * gain * shape;
            }
        }
        float tick() {
            if (len < 2) return 0.f;
            float curr = buf[idx];
            size_t nextIdx = idx + 1;
            if (nextIdx >= len) nextIdx = 0;
            float out = 0.5f * (curr + buf[nextIdx]) * damping;
            float filtered = out * 0.85f + prev * 0.15f;
            prev = filtered;
            buf[idx] = filtered;
            idx = nextIdx;
            return curr;
        }
    };

    float sampleRate_ = 48000.f;
    std::array<KarplusString, 3> strings_{};
    std::array<WavSample, kNotes> samples_{};
    float hpPrev_ = 0.f, rawPrev_ = 0.f, lp1_ = 0.f, lp2_ = 0.f, bassPhase_ = 0.f;
    std::atomic<bool> palmMute_{false}, active_{false}, useWav_{false};
    std::atomic<bool> gateOn_{false}, bassBoostOn_{false};
    std::atomic<int> activeWavIdx_{-1};
    std::atomic<size_t> wavPos_{0};
    std::atomic<float> env_{0.f}, bassEnv_{0.f}, bassFreq_{82.41f}, drive_{8.5f}, tone_{0.65f};

    static int midiToSampleIndex(int midi) {
        switch (midi) {
            case 48: return 0; case 49: return 1; case 50: return 2; case 40: return 3;
            case 41: return 4; case 43: return 5; case 45: return 6; case 47: return 7;
            default: return -1;
        }
    }
};
