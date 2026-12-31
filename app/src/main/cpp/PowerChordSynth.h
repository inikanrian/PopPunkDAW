#pragma once
#include <android/asset_manager.h>
#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <mutex>
#include "WavLoader.h"

class PowerChordSynth {
public:
    static constexpr int kMaxVoices = 8;

    void setSampleRate(float sr) {
        sampleRate_ = sr > 0.f ? sr : 48000.f;
    }

    void loadSamples(AAssetManager*) {}

    bool loadSamplerWav(const char* path) {
        WavSample s = loadWavFromFile(path);
        if (!s.loaded()) return false;
        std::lock_guard<std::mutex> lk(wavMutex_);
        samplerWav_ = std::move(s);
        useSamplerWav_.store(true);
        return true;
    }

    void clearSamplerWav() {
        std::lock_guard<std::mutex> lk(wavMutex_);
        samplerWav_.data.clear();
        useSamplerWav_.store(false);
    }

    bool hasSamplerWav() const { return useSamplerWav_.load(); }

    void copySamplerTo(PowerChordSynth& dst) const {
        dst.sampleRate_ = sampleRate_;
        std::lock_guard<std::mutex> lk(wavMutex_);
        dst.samplerWav_ = samplerWav_;
        dst.useSamplerWav_.store(useSamplerWav_.load());
    }

    // DW Sampler parameters (mirrors FL Studio Mobile screenshot)
    void setPitchOffset(float st) { pitchOffset_.store(std::clamp(st, -24.f, 24.f)); }
    void setFineTune(float cents) { fineTune_.store(std::clamp(cents, -100.f, 100.f)); }
    void setAttack(float sec)     { attackSec_.store(std::clamp(sec, 0.002f, 1.5f)); }
    void setDecay(float sec)      { decaySec_.store(std::clamp(sec, 0.01f, 2.0f)); }
    void setSustain(float lvl)    { sustainLvl_.store(std::clamp(lvl, 0.0f, 1.0f)); }
    void setRelease(float sec)    { releaseSec_.store(std::clamp(sec, 0.01f, 2.0f)); }
    void setReverse(bool on)      { reverse_.store(on); }
    void setLoop(bool on)         { loop_.store(on); }
    void setMono(bool on)         { mono_.store(on); }
    void setFilterCutoff(float f) { filterCutoff_.store(std::clamp(f, 0.05f, 1.0f)); }
    void setFilterReso(float r)   { filterReso_.store(std::clamp(r, 0.0f, 0.85f)); }

    // Synth mode: 0 = PopPunk Saw/Amp, 1 = 3x Osc, 2 = SuperSaw
    void setSynthMode(int mode)   { synthMode_.store(std::clamp(mode, 0, 2)); }

    void setDrive(float d)        { drive_.store(std::clamp(d, 1.0f, 16.0f)); }
    void setTone(float t)         { tone_.store(std::clamp(t, 0.1f, 1.0f)); }
    void setGateOn(bool on)       { gateOn_.store(on); }
    void setBassBoostOn(bool on)  { bassBoostOn_.store(on); }

    void triggerNote(int midiNote, bool palmMute, int durationSamples) {
        if (midiNote <= 0) return;

        int slot = -1;
        if (mono_.load()) {
            slot = 0;
        } else {
            float minEnv = 999.f;
            for (int i = 0; i < kMaxVoices; ++i) {
                if (voices_[i].active && voices_[i].midi == midiNote) { slot = i; break; }
                if (!voices_[i].active) { slot = i; break; }
                if (voices_[i].env < minEnv) { minEnv = voices_[i].env; slot = i; }
            }
            if (slot < 0) slot = 0;
        }

        Voice& v = voices_[slot];
        v.active = true;
        v.stage = 0; // 0=Attack, 1=Decay, 2=Sustain, 3=Release
        v.midi = midiNote;
        v.palmMute = palmMute;
        float semi = static_cast<float>(midiNote) + pitchOffset_.load() + (fineTune_.load() / 100.0f);
        v.freq = 440.0f * std::pow(2.0f, (semi - 69.0f) / 12.0f);
        // Sampler playback rate relative to root C4 (MIDI 60)
        v.rate = std::pow(2.0f, (semi - 60.0f) / 12.0f);
        v.env = 0.0f;
        v.pickEnv = 1.0f;
        v.thumpEnv = palmMute ? 0.85f : 0.30f;
        v.remainSamples = durationSamples > 0 ? durationSamples : static_cast<int>(sampleRate_ * 0.65f);
        v.detune = (slot % 2 == 0) ? 0.9965f : 1.0035f;
        v.wavPos = reverse_.load() ? -1.0 : 0.0; // -1 sentinel sets to end when locked
    }

    void releaseNote(int midiNote) {
        for (int i = 0; i < kMaxVoices; ++i) {
            if (voices_[i].active && voices_[i].midi == midiNote) {
                voices_[i].remainSamples = 0;
                voices_[i].stage = 3;
            }
        }
    }

