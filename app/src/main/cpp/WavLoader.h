#pragma once
#include <android/asset_manager.h>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <vector>

struct WavSample {
    std::vector<float> data;
    bool loaded() const { return !data.empty(); }
};

inline WavSample parseWavBuffer(const uint8_t* buf, size_t size) {
    WavSample out;
    if (!buf || size < 44) return out;
    if (std::memcmp(buf, "RIFF", 4) != 0 || std::memcmp(buf + 8, "WAVE", 4) != 0)
        return out;

    uint16_t audioFormat = 1, channels = 1, bitsPerSample = 16;
    size_t pos = 12;
    while (pos + 8 <= size) {
        uint32_t chunkSize = 0;
        std::memcpy(&chunkSize, buf + pos + 4, 4);
        if (std::memcmp(buf + pos, "fmt ", 4) == 0 && pos + 24 <= size) {
            std::memcpy(&audioFormat, buf + pos + 8, 2);
            std::memcpy(&channels, buf + pos + 10, 2);
            std::memcpy(&bitsPerSample, buf + pos + 22, 2);
        } else if (std::memcmp(buf + pos, "data", 4) == 0 && channels >= 1 && (audioFormat == 1 || audioFormat == 3)) {
            size_t dataStart = pos + 8;
            size_t dataBytes = (dataStart + chunkSize <= size) ? chunkSize : (size - dataStart);
            size_t bytesPerSample = bitsPerSample / 8;
            if (bytesPerSample == 0) break;
            size_t frameStride = bytesPerSample * channels;
            size_t frames = dataBytes / frameStride;
            out.data.resize(frames);
            for (size_t i = 0; i < frames; ++i) {
                float sum = 0.0f;
                for (uint16_t ch = 0; ch < channels; ++ch) {
                    const uint8_t* p = buf + dataStart + i * frameStride + ch * bytesPerSample;
                    if (audioFormat == 1 && bitsPerSample == 16) {
                        int16_t s = 0;
                        std::memcpy(&s, p, 2);
                        sum += static_cast<float>(s) / 32768.0f;
                    } else if (audioFormat == 3 && bitsPerSample == 32) {
                        float f = 0.0f;
                        std::memcpy(&f, p, 4);
                        sum += f;
                    }
                }
                out.data[i] = sum / static_cast<float>(channels);
            }
            break;
        }
        pos += 8 + chunkSize + (chunkSize & 1);
    }
    return out;
}

inline WavSample loadWavFromAssets(AAssetManager* mgr, const char* path) {
    WavSample out;
    if (!mgr || !path) return out;
    AAsset* asset = AAssetManager_open(mgr, path, AASSET_MODE_BUFFER);
    if (!asset) return out;
    size_t size = AAsset_getLength(asset);
    std::vector<uint8_t> buf(size);
    AAsset_read(asset, buf.data(), size);
    AAsset_close(asset);
    return parseWavBuffer(buf.data(), buf.size());
}

inline WavSample loadWavFromFile(const char* path) {
    WavSample out;
    if (!path) return out;
    FILE* f = std::fopen(path, "rb");
    if (!f) return out;
    std::fseek(f, 0, SEEK_END);
    long sz = std::ftell(f);
    if (sz <= 0 || sz > 32L * 1024L * 1024L) { // max 32MB safety cap
        std::fclose(f);
        return out;
    }
    std::fseek(f, 0, SEEK_SET);
    std::vector<uint8_t> buf(static_cast<size_t>(sz));
    size_t readBytes = std::fread(buf.data(), 1, buf.size(), f);
    std::fclose(f);
    return parseWavBuffer(buf.data(), readBytes);
}
