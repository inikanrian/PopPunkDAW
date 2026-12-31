#pragma once
#include <android/asset_manager.h>
#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include "WavLoader.h"

// Real-time safe STEREO double-tracked Pop-Punk Guitar + Picked Bass engine
// Zero heap allocations inside the Oboe audio callback.
class PowerChordSynth {
public:
    static constexpr int kNotes = 8; // C5 C#5 D5 E5 F5 G5 A5 B5

    void setSampleRate(float sr) {
        sampleRate_ = sr > 0.f ? sr : 48000.f;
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
        midiNote_.store(midiNote);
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

        // Retrigger envelopes cleanly with realistic pick attack
        env_.store(1.0f);
        pickEnv_ = 1.0f;
        thumpEnv_ = palmMute ? 1.0f : 0.45f;
        // Slight stereo micro-offset for natural double-tracked guitar width
        rDelaySamples_ = static_cast<int>(sampleRate_ * 0.006f);
        pickDelay_ = 0;
    }

    void bassNoteOn(int midiNote) {
        if (midiNote <= 0) return;
        float fRoot = 440.0f * std::pow(2.0f, (midiNote - 69) / 12.0f);
        bassFreq_.store(fRoot * 0.5f);
        bassEnv_.store(1.0f);
        bassPickEnv_ = 1.0f;
    }

    void noteOff() { active_.store(false); }
    void setDrive(float d) { drive_.store(std::clamp(d, 1.0f, 16.0f)); }
    void setTone(float t) { tone_.store(std::clamp(t, 0.1f, 1.0f)); }
    void setGateOn(bool on) { gateOn_.store(on); }
    void setBassBoostOn(bool on) { bassBoostOn_.store(on); }

    // Stereo double-tracked guitar output (wide L/R rock wall of sound)
    void nextGuitarStereo(float& outL, float& outR) {
        if (useWav_.load()) {
            int idx = activeWavIdx_.load();
            float s = 0.0f;
            if (idx >= 0 && idx < kNotes && samples_[idx].loaded()) {
                size_t p = wavPos_.load();
                if (p < samples_[idx].data.size()) {
                    wavPos_.store(p + 1);
                    s = samples_[idx].data[p] * (palmMute_.load() ? 0.72f : 0.92f);
                }
            }
            if (gateOn_.load() && std::fabs(s) < 0.015f) s = 0.0f;
            outL = s;
            outR = s;
            return;
        }

        float e = env_.load();
        if (e < 0.0005f && pickEnv_ < 0.001f) {
            outL = 0.0f;
            outR = 0.0f;
            return;
        }

        int midi = midiNote_.load();
        float fRoot = 440.0f * std::pow(2.0f, (midi - 69) / 12.0f);
        // Slightly detuned double-tracking (±7 cents)
        float fL = fRoot * 0.9960f;
        float fR = fRoot * 1.0040f;

        // 3-string power chord: Root + Fifth (x1.4983) + Octave (x2.0)
        // Left guitar
        pL0_ = adv(pL0_, fL);
        pL1_ = adv(pL1_, fL * 1.4983f);
        pL2_ = adv(pL2_, fL * 2.0f);
        float rawL = (blepSaw(pL0_, fL) * 0.50f)
                   + (blepSaw(pL1_, fL * 1.4983f) * 0.34f)
                   + (blepSaw(pL2_, fL * 2.0f) * 0.22f);

        // Right guitar (slightly different phase/detune)
        pR0_ = adv(pR0_, fR);
        pR1_ = adv(pR1_, fR * 1.4983f);
        pR2_ = adv(pR2_, fR * 2.0f);
        float rawR = (blepSaw(pR0_, fR) * 0.50f)
                   + (blepSaw(pR1_, fR * 1.4983f) * 0.34f)
                   + (blepSaw(pR2_, fR * 2.0f) * 0.22f);

        // Pick attack noise burst (short crisp plastic-on-string transient)
        float pick = 0.0f;
        if (pickEnv_ > 0.001f) {
            pick = nextNoise() * pickEnv_ * 0.55f;
            pickEnv_ *= 0.986f;
        }

        // Palm-mute low-end chug thump (~140 Hz body kick)
        bool pm = palmMute_.load();
        float thump = 0.0f;
        if (thumpEnv_ > 0.001f) {
            thumpPhase_ = adv(thumpPhase_, fRoot * 0.98f);
            thump = std::sin(thumpPhase_ * 6.283185f) * thumpEnv_ * (pm ? 0.55f : 0.16f);
            thumpEnv_ *= pm ? 0.9965f : 0.9940f;
        }

        float drive = drive_.load();
        float tone = tone_.load();
        float gL = processAmpCab(rawL + pick + thump, hpL_, prevL_, lp1L_, lp2L_, mpL_, drive, tone, pm);
        float gR = processAmpCab(rawR + pick * 0.92f + thump, hpR_, prevR_, lp1R_, lp2R_, mpR_, drive * 1.03f, tone, pm);

        // Gentle envelope shaping
        float decay = pm ? 0.99885f : (active_.load() ? 0.99992f : 0.99925f);
        env_.store(e * decay);

        gL *= e * (pm ? 0.85f : 0.72f);
        gR *= e * (pm ? 0.85f : 0.72f);

        if (gateOn_.load()) {
            if (std::fabs(gL) < 0.015f) gL = 0.0f;
            if (std::fabs(gR) < 0.015f) gR = 0.0f;
        }
        outL = gL;
        outR = gR;
    }

