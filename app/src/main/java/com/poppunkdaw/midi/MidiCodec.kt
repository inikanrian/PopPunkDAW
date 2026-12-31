package com.poppunkdaw.midi

import android.content.Context
import android.net.Uri
import com.poppunkdaw.state.PolyNote
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import kotlin.math.roundToInt

data class MidiImportResult(
    val bpm: Float?,
    val notes: List<PolyNote>,
    val summary: String
)

object MidiCodec {
    private const val PPQ = 480 // ticks per quarter note -> 16th step = 120 ticks
    private const val STEP_TICKS = PPQ / 4

    fun midiDir(context: Context): File {
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "midi")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun listMidiFiles(context: Context): List<File> =
        midiDir(context).listFiles { f -> f.isFile && (f.extension.equals("mid", true) || f.extension.equals("midi", true)) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    private fun writeVlq(out: ByteArrayOutputStream, value: Int) {
        var v = value.coerceAtLeast(0)
        val buf = IntArray(5)
        var n = 0
        buf[n++] = v and 0x7F
        v = v ushr 7
        while (v > 0 && n < 5) {
            buf[n++] = (v and 0x7F) or 0x80
            v = v ushr 7
        }
        for (i in n - 1 downTo 0) out.write(buf[i])
    }

    private fun writeInt32(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 24) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun writeInt16(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private data class RawEvent(val tick: Int, val order: Int, val bytes: ByteArray)

    fun exportSongToMidi(
        context: Context,
        projectName: String,
        bpm: Float,
        notes: List<PolyNote>,
        drumGrid: List<List<Boolean>>,
        songBlocks: List<List<Boolean>>
    ): File {
        val safe = projectName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "PopPunk" }
        val outFile = File(midiDir(context), "$safe.mid")

        val events = mutableListOf<RawEvent>()

        // Tempo meta event at tick 0
        val mpqn = (60_000_000.0 / bpm.coerceIn(60f, 260f)).roundToInt()
        events.add(
            RawEvent(
                0, 0,
                byteArrayOf(
                    0xFF.toByte(), 0x51, 0x03,
                    ((mpqn ushr 16) and 0xFF).toByte(),
                    ((mpqn ushr 8) and 0xFF).toByte(),
                    (mpqn and 0xFF).toByte()
                )
            )
        )

        val gmDrumPitches = intArrayOf(36, 38, 42, 49) // Kick, Snare, Hat, Crash

        // Export 8 bars following songBlocks
        for (bar in 0..7) {
            val barTick = bar * 16 * STEP_TICKS
            val gtrOn = songBlocks.getOrNull(1)?.getOrNull(bar) ?: false
            val drmOn = songBlocks.getOrNull(0)?.getOrNull(bar) ?: false

            if (gtrOn) {
                for (n in notes) {
                    val startTick = barTick + n.step.coerceIn(0, 15) * STEP_TICKS
                    val endTick = startTick + n.length.coerceIn(1, 8) * STEP_TICKS - 8
                    val pitch = n.midi.coerceIn(24, 108)
                    val vel = if (n.palmMute) 82 else 112
                    events.add(RawEvent(startTick, 2, byteArrayOf(0x90.toByte(), pitch.toByte(), vel.toByte())))
                    events.add(RawEvent(endTick.coerceAtLeast(startTick + 10), 1, byteArrayOf(0x80.toByte(), pitch.toByte(), 0)))
                }
            }
            if (drmOn) {
                for (ch in 0..3) {
                    val row = drumGrid.getOrNull(ch) ?: continue
                    val pitch = gmDrumPitches[ch]
                    for (s in 0..15) {
                        if (row.getOrNull(s) == true) {
                            val t = barTick + s * STEP_TICKS
                            events.add(RawEvent(t, 2, byteArrayOf(0x99.toByte(), pitch.toByte(), 108)))
                            events.add(RawEvent(t + STEP_TICKS / 2, 1, byteArrayOf(0x89.toByte(), pitch.toByte(), 0)))
                        }
                    }
                }
            }
        }

        events.sortWith(compareBy<RawEvent> { it.tick }.thenBy { it.order })

        val track = ByteArrayOutputStream()
        var lastTick = 0
        for (ev in events) {
            val delta = (ev.tick - lastTick).coerceAtLeast(0)
            lastTick = ev.tick
            writeVlq(track, delta)
            track.write(ev.bytes)
        }
        // End of track
        writeVlq(track, 0)
        track.write(byteArrayOf(0xFF.toByte(), 0x2F, 0x00))

        val trackBytes = track.toByteArray()
        val fileBytes = ByteArrayOutputStream()
        // MThd
        fileBytes.write("MThd".toByteArray(Charsets.US_ASCII))
        writeInt32(fileBytes, 6)
        writeInt16(fileBytes, 0) // Format 0
        writeInt16(fileBytes, 1) // 1 track
        writeInt16(fileBytes, PPQ)
        // MTrk
        fileBytes.write("MTrk".toByteArray(Charsets.US_ASCII))
        writeInt32(fileBytes, trackBytes.size)
        fileBytes.write(trackBytes)

        outFile.writeBytes(fileBytes.toByteArray())
        return outFile
    }

    fun importMidiUri(context: Context, uri: Uri): MidiImportResult {
        return context.contentResolver.openInputStream(uri)?.use { importStream(it) }
            ?: MidiImportResult(null, emptyList(), "Gagal membaca file MIDI")
    }

    fun importMidiFile(file: File): MidiImportResult {
        return file.inputStream().use { importStream(it) }
    }

    private fun readInt16(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    private fun readInt32(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or
            ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or
            (b[off + 3].toInt() and 0xFF)

    private fun importStream(input: InputStream): MidiImportResult {
        val data = input.readBytes()
        if (data.size < 14 || String(data, 0, 4, Charsets.US_ASCII) != "MThd") {
            return MidiImportResult(null, emptyList(), "Header bukan file .mid valid")
        }
        val headerLen = readInt32(data, 4)
        val ppq = readInt16(data, 12).coerceAtLeast(24)
        val stepTicks = (ppq / 4.0).coerceAtLeast(1.0)

        var pos = 8 + headerLen
        var detectedBpm: Float? = null
        val collected = mutableListOf<PolyNote>()

        while (pos + 8 <= data.size) {
            val id = String(data, pos, 4, Charsets.US_ASCII)
            val len = readInt32(data, pos + 4)
            pos += 8
            val end = (pos + len).coerceAtMost(data.size)
            if (id == "MTrk") {
                var i = pos
                var tick = 0
                var runningStatus = 0
                val activeStarts = HashMap<Int, Int>()

                fun readVlq(): Int {
                    var res = 0
                    while (i < end) {
                        val byte = data[i++].toInt() and 0xFF
                        res = (res shl 7) or (byte and 0x7F)
                        if ((byte and 0x80) == 0) break
                    }
                    return res
                }

                while (i < end) {
                    val delta = readVlq()
                    tick += delta
                    if (i >= end) break
                    var status = data[i].toInt() and 0xFF
                    if (status < 0x80) {
                        status = runningStatus
                    } else {
                        i++
                        if (status < 0xF0) runningStatus = status
                    }
                    when {
                        status == 0xFF && i < end -> {
                            val type = data[i++].toInt() and 0xFF
                            val metaLen = readVlq()
                            if (type == 0x51 && metaLen == 3 && i + 3 <= end && detectedBpm == null) {
                                val mpqn = ((data[i].toInt() and 0xFF) shl 16) or
                                    ((data[i + 1].toInt() and 0xFF) shl 8) or
                                    (data[i + 2].toInt() and 0xFF)
                                if (mpqn > 0) detectedBpm = (60_000_000f / mpqn).coerceIn(80f, 240f)
                            }
                            i = (i + metaLen).coerceAtMost(end)
                        }
                        status == 0xF0 || status == 0xF7 -> {
                            val syxLen = readVlq()
                            i = (i + syxLen).coerceAtMost(end)
                        }
                        (status and 0xF0) == 0x90 && i + 1 < end -> {
                            val ch = status and 0x0F
                            val key = data[i++].toInt() and 0x7F
                            val vel = data[i++].toInt() and 0x7F
                            if (ch != 9) { // Skip GM drum channel
                                if (vel > 0) {
                                    activeStarts[key] = tick
                                } else {
                                    val st = activeStarts.remove(key) ?: tick
                                    val step = ((st / stepTicks).roundToInt()) % 16
                                    val noteLen = (((tick - st) / stepTicks).roundToInt()).coerceIn(1, 4)
                                    val pitch = key.coerceIn(48, 72)
                                    if (collected.size < 64) {
                                        collected.add(PolyNote(step, pitch, noteLen, false))
                                    }
                                }
                            }
                        }
                        (status and 0xF0) == 0x80 && i + 1 < end -> {
                            val ch = status and 0x0F
                            val key = data[i++].toInt() and 0x7F
                            i++ // vel
                            if (ch != 9) {
                                val st = activeStarts.remove(key)
                                if (st != null && collected.size < 64) {
                                    val step = ((st / stepTicks).roundToInt()) % 16
                                    val noteLen = (((tick - st) / stepTicks).roundToInt()).coerceIn(1, 4)
                                    val pitch = key.coerceIn(48, 72)
                                    collected.add(PolyNote(step, pitch, noteLen, false))
                                }
                            }
                        }
                        (status and 0xF0) in listOf(0xA0, 0xB0, 0xE0) -> i = (i + 2).coerceAtMost(end)
                        (status and 0xF0) in listOf(0xC0, 0xD0) -> i = (i + 1).coerceAtMost(end)
                        else -> break
                    }
                }
            }
            pos = end
        }

        val dedup = collected.distinctBy { it.step to it.midi }.take(48)
        val bpmText = detectedBpm?.let { " • ${it.roundToInt()} BPM" } ?: ""
        return MidiImportResult(detectedBpm, dedup, "Imported ${dedup.size} notes$bpmText")
    }
}
