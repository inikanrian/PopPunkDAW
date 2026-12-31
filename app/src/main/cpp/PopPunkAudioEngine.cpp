#include "PopPunkAudioEngine.h"
#include <cmath>

bool PopPunkAudioEngine::start() {
    oboe::AudioStreamBuilder b;
    b.setDirection(oboe::Direction::Output)
     ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
     ->setSharingMode(oboe::SharingMode::Exclusive)
     ->setFormat(oboe::AudioFormat::Float)
     ->setChannelCount(oboe::ChannelCount::Stereo)
     ->setDataCallback(this);
    if (b.openStream(stream_) != oboe::Result::OK || !stream_) return false;
    float sr = static_cast<float>(stream_->getSampleRate());
    drums_.setSampleRate(sr);
    guitar_.setSampleRate(sr);
    return stream_->requestStart() == oboe::Result::OK;
}
void PopPunkAudioEngine::stop() {
    if (stream_) { stream_->requestStop(); stream_->close(); stream_.reset(); }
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
        out[i * 2] = mix; out[i * 2 + 1] = mix;
    }
    return oboe::DataCallbackResult::Continue;
}
