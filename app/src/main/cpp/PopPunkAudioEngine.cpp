#include "PopPunkAudioEngine.h"
#include <android/log.h>
#include <cmath>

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

    bool opened = tryOpen(oboe::PerformanceMode::LowLatency, oboe::SharingMode::Shared)
               || tryOpen(oboe::PerformanceMode::None, oboe::SharingMode::Shared)
               || tryOpen(oboe::PerformanceMode::None, oboe::SharingMode::Exclusive);
    if (!opened) { streamRunning_.store(false); return false; }

    int srInt = stream_->getSampleRate();
    float sr = srInt > 0 ? static_cast<float>(srInt) : 48000.f;
    currentSr_.store(static_cast<int>(sr));
    drums_.setSampleRate(sr);
    guitar_.setSampleRate(sr);
    delayBuf_.fill(0.f);
    delayIdx_ = 0;

    if (stream_->requestStart() != oboe::Result::OK) {
        stream_->close();
        stream_.reset();
        streamRunning_.store(false);
        return false;
    }
    streamRunning_.store(true);
    return true;
}

void PopPunkAudioEngine::stop() {
    streamRunning_.store(false);
    if (stream_) {
        stream_->requestStop();
        stream_->close();
        stream_.reset();
    }
}

void PopPunkAudioEngine::onErrorAfterClose(oboe::AudioStream*, oboe::Result error) {
    LOGE("Oboe errorAfterClose: %s — restarting", oboe::convertToText(error));
    streamRunning_.store(false);
    start();
}

void PopPunkAudioEngine::setPlaying(bool p) {
    if (p && !playing_.load()) drums_.reset();
    playing_.store(p);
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
    float gL = std::min(1.f, 1.f - gP), gR = std::min(1.f, 1.f + gP);
    float bL = std::min(1.f, 1.f - bP), bR = std::min(1.f, 1.f + bP);
    float revMix = reverbMix_.load();
    bool dly = delayOn_.load();

    size_t tapOffset = dly ? 11000 : 4200;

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
                    int midi = rollMidi_[rIdx].load();
                    if (midi > 0) {
                        if (blockG && allowG) guitar_.noteOn(midi, rollPm_[rIdx].load());
                        if (blockB && allowB) guitar_.bassNoteOn(midi);
                    }
                }
            }
        }

        float dS = (p && allowD) ? (d * dV) : 0.f;
        float gS = allowG ? (guitar_.nextGuitarSample() * gV) : 0.f;
        float bS = allowB ? (guitar_.nextBassSample() * bV) : 0.f;

        // Lightweight room reverb / slapback delay send
        size_t readIdx = (delayIdx_ + delayBuf_.size() - tapOffset) % delayBuf_.size();
        float wet = delayBuf_[readIdx];
        delayBuf_[delayIdx_] = std::tanh((gS * 0.65f + dS * 0.25f) + wet * (dly ? 0.42f : 0.22f));
        delayIdx_ = (delayIdx_ + 1) % delayBuf_.size();

        float rev = wet * (dly ? (revMix + 0.18f) : revMix);
        float mixL = (dS * dL + gS * gL + bS * bL + rev) * mV;
        float mixR = (dS * dR + gS * gR + bS * bR + rev) * mV;
        out[i * 2]     = std::tanh(mixL);
        out[i * 2 + 1] = std::tanh(mixR);
    }
    return oboe::DataCallbackResult::Continue;
}