    void releaseAll() {
        for (int i = 0; i < kMaxVoices; ++i) {
            voices_[i].remainSamples = 0;
            voices_[i].stage = 3;
        }
    }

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

    void nextGuitarStereo(float& outL, float& outR) {
        float sumL = 0.0f, sumR = 0.0f;
        int activeCount = 0;
        bool anyPm = false;

        float atkStep = 1.0f / std::max(8.0f, attackSec_.load() * sampleRate_);
        float decStep = 1.0f / std::max(32.0f, decaySec_.load() * sampleRate_);
        float susLvl  = sustainLvl_.load();
        float relStep = 1.0f / std::max(32.0f, releaseSec_.load() * sampleRate_);
        bool rev = reverse_.load();
        bool lp  = loop_.load();
        int mode = synthMode_.load();

        std::unique_lock<std::mutex> lk(wavMutex_, std::try_to_lock);
        bool canUseWav = lk.owns_lock() && useSamplerWav_.load() && samplerWav_.loaded();

        for (int i = 0; i < kMaxVoices; ++i) {
            Voice& v = voices_[i];
            if (!v.active) continue;
            activeCount++;
            if (v.palmMute) anyPm = true;

            // ADSR Envelope
            if (v.stage == 0) {
                v.env += atkStep;
                if (v.env >= 1.0f) { v.env = 1.0f; v.stage = 1; }
            } else if (v.stage == 1) {
                v.env -= decStep * (1.0f - susLvl + 0.05f);
                if (v.env <= susLvl) { v.env = susLvl; v.stage = 2; }
            } else if (v.stage == 2) {
                if (v.palmMute) v.env *= 0.9990f;
            } else {
                v.env -= relStep * std::max(0.1f, v.env + 0.02f);
            }

            if (v.remainSamples > 0) {
                v.remainSamples--;
                if (v.remainSamples == 0) v.stage = 3;
            }

            float rawL = 0.f, rawR = 0.f;
            if (canUseWav) {
                size_t len = samplerWav_.data.size();
                if (len > 2) {
                    if (v.wavPos < 0.0) v.wavPos = static_cast<double>(len - 2);
                    double p = v.wavPos;
                    if (p >= 0.0 && p < static_cast<double>(len - 1)) {
                        size_t idx = static_cast<size_t>(p);
                        float frac = static_cast<float>(p - static_cast<double>(idx));
                        float s = samplerWav_.data[idx] * (1.f - frac) + samplerWav_.data[idx + 1] * frac;
                        rawL = s;
                        rawR = s;
                    } else if (lp) {
                        v.wavPos = rev ? static_cast<double>(len - 2) : 0.0;
                    } else {
                        v.stage = 3;
                    }
                    v.wavPos += rev ? -static_cast<double>(v.rate) : static_cast<double>(v.rate);
                }
            } else {
                float fL = v.freq * v.detune;
                float fR = v.freq * (2.0f - v.detune);
                v.pL = adv(v.pL, fL);
                v.pR = adv(v.pR, fR);
                if (mode == 1) {
                    // 3x Osc: Saw + Sub Sine + Triangle-ish 5th feel
                    rawL = blepSaw(v.pL, fL) * 0.55f + std::sin(v.pL * 3.14159f) * 0.35f + std::sin(v.pL * 6.283185f) * 0.25f;
                    rawR = blepSaw(v.pR, fR) * 0.55f + std::sin(v.pR * 3.14159f) * 0.35f + std::sin(v.pR * 6.283185f) * 0.25f;
                } else if (mode == 2) {
                    // SuperSaw
                    v.pSub = adv(v.pSub, fL * 1.008f);
                    rawL = (blepSaw(v.pL, fL) * 0.45f + blepSaw(v.pSub, fL * 1.008f) * 0.45f);
                    rawR = (blepSaw(v.pR, fR) * 0.45f + blepSaw(v.pSub, fR * 0.992f) * 0.45f);
                } else {
                    // Pop-Punk Guitar/Amp
                    rawL = blepSaw(v.pL, fL) * 0.68f + std::sin(v.pL * 6.283185f) * 0.32f;
                    rawR = blepSaw(v.pR, fR) * 0.68f + std::sin(v.pR * 6.283185f) * 0.32f;
                    if (v.pickEnv > 0.002f) {
                        float pk = nextNoise() * v.pickEnv * 0.28f;
                        rawL += pk; rawR += pk * 0.9f;
                        v.pickEnv *= 0.985f;
                    }
                    if (v.thumpEnv > 0.002f) {
                        v.pThump = adv(v.pThump, v.freq);
                        float th = std::sin(v.pThump * 6.283185f) * v.thumpEnv * (v.palmMute ? 0.35f : 0.12f);
                        rawL += th; rawR += th;
                        v.thumpEnv *= v.palmMute ? 0.9965f : 0.994f;
                    }
                }
            }

            sumL += rawL * v.env;
            sumR += rawR * v.env;

            if (v.stage == 3 && v.env <= 0.002f) {
                v.active = false;
                v.env = 0.0f;
            }
        }

        if (activeCount == 0) {
            outL = 0.0f;
            outR = 0.0f;
            return;
        }

        float norm = 1.0f / std::sqrt(static_cast<float>(activeCount));
        float gL = sumL * norm;
        float gR = sumR * norm;

        if (!canUseWav) {
            float drive = drive_.load();
            float tone = tone_.load();
            gL = processAmpCab(gL, hpL_, prevL_, lp1L_, lp2L_, mpL_, drive, tone, anyPm);
            gR = processAmpCab(gR, hpR_, prevR_, lp1R_, lp2R_, mpR_, drive * 1.02f, tone, anyPm);
        } else {
            // DW Sampler resonant low-pass filter
            float cut = 200.0f + filterCutoff_.load() * filterCutoff_.load() * 14000.0f;
            if (anyPm) cut = std::min(cut, 1600.0f);
            float a = std::min(0.88f, (6.283185f * cut) / sampleRate_);
            float fb = filterReso_.load() * 1.2f;
            float inL = gL - fb * (lp1L_ - lp2L_);
            float inR = gR - fb * (lp1R_ - lp2R_);
            lp1L_ += a * (inL - lp1L_); lp2L_ += a * (lp1L_ - lp2L_);
            lp1R_ += a * (inR - lp1R_); lp2R_ += a * (lp1R_ - lp2R_);
            gL = lp2L_; gR = lp2R_;
        }

        if (gateOn_.load()) {
            if (std::fabs(gL) < 0.015f) gL = 0.0f;
            if (std::fabs(gR) < 0.015f) gR = 0.0f;
        }
        outL = gL * 0.80f;
        outR = gR * 0.80f;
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
        bool active = false, palmMute = false;
        int midi = 0, stage = 0, remainSamples = 0;
        float freq = 130.81f, rate = 1.0f, detune = 1.0f;
        float pL = 0.f, pR = 0.25f, pSub = 0.1f, pThump = 0.f;
        float env = 0.f, pickEnv = 0.f, thumpEnv = 0.f;
        double wavPos = 0.0;
    };

