package com.poppunkdaw.model
import androidx.compose.ui.graphics.Color
enum class TrackType { MASTER, DRUMS, POWER_CHORD }
data class DawTrack(
    val id: String, val name: String, val type: TrackType,
    val accent: Color, val volume: Float = 0.8f
)
val defaultPopPunkTracks = listOf(
    DawTrack("master", "MASTER", TrackType.MASTER, Color(0xFF00E5FF), 0.85f),
    DawTrack("drums", "Drums (Pop Punk)", TrackType.DRUMS, Color(0xFF00E5FF), 0.80f),
    DawTrack("guitar", "Power Chord", TrackType.POWER_CHORD, Color(0xFFFF2A85), 0.75f)
)
