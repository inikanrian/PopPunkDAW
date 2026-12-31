#include "PopPunkAudioEngine.h"
#include <android/log.h>
#include <cmath>
#include <cstdio>
#include <cstdint>
#include <vector>

#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "PopPunkDAW", __VA_ARGS__)

bool PopPunkAudioEngine::start() {
    stop();
    auto tryOpen = [&](oboe::PerformanceMode perf, oboe::SharingMode share) -> bool {
        oboe::AudioStreamBuilder b;
        b.setDirection(oboe::Direction::Output)
         ->setPerformanceMode(perf)
         ->setSharingMode(share)
         ->setFormat(oboe::AudioFormat::Float)
         ->setChannelCount(oboe::ChannelCount::Stereo)
         ->setSampleRateConversionQuality(oboe::SampleRateConversionQuality::Medium)
         ->setDataCallback(this)
         ->setErrorCallback(this);
        oboe::Result r = b.openStream(stream_);
        if (r != oboe::Result::OK || !stream_) {
            LOGE("openStream failed: %s", oboe::convertToText(r));
            stream_.reset();
            return false;
        }
        return true;
    };

    bool opened = false;
    if (lowLatencyMode_.load()) {
        opened = tryOpen(oboe::PerformanceMode::LowLatency, oboe::SharingMode::Shared)
              || tryOpen(oboe::PerformanceMode::None, oboe::SharingMode::Shared);
    } else {
        opened = tryOpen(oboe::PerformanceMode::None, oboe::SharingMode::Shared)
              || tryOpen(oboe::PerformanceMode::LowLatency, oboe::SharingMode::Shared);
    }
    if (!opened) { streamRunning_.store(false); return false; }

    int srInt = stream_->getSampleRate();
    float sr = srInt > 0 ? static_cast<float>(srInt) : 48000.f;
    currentSr_.store(static_cast<int>(sr));
    drums_.setSampleRate(sr);
    guitar_.setSampleRate(sr);
    delayBuf_.fill(0.f);
    chorusBuf_.fill(0.f);
    delayIdx_ = 0; chorusIdx_ = 0;
    delaySleepFrames_ = 0;

    if (stream_->requestStart() != oboe::Result::OK) {
        stream_->close(); stream_.reset(); streamRunning_.store(false); return false;
    }
    streamRunning_.store(true);
    return true;
}

void PopPunkAudioEngine::stop() {
    streamRunning_.store(false);
    if (stream_) { stream_->requestStop(); stream_->close(); stream_.reset(); }
}

void PopPunkAudioEngine::setLowLatencyMode(bool on) {
    if (lowLatencyMode_.load() == on) return;
    lowLatencyMode_.store(on);
    if (streamRunning_.load()) start();
}

void PopPunkAudioEngine::onErrorAfterClose(oboe::AudioStream*, oboe::Result error) {
    LOGE("Oboe errorAfterClose: %s — restarting", oboe::convertToText(error));
    streamRunning_.store(false);
    start();
}

void PopPunkAudioEngine::setPlaying(bool p) {
    if (p && !playing_.load()) { drums_.reset(); guitar_.releaseAll(); delaySleepFrames_ = 0; }
    else if (!p) guitar_.releaseAll();
    playing_.store(p);
}

static inline void apply3BandEq(float& s, float& lp, float& hp, float aLow, float aHigh, float gL, float gM, float gH) {
    lp += aLow * (s - lp);
    hp += aHigh * (s - hp);
    float low = lp;
    float high = s - hp;
    float mid = s - low - high;
    s = low * gL + mid * gM + high * gH;
}

