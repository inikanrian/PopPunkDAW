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
         ->setDataCallback(this);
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
    if (!opened) return false;
    float sr = static_cast<float>(stream_->getSampleRate());
    if (sr <= 0.f) sr = 48000.f;
    drums_.setSampleRate(sr);
    guitar_.setSampleRate(sr);
    if (stream_->requestStart() != oboe::Result::OK) {
        stream_->close(); stream_.reset(); return false;
    }
    return true;
}

void PopPunkAudioEngine::stop() {
    if (stream_) { stream_->requestStop(); stream_->close(); stream_.reset(); }
}

void PopPunkAudioEngine::setPlaying(bool p) {
    if (p && !playing_.load()) drums_.reset();
    playing_.store(p);
}

void PopPunkAudioEngine::rewind() {
    drums_.reset();
}

oboe::DataCallbackResult PopPunkAudioEngine::onAudioReady(oboe::AudioStream*, void* data, int32_t frames) {
    auto* out = static_cast<float*>(data);
    bool p = playing_.load();
    bool dMute = drumMute_.load(), gMute = guitarMute_.load();
    float mV = masterVol_.load(), dV = drumVol_.load(), gV = guitarVol_.load();
    float dP = drumPan_.load(), gP = guitarPan_.load();
    float dL = std::min(1.f, 1.f - dP), dR = std::min(1.f, 1.f + dP);
    float gL = std::min(1.f, 1.f - gP), gR = std::min(1.f, 1.f + gP);

    for (int32_t i = 0; i < frames; ++i) {
        float d = 0.f;
        if (p) {
            bool newStep = drums_.advance(d);
            if (newStep && !gMute) {
                int s16 = drums_.getCurrentStep();
                if (s16 % 2 == 0) {
                    int rIdx = (drums_.getCurrentBar() * 8) + (s16 / 2);
                    int midi = rollMidi_[rIdx].load();
                    if (midi > 0) guitar_.noteOn(midi, rollPm_[rIdx].load());
                }
            }
        }
        float dS = (p && !dMute) ? (d * dV) : 0.f;
        float gS = (!gMute) ? (guitar_.nextSample() * gV) : 0.f;
        out[i * 2]     = std::tanh((dS * dL + gS * gL) * mV);
        out[i * 2 + 1] = std::tanh((dS * dR + gS * gR) * mV);
    }
    return oboe::DataCallbackResult::Continue;
}
