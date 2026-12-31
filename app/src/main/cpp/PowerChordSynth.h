#pragma once
#include <android/asset_manager.h>
#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include "WavLoader.h"

// True 8-voice POLYPHONIC stereo rock/pop-punk engine.
// Supports stacking ANY chord vertically in the Piano Roll (e.g. Major, Minor, Power 5th, custom voicings).
// Zero heap allocations inside the Oboe audio callback.
class PowerChordSynth {
public:
    static constexpr int kMaxVoices = 8;

    void setSampleRate(float sr) {
        sampleRate_ = sr > 0.f ? sr : 48000.f;
    }

    void loadSamples(AAssetManager*) {
        // Polyphonic engine synthesizes exact stacked chord voicings in real time.
    }

    // Trigger a single voice at exact MIDI pitch (with duration in samples; 0 = hold/default decay)
    void triggerNote(int midiNote, bool palmMute, int durationSamples) {
        if (midiNote <= 0) return;

        // Reuse existing voice with same MIDI or steal quietest/oldest voice
        int slot = -1;
        float minEnv = 999.f;
        for (int i = 0; i < kMaxVoices; ++i) {
            if (voices_[i].active && voices_[i].midi == midiNote) { slot = i; break; }
            if (!voices_[i].active) { slot = i; break; }
            if (voices_[i].env < minEnv) { minEnv = voices_[i].env; slot = i; }
        }
        if (slot < 0) slot = 0;

        Voice& v = voices_[slot];
        v.active = true;
        v.midi = midiNote;
        v.palmMute = palmMute;
        v.freq = 440.0f * std::pow(2.0f, (midiNote - 69) / 12.0f);
        v.env = 1.0f;
        v.pickEnv = 1.0f;
        v.thumpEnv = palmMute ? 0.9f : 0.35f;
        v.remainSamples = durationSamples > 0 ? durationSamples : static_cast<int>(sampleRate_ * 0.65f);
        // Slightly spread stereo detune per voice so stacked chords sound wide & huge
        v.detune = (slot % 2 == 0) ? 0.9965f : 1.0035f;
    }

    void releaseNote(int midiNote) {
        for (int i = 0; i < kMaxVoices; ++i) {
            if (voices_[i].active && voices_[i].midi == midiNote) {
                voices_[i].remainSamples = 0;
            }
        }
    }

    void releaseAll() {
        for (int i = 0; i < kMaxVoices; ++i) voices_[i].remainSamples = 0;
    }

    // Legacy single-call helper (power chord = root + 5th + octave)
    void noteOn(int midiNote, bool palmMute) {
        int dur = palmMute ? static_cast<int>(sampleRate_ * 0.16f) : static_cast<int>(sampleRate_ * 0.65f);
        triggerNote(midiNote, palmMute, dur);
        triggerNote(midiNote + 7, palmMute, dur);
        triggerNote(midiNote + 12, palmMute, dur);
    }
    void noteOff() { releaseAll(); }

    void bassNoteOn(int midiNote) {
        if (midiNote <= 0) return;
        float fRoot = 440.0f * std::pow(2.0f, (midiNote - 69) / 12.0f);
        bassFreq_.store(fRoot * 0.5f);
        bassEnv_.store(1.0f);
        bassPickEnv_ = 1.0f;
    }

    void setDrive(float d) { drive_.store(std::clamp(d, 1.0f, 16.0f)); }
    void setTone(float t) { tone_.store(std::clamp(t, 0.1f, 1.0f)); }
    void setGateOn(bool on) { gateOn_.store(on); }
    void setBassBoostOn(bool on) { bassBoostOn_.store(on); }