oboe::DataCallbackResult PopPunkAudioEngine::onAudioReady(oboe::AudioStream*, void* data, int32_t frames) {
    auto* out = static_cast<float*>(data);
    bool p = playing_.load();
    int solo = soloTrack_.load();
    bool allowD = (solo == -1 || solo == 0);
    bool allowG = (solo == -1 || solo == 1);
    bool allowB = (solo == -1 || solo == 2);

    float mV = masterVol_.load(), dV = drumVol_.load(), gV = guitarVol_.load(), bV = bassVol_.load();
    float dP = drumPan_.load(), gP = guitarPan_.load(), bP = bassPan_.load();
    float dL = std::min(1.f, 1.f - dP), dR = std::min(1.f, 1.f + dP);
    float gPanL = std::min(1.f, 1.f - gP), gPanR = std::min(1.f, 1.f + gP);
    float bL = std::min(1.f, 1.f - bP), bR = std::min(1.f, 1.f + bP);
    float revMix = reverbMix_.load();
    bool dly = delayOn_.load(), chor = chorusOn_.load(), sClip = softClipOn_.load(), lim = limiterOn_.load();
    float gL = eqLow_.load(), gM = eqMid_.load(), gH = eqHigh_.load();

    float sr = currentSr_.load() > 0 ? static_cast<float>(currentSr_.load()) : 48000.f;
    float aLow = std::min(0.5f, (6.283185f * 240.f) / sr);
    float aHigh = std::min(0.85f, (6.283185f * 2800.f) / sr);
    size_t tapOffset = dly ? 11000 : 4200;
    int sleepLimit = std::max(4800, static_cast<int>(sr) * 3 / 2);
    int step8Samples = static_cast<int>((sr * 60.0f) / (drums_.getBpm() * 2.0f));

    for (int32_t i = 0; i < frames; ++i) {
        float d = 0.f;
        if (p) {
            int bar = drums_.getCurrentBar();
            bool blockD = blockActive_[0][bar].load();
            bool blockG = blockActive_[1][bar].load();
            bool blockB = blockActive_[2][bar].load();
            bool blockC = blockActive_[3][bar].load();

            bool newStep = drums_.advance(blockD && allowD, blockC && allowD, d);
            if (newStep) {
                int s16 = drums_.getCurrentStep();
                if (s16 % 2 == 0) {
                    int rIdx = ((bar % 4) * 8) + (s16 / 2);
                    int lowestMidi = 0;
                    for (int n = 0; n < kRollNotes; ++n) {
                        uint8_t len = polyLen_[n][rIdx].load();
                        if (len > 0) {
                            int midi = kBaseMidi + n;
                            if (lowestMidi == 0) lowestMidi = midi;
                            if (blockG && allowG) guitar_.triggerNote(midi, polyPm_[n][rIdx].load(), step8Samples * len);
                        }
                    }
                    if (lowestMidi > 0 && blockB && allowB) guitar_.bassNoteOn(lowestMidi);
                }
            }
        }

        float dS = (p && allowD) ? (d * dV) : 0.f;
        float gRawL = 0.f, gRawR = 0.f;
        if (allowG) { guitar_.nextGuitarStereo(gRawL, gRawR); gRawL *= gV; gRawR *= gV; }
        float bS = allowB ? (guitar_.nextBassSample() * bV) : 0.f;

        float gMono = 0.5f * (gRawL + gRawR);
        float dryEnergy = std::fabs(dS) + std::fabs(gMono) + std::fabs(bS);

        // Stereo Chorus / Enhancer
        if (chor && dryEnergy > 1e-4f) {
            chorusLfo_ += 1.6f / sr; if (chorusLfo_ >= 1.f) chorusLfo_ -= 1.f;
            float mod = 240.f + 120.f * std::sin(chorusLfo_ * 6.283185f);
            size_t cRead = (chorusIdx_ + chorusBuf_.size() - static_cast<size_t>(mod)) % chorusBuf_.size();
            float cWet = chorusBuf_[cRead];
            chorusBuf_[chorusIdx_] = gMono;
            chorusIdx_ = (chorusIdx_ + 1) % chorusBuf_.size();
            gRawL += cWet * 0.25f;
            gRawR -= cWet * 0.25f;
        }

        // Delay / Reverb with CPU sleep when silent
        float rev = 0.f;
        if (p || dryEnergy > 1e-4f || delaySleepFrames_ < sleepLimit) {
            size_t readIdx = (delayIdx_ + delayBuf_.size() - tapOffset) % delayBuf_.size();
            float wet = delayBuf_[readIdx];
            delayBuf_[delayIdx_] = std::tanh((gMono * 0.65f + dS * 0.25f) + wet * (dly ? 0.42f : 0.22f));
            delayIdx_ = (delayIdx_ + 1) % delayBuf_.size();
            rev = wet * (dly ? (revMix + 0.16f) : revMix);
            if (dryEnergy < 1e-4f && std::fabs(wet) < 1e-4f && !p) delaySleepFrames_++;
            else delaySleepFrames_ = 0;
        }

        float mixL = (dS * dL + gRawL * gPanL + bS * bL + rev) * mV;
        float mixR = (dS * dR + gRawR * gPanR + bS * bR + rev) * mV;

        // 3-Band Parametric EQ
        apply3BandEq(mixL, eqLowL_, eqHighL_, aLow, aHigh, gL, gM, gH);
        apply3BandEq(mixR, eqLowR_, eqHighR_, aLow, aHigh, gL, gM, gH);

        // Soft Clipper
        if (sClip) { mixL = std::tanh(mixL * 1.15f); mixR = std::tanh(mixR * 1.15f); }
        // Master Limiter
        if (lim) { mixL = std::clamp(mixL, -0.95f, 0.95f); mixR = std::clamp(mixR, -0.95f, 0.95f); }

        out[i * 2]     = mixL;
        out[i * 2 + 1] = mixR;
    }
    return oboe::DataCallbackResult::Continue;
}

