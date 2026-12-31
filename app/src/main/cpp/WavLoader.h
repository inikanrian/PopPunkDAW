#pragma once
#include <android/asset_manager.h>
#include <cstdint>
#include <cstring>
#include <vector>

struct WavSample {
    std::vector<float> data;
    bool loaded() const { return !data.empty(); }
};

inline WavSample loadWavFromAssets(AAssetManager* mgr, const char* path) {
    WavSample out;
    if (!mgr) return out;
    AAsset* asset = AAssetManager_open(mgr, path, AASSET_MODE_BUFFER);
    if (!asset) return out;
    size_t size = AAsset_getLength(asset);
    std::vector<uint8_t> buf(size);
    AAsset_read(asset, buf.data(), size);
    AAsset_close(asset);

    if (size < 44 || std::memcmp(buf.data(), "RIFF", 4) != 0 || std::memcmp(buf.data() + 8, "WAVE", 4) != 0)
        return out;

    uint16_t channels = 1, bitsPerSample = 16;
    size_t pos = 12;
    while (pos + 8 <= size) {
        uint32_t chunkSize = 0;
        std::memcpy(&chunkSize, buf.data() + pos + 4, 4);
        if (std::memcmp(buf.data() + pos, "fmt ", 4) == 0 && pos + 24 <= size) {
            std::memcpy(&channels, buf.data() + pos + 10, 2);
            std::memcpy(&bitsPerSample, buf.data() + pos + 22, 2);
        } else if (std::memcmp(buf.data() + pos, "data", 4) == 0 && bitsPerSample == 16 && channels >= 1) {
            size_t dataStart = pos + 8;
            size_t dataBytes = (dataStart + chunkSize <= size) ? chunkSize : (size - dataStart);
            size_t frames = dataBytes / (2 * channels);
            out.data.resize(frames);
            for (size_t i = 0; i < frames; ++i) {
                int16_t s = 0;
                std::memcpy(&s, buf.data() + dataStart + i * 2 * channels, 2);
                out.data[i] = static_cast<float>(s) / 32768.0f;
            }
            break;
        }
        pos += 8 + chunkSize + (chunkSize & 1);
    }
    return out;
}