    float sampleRate_ = 48000.f;
    std::array<Voice, kMaxVoices> voices_{};
    mutable std::mutex wavMutex_;
    WavSample samplerWav_;
    std::atomic<bool> useSamplerWav_{false};

    float bassPhase_ = 0.f, bassPickEnv_ = 0.f, bassLp_ = 0.f;
    float hpL_ = 0.f, prevL_ = 0.f, lp1L_ = 0.f, lp2L_ = 0.f, mpL_ = 0.f;
    float hpR_ = 0.f, prevR_ = 0.f, lp1R_ = 0.f, lp2R_ = 0.f, mpR_ = 0.f;
    uint32_t rng_ = 0x9E3779B9u;

    std::atomic<float> pitchOffset_{0.f}, fineTune_{0.f};
    std::atomic<float> attackSec_{0.008f}, decaySec_{0.25f}, sustainLvl_{0.78f}, releaseSec_{0.18f};
    std::atomic<bool> reverse_{false}, loop_{false}, mono_{false};
    std::atomic<float> filterCutoff_{0.92f}, filterReso_{0.12f};
    std::atomic<int> synthMode_{0};

    std::atomic<bool> gateOn_{false}, bassBoostOn_{true};
    std::atomic<float> bassEnv_{0.f}, bassFreq_{82.41f}, drive_{7.5f}, tone_{0.68f};

    float adv(float p, float f) const { p += f / sampleRate_; if (p >= 1.0f) p -= 1.0f; return p; }
    float blepSaw(float t, float freq) const {
        float dt = freq / sampleRate_;
        float y = (2.0f * t) - 1.0f;
        if (t < dt) { float x = t / dt; y -= (x + x - x * x - 1.0f); }
        else if (t > 1.0f - dt) { float x = (t - 1.0f) / dt; y -= (x * x + x + x + 1.0f); }
        return y;
    }
    float nextNoise() { rng_ = rng_ * 1664525u + 1013904223u; return ((static_cast<float>(rng_ >> 8) / 16777216.0f) * 2.0f) - 1.0f; }
    float processAmpCab(float in, float& hp, float& prev, float& lp1, float& lp2, float& mp, float drive, float tone, bool pm) const {
        float tight = 0.986f * (hp + in - prev); prev = in; hp = tight;
        float pre = std::tanh(tight * (1.0f + drive * 0.28f));
        float asym = pre + 0.12f * pre * pre - 0.02f;
        float dist = std::tanh(asym * (1.2f + drive * 0.10f));
        float maxCut = 2400.0f + (tone * 2000.0f);
        float cutoff = pm ? std::min(1350.0f, maxCut * 0.48f) : maxCut;
        float a = std::min(0.88f, (6.283185f * cutoff) / sampleRate_);
        lp1 += a * (dist - lp1); lp2 += a * (lp1 - lp2);
        float aMid = std::min(0.80f, (6.283185f * 1400.0f) / sampleRate_);
        mp += aMid * (lp2 - mp);
        float body = mp * 0.58f + (lp2 - mp) * (pm ? 0.65f : 1.02f);
        return std::tanh(body * 1.12f);
    }
};