    // Punchy picked pop-punk bass (cuts through phone speakers!)
    float nextBassSample() {
        float be = bassEnv_.load();
        if (be <= 0.001f) return 0.0f;
        float f = bassFreq_.load();
        bassPhase_ = adv(bassPhase_, f);
        float sine = std::sin(bassPhase_ * 6.283185f);
        float grit = blepSaw(bassPhase_, f) * 0.38f;
        float pick = 0.0f;
        if (bassPickEnv_ > 0.001f) {
            pick = nextNoise() * bassPickEnv_ * 0.14f;
            bassPickEnv_ *= 0.985f;
        }
        float drive = bassBoostOn_.load() ? 2.8f : 1.9f;
        float raw = std::tanh((sine * 0.78f + grit + pick) * drive);
        float a = std::min(0.85f, (6.283185f * (bassBoostOn_.load() ? 1400.f : 950.f)) / sampleRate_);
        bassLp_ += a * (raw - bassLp_);
        bassEnv_.store(be * 0.99990f);
        return bassLp_ * be * (bassBoostOn_.load() ? 0.56f : 0.42f);
    }

private:
    float sampleRate_ = 48000.f;
    std::array<WavSample, kNotes> samples_{};

    // Stereo oscillator phases
    float pL0_ = 0.f, pL1_ = 0.f, pL2_ = 0.f;
    float pR0_ = 0.17f, pR1_ = 0.31f, pR2_ = 0.43f;
    float thumpPhase_ = 0.f, bassPhase_ = 0.f;
    float pickEnv_ = 0.f, thumpEnv_ = 0.f, bassPickEnv_ = 0.f;
    int rDelaySamples_ = 280, pickDelay_ = 0;

    // Amp/Cab filter states (L & R)
    float hpL_ = 0.f, prevL_ = 0.f, lp1L_ = 0.f, lp2L_ = 0.f, mpL_ = 0.f;
    float hpR_ = 0.f, prevR_ = 0.f, lp1R_ = 0.f, lp2R_ = 0.f, mpR_ = 0.f;
    float bassLp_ = 0.f;

    uint32_t rng_ = 0x9E3779B9u;

    std::atomic<int> midiNote_{48};
    std::atomic<bool> palmMute_{false}, active_{false}, useWav_{false};
    std::atomic<bool> gateOn_{false}, bassBoostOn_{false};
    std::atomic<int> activeWavIdx_{-1};
    std::atomic<size_t> wavPos_{0};
    std::atomic<float> env_{0.f}, bassEnv_{0.f}, bassFreq_{82.41f}, drive_{8.5f}, tone_{0.65f};

    float adv(float p, float f) const {
        p += f / sampleRate_;
        if (p >= 1.0f) p -= 1.0f;
        return p;
    }

    // Smooth sawtooth (PolyBLEP anti-aliasing reduces harsh digital buzz)
    float blepSaw(float t, float freq) const {
        float dt = freq / sampleRate_;
        float y = (2.0f * t) - 1.0f;
        if (t < dt) {
            float x = t / dt;
            y -= (x + x - x * x - 1.0f);
        } else if (t > 1.0f - dt) {
            float x = (t - 1.0f) / dt;
            y -= (x * x + x + x + 1.0f);
        }
        return y;
    }

    float nextNoise() {
        rng_ = rng_ * 1664525u + 1013904223u;
        return ((static_cast<float>(rng_ >> 8) / 16777216.0f) * 2.0f) - 1.0f;
    }

    float processAmpCab(float in, float& hp, float& prev, float& lp1, float& lp2, float& mp,
                        float drive, float tone, bool pm) const {
        // 1. Tight input high-pass (~110 Hz) so distortion stays punchy, not muddy
        float tight = 0.986f * (hp + in - prev);
        prev = in;
        hp = tight;

        // 2. Dual-stage asymmetric tube overdrive (even + odd harmonics)
        float pre = std::tanh(tight * (1.2f + drive * 0.42f));
        float asym = pre + 0.16f * pre * pre - 0.04f;
        float dist = std::tanh(asym * (1.4f + drive * 0.15f));

        // 3. 4x12 speaker cabinet low-pass (removes fizz above ~3.8 kHz)
        float maxCut = 2100.0f + (tone * 2100.0f);
        float cutoff = pm ? std::min(1250.0f, maxCut * 0.44f) : maxCut;
        float a = std::min(0.88f, (6.283185f * cutoff) / sampleRate_);
        lp1 += a * (dist - lp1);
        lp2 += a * (lp1 - lp2);

        // 4. Mid-presence crunch bite around ~1.3 kHz
        float aMid = std::min(0.80f, (6.283185f * 1300.0f) / sampleRate_);
        mp += aMid * (lp2 - mp);
        float body = mp * 0.55f + (lp2 - mp) * (pm ? 0.65f : 1.05f);
        return std::tanh(body * 1.15f);
    }

    static int midiToSampleIndex(int midi) {
        switch (midi) {
            case 48: return 0; case 49: return 1; case 50: return 2; case 40: return 3;
            case 41: return 4; case 43: return 5; case 45: return 6; case 47: return 7;
            default: return -1;
        }
    }
};
