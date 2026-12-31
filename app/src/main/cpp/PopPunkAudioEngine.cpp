#include "PopPunkAudioEngine.h"
#include <android/log.h>
#include <cmath>

#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "PopPunkDAW", __VA_ARGS__)

bool PopPunkAudioEngine::start() {
    stop();

    // Try LowLatency + Shared first (works with screen recorders & all Android HALs)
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

    oboe::Result srRes = stream_->requestStart();
    if (srRes != oboe::Result::OK) {
        LOGE("requestStart failed: %s", oboe::convertToText(srRes));
        stream_->close();
        stream_.reset();
        return false;
    }
    return true;
}

void PopPunkAudioEngine::stop() {
    if (stream_) {
        stream_->requestStop();
        stream_->close();
        stream_.reset();
    }
}

void PopPunkAudioEngine::setPlaying(bool p) {
    if (p && !playing_.load()) drums_.reset();
    playing_.store(p);
}

oboe::DataCallbackResult PopPunkAudioEngine::onAudioReady(oboe::AudioStream*, void* data, int32_t frames) {
    auto* out = static_cast<float*>(data);
    bool p = playing_.load();
    bool autoC = autoChords_.load();
    bool pm = autoPalmMute_.load();
    float mV = masterVol_.load(), dV = drumVol_.load(), gV = guitarVol_.load();
    for (int32_t i = 0; i < frames; ++i) {
        float d = 0.f;
        if (p) {
            bool newStep = drums_.advance(d);
            d *= dV;
            if (newStep && autoC) {
                int s = drums_.getCurrentStep();
                if (s % 2 == 0) {
                    int midi = chords_[drums_.getCurrentBar()].load();
                    if (midi > 0) guitar_.noteOn(midi, pm && (s != 0));
                }
            }
        }
        float g = guitar_.nextSample() * gV;
        float mix = std::tanh((d + g) * mV);
        out[i * 2] = mix;
        out[i * 2 + 1] = mix;
    }
    return oboe::DataCallbackResult::Continue;
}