static void writeLe32(FILE* f, uint32_t v) { uint8_t b[4]={uint8_t(v&255),uint8_t((v>>8)&255),uint8_t((v>>16)&255),uint8_t((v>>24)&255)}; std::fwrite(b,1,4,f); }
static void writeLe16(FILE* f, uint16_t v) { uint8_t b[2]={uint8_t(v&255),uint8_t((v>>8)&255)}; std::fwrite(b,1,2,f); }

bool PopPunkAudioEngine::renderSongToWav(const char* outPath, int sampleRate) {
    if (!outPath) return false;
    exportCancel_.store(false); exportProgress_.store(0);
    int sr = (sampleRate == 44100 || sampleRate == 48000) ? sampleRate : 48000;
    float bpm = drums_.getBpm();
    int songFrames = static_cast<int>((static_cast<double>(sr) * 60.0 / bpm) * 4.0 * kSongBars);
    int tailMaxFrames = sr * 2;
    int step8Samples = static_cast<int>((static_cast<float>(sr) * 60.0f) / (bpm * 2.0f));

    DrumSequencer offDrums; drums_.copyPatternAndSamplesTo(offDrums); offDrums.setSampleRate(static_cast<float>(sr)); offDrums.reset();
    PowerChordSynth offGuitar; guitar_.copySamplerTo(offGuitar);
    offGuitar.setSampleRate(static_cast<float>(sr));
    offGuitar.setDrive(guitarDriveCache_.load()); offGuitar.setTone(guitarToneCache_.load());
    offGuitar.setGateOn(gateOnCache_.load()); offGuitar.setBassBoostOn(bassBoostCache_.load());

    std::array<float, 16384> offDelay{}; size_t offDelayIdx = 0;
    float mV=masterVol_.load(), dV=drumVol_.load(), gV=guitarVol_.load(), bV=bassVol_.load();
    float dP=drumPan_.load(), gP=guitarPan_.load(), bP=bassPan_.load();
    float dL=std::min(1.f,1.f-dP), dR=std::min(1.f,1.f+dP), gPanL=std::min(1.f,1.f-gP), gPanR=std::min(1.f,1.f+gP), bL=std::min(1.f,1.f-bP), bR=std::min(1.f,1.f+bP);
    float revMix=reverbMix_.load(); bool dly=delayOn_.load(); size_t tapOffset = dly ? 11000 : 4200;

    FILE* f = std::fopen(outPath, "wb"); if (!f) return false;
    uint8_t header[44] = {}; std::fwrite(header, 1, 44, f);
    int totalWritten = 0, silentTail = 0, maxFrames = songFrames + tailMaxFrames;
    std::vector<int16_t> chunk(2048); size_t chunkPos = 0;

    for (int i = 0; i < maxFrames; ++i) {
        if (exportCancel_.load()) { std::fclose(f); std::remove(outPath); exportProgress_.store(0); return false; }
        bool inSong = (i < songFrames); float d = 0.f;
        if (inSong) {
            int bar = offDrums.getCurrentBar();
            bool blockD=blockActive_[0][bar].load(), blockG=blockActive_[1][bar].load(), blockB=blockActive_[2][bar].load(), blockC=blockActive_[3][bar].load();
            if (offDrums.advance(blockD, blockC, d)) {
                int s16 = offDrums.getCurrentStep();
                if (s16 % 2 == 0) {
                    int rIdx = ((bar % 4) * 8) + (s16 / 2), lowestMidi = 0;
                    for (int n = 0; n < kRollNotes; ++n) {
                        uint8_t len = polyLen_[n][rIdx].load();
                        if (len > 0) { int midi = kBaseMidi + n; if (lowestMidi == 0) lowestMidi = midi; if (blockG) offGuitar.triggerNote(midi, polyPm_[n][rIdx].load(), step8Samples * len); }
                    }
                    if (lowestMidi > 0 && blockB) offGuitar.bassNoteOn(lowestMidi);
                }
            }
        }
        float dS = inSong ? (d * dV) : 0.f, gRawL = 0.f, gRawR = 0.f;
        offGuitar.nextGuitarStereo(gRawL, gRawR); gRawL *= gV; gRawR *= gV;
        float bS = offGuitar.nextBassSample() * bV, gMono = 0.5f * (gRawL + gRawR);
        size_t readIdx = (offDelayIdx + offDelay.size() - tapOffset) % offDelay.size();
        float wet = offDelay[readIdx];
        offDelay[offDelayIdx] = std::tanh((gMono * 0.65f + dS * 0.25f) + wet * (dly ? 0.42f : 0.22f));
        offDelayIdx = (offDelayIdx + 1) % offDelay.size();
        float rev = wet * (dly ? (revMix + 0.16f) : revMix);
        float mixL = std::clamp(std::tanh((dS * dL + gRawL * gPanL + bS * bL + rev) * mV), -1.f, 1.f);
        float mixR = std::clamp(std::tanh((dS * dR + gRawR * gPanR + bS * bR + rev) * mV), -1.f, 1.f);
        chunk[chunkPos++] = static_cast<int16_t>(mixL * 32767.f);
        chunk[chunkPos++] = static_cast<int16_t>(mixR * 32767.f);
        totalWritten++;
        if (chunkPos >= chunk.size()) { std::fwrite(chunk.data(), sizeof(int16_t), chunkPos, f); chunkPos = 0; }
        if ((i & 4095) == 0) exportProgress_.store(std::clamp((i * 100) / maxFrames, 1, 99));
        if (!inSong) { if (std::fabs(mixL) < 1e-4f && std::fabs(mixR) < 1e-4f) { if (++silentTail > sr / 4) break; } else silentTail = 0; }
    }
    if (chunkPos > 0) std::fwrite(chunk.data(), sizeof(int16_t), chunkPos, f);
    uint32_t dataBytes = static_cast<uint32_t>(totalWritten) * 4u;
    std::fseek(f, 0, SEEK_SET);
    std::fwrite("RIFF",1,4,f); writeLe32(f,36u+dataBytes); std::fwrite("WAVEfmt ",1,8,f); writeLe32(f,16u);
    writeLe16(f,1u); writeLe16(f,2u); writeLe32(f,uint32_t(sr)); writeLe32(f,uint32_t(sr)*4u); writeLe16(f,4u); writeLe16(f,16u);
    std::fwrite("data",1,4,f); writeLe32(f,dataBytes); std::fclose(f);
    exportProgress_.store(100);
    return true;
}
