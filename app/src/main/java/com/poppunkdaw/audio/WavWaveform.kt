package com.poppunkdaw.audio

import java.io.File
import kotlin.math.abs
import kotlin.math.max

object WavWaveform {
    fun loadPeaks(path: String, buckets: Int = 96): List<Float> {
        return try {
            val file = File(path)
            if (!file.exists() || !file.isFile) return emptyList()
            val bytes = file.readBytes()
            if (bytes.size < 44) return emptyList()
            if (String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF") return emptyList()

            val channels = le16(bytes, 22).coerceIn(1, 2)
            val bitsPerSample = le16(bytes, 34)
            var dataStart = 12
            var dataSize = 0
            while (dataStart + 8 <= bytes.size) {
                val id = String(bytes, dataStart, 4, Charsets.US_ASCII)
                val sz = le32(bytes, dataStart + 4)
                if (id == "data") {
                    dataStart += 8
                    dataSize = sz.coerceAtMost(bytes.size - dataStart)
                    break
                }
                dataStart += 8 + sz.coerceAtLeast(0)
            }
            if (dataSize <= 0 || dataStart >= bytes.size) return emptyList()

            val bytesPerSample = when (bitsPerSample) {
                8 -> 1
                16 -> 2
                else -> return emptyList()
            }
            val frameSize = bytesPerSample * channels
            val totalFrames = dataSize / frameSize
            if (totalFrames <= 0) return emptyList()

            val out = FloatArray(buckets)
            val framesPerBucket = max(1, totalFrames / buckets)

            for (b in 0 until buckets) {
                val startFrame = b * framesPerBucket
                val endFrame = ((b + 1) * framesPerBucket).coerceAtMost(totalFrames)
                var peak = 0f
                val step = max(1, (endFrame - startFrame) / 64)
                var f = startFrame
                while (f < endFrame) {
                    val off = dataStart + f * frameSize
                    if (off + bytesPerSample <= bytes.size) {
                        val s = if (bitsPerSample == 16) {
                            val lo = bytes[off].toInt() and 0xFF
                            val hi = bytes[off + 1].toInt()
                            abs(((hi shl 8) or lo) / 32768f)
                        } else {
                            abs(((bytes[off].toInt() and 0xFF) - 128) / 128f)
                        }
                        if (s > peak) peak = s
                    }
                    f += step
                }
                out[b] = peak.coerceIn(0f, 1f)
            }
            out.toList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun le16(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)

    private fun le32(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or
            ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16) or
            ((b[o + 3].toInt() and 0xFF) shl 24)
}