    void nextGuitarStereo(float& outL, float& outR) {
        float sumL = 0.0f;
        float sumR = 0.0f;
        int activeCount = 0;
        bool anyPm = false;

        for (int i = 0; i < kMaxVoices; ++i) {
            Voice& v = voices_[i];
            if (!v.active) continue;
            activeCount++;
            if (v.palmMute) anyPm = true;

            float fL = v.freq * v.detune;
            float fR = v.freq * (2.0f - v.detune);
            v.pL = adv(v.pL, fL);
            v.pR = adv(v.pR, fR);

            float rawL = blepSaw(v.pL, fL) * 0.68f + std::sin(v.pL * 6.283185f) * 0.32f;
            float rawR = blepSaw(v.pR, fR) * 0.68f + std::sin(v.pR * 6.283185f) * 0.32f;

            float pick = 0.0f;
            if (v.pickEnv > 0.002f) {
                pick = nextNoise() * v.pickEnv * 0.32f;
                v.pickEnv *= 0.985f;
            }
            float thump = 0.0f;
            if (v.thumpEnv > 0.002f) {
                v.pThump = adv(v.pThump, v.freq);
                thump = std::sin(v.pThump * 6.283185f) * v.thumpEnv * (v.palmMute ? 0.38f : 0.12f);
                v.thumpEnv *= v.palmMute ? 0.9965f : 0.994f;
            }

            float g = v.env;
            sumL += (rawL + pick + thump) * g;
            sumR += (rawR + pick * 0.9f + thump) * g;

            if (v.remainSamples > 0) {
                v.remainSamples--;
                v.env *= v.palmMute ? 0.9988f : 0.99993f;
            } else {
                v.env *= 0.9978f; // smooth release tail
            }
            if (v.env < 0.001f) {
                v.active = false;
                v.env = 0.0f;
            }
        }

        if (activeCount == 0) {
            outL = 0.0f;
            outR = 0.0f;
            return;
        }

        // Normalize stacked voices smoothly so 3-4 note chords stay punchy and clear, not harsh
        float norm = 1.0f / std::sqrt(static_cast<float>(activeCount));
        float drive = drive_.load();
        float tone = tone_.load();
        float gL = processAmpCab(sumL * norm, hpL_, prevL_, lp1L_, lp2L_, mpL_, drive, tone, anyPm);
        float gR = processAmpCab(sumR * norm, hpR_, prevR_, lp1R_, lp2R_, mpR_, drive * 1.02f, tone, anyPm);

        if (gateOn_.load()) {
            if (std::fabs(gL) < 0.015f) gL = 0.0f;
            if (std::fabs(gR) < 0.015f) gR = 0.0f;
        }
        outL = gL * 0.78f;
        outR = gR * 0.78f;
    }

    float nextBassSample() {
        float be = bassEnv_.load();
        if (be <= 0.001f) return 0.0f;
        float f = bassFreq_.load();
        bassPhase_ = adv(bassPhase_, f);
        float sine = std::sin(bassPhase_ * 6.283185f);
        float grit = blepSaw(bassPhase_, f) * 0.35f;
        float pick = 0.0f;
        if (bassPickEnv_ > 0.001f) {
            pick = nextNoise() * bassPickEnv_ * 0.14f;
            bassPickEnv_ *= 0.985f;
        }
        float drive = bassBoostOn_.load() ? 2.6f : 1.8f;
        float raw = std::tanh((sine * 0.80f + grit + pick) * drive);
        float a = std::min(0.85f, (6.283185f * (bassBoostOn_.load() ? 1300.f : 900.f)) / sampleRate_);
        bassLp_ += a * (raw - bassLp_);
        bassEnv_.store(be * 0.99990f);
        return bassLp_ * be * (bassBoostOn_.load() ? 0.52f : 0.38f);
    }

private:
    struct Voice {
        bool active = false;
        bool palmMute = false;
        int midi = 0;
        int remainSamples = 0;
        float freq = 130.81f;
        float detune = 1.0f;
        float pL = 0.f, pR = 0.25f, pThump = 0.f;
        float env = 0.f, pickEnv = 0.f, thumpEnv = 0.f;
    };

    float sampleRate_ = 48000.f;
    std::array<Voice, kMaxVoices> voices_{};
    float bassPhase_ = 0.f, bassPickEnv_ = 0.f, bassLp_ = 0.f;
    float hpL_ = 0.f, prevL_ = 0.f, lp1L_ = 0.f, lp2L_ = 0.f, mpL_ = 0.f;
    float hpR_ = 0.f, prevR_ = 0.f, lp1R_ = 0.f, lp2R_ = 0.f, mpR_ = 0.f;
    uint32_t rng_ = 0x9E3779B9u;

    std::atomic<bool> gateOn_{false}, bassBoostOn_{true};
    std::atomic<float> bassEnv_{0.f}, bassFreq_{82.41f}, drive_{7.5f}, tone_{0.68f};

    float adv(float p, float f) const {
        p += f / sampleRate_;
        if (p >= 1.0f) p -= 1.0f;
        return p;
    }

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
        float tight = 0.986f * (hp + in - prev);
        prev = in;
        hp = tight;
        // Balanced tube saturation so stacked chords stay musical and distinct!
        float pre = std::tanh(tight * (1.0f + drive * 0.28f));
        float asym = pre + 0.12f * pre * pre - 0.02f;
        float dist = std::tanh(asym * (1.2f + drive * 0.10f));

        float maxCut = 2400.0f + (tone * 2000.0f);
        float cutoff = pm ? std::min(1350.0f, maxCut * 0.48f) : maxCut;
        float a = std::min(0.88f, (6.283185f * cutoff) / sampleRate_);
        lp1 += a * (dist - lp1);
        lp2 += a * (lp1 - lp2);

        float aMid = std::min(0.80f, (6.283185f * 1400.0f) / sampleRate_);
        mp += aMid * (lp2 - mp);
        float body = mp * 0.58f + (lp2 - mp) * (pm ? 0.65f : 1.02f);
        return std::tanh(body * 1.12f);
    }
};
