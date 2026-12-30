package com.poppunkdaw.ui
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.poppunkdaw.audio.NativeBridge
import com.poppunkdaw.state.DawViewModel

@Composable
fun DawScreen(vm: DawViewModel) {
    val tracks by vm.tracks.collectAsState()
    val isPlaying by vm.isPlaying.collectAsState()
    val bpm by vm.bpm.collectAsState()
    val palmMute by vm.palmMute.collectAsState()
    val chords = listOf("E5" to 40, "F5" to 41, "G5" to 43, "A5" to 45, "B5" to 47, "C5" to 48, "D5" to 50)

    Column(Modifier.fillMaxSize().background(Color(0xFF141414)).padding(12.dp)) {
        Text("PopPunkDAW", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tracks.forEach { t ->
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFF1E1E1E)).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(t.name, color = t.accent, modifier = Modifier.width(150.dp), fontWeight = FontWeight.SemiBold)
                    Slider(
                        value = t.volume,
                        onValueChange = { vm.setTrackVolume(t.id, it) },
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = t.accent, activeTrackColor = t.accent)
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { vm.togglePlay() }) { Text(if (isPlaying) "STOP" else "PLAY") }
            Button(onClick = { vm.changeBpm(-5f) }) { Text("-5") }
            Text("${bpm.toInt()} BPM", color = Color.White, fontWeight = FontWeight.Bold)
            Button(onClick = { vm.changeBpm(5f) }) { Text("+5") }
            Spacer(Modifier.weight(1f))
            FilterChip(selected = palmMute, onClick = { vm.togglePalmMute() }, label = { Text("Palm Mute") })
        }
        Row(Modifier.fillMaxWidth().height(72.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            chords.forEach { (label, midi) ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().background(Color(0xFF2B2B2B))
                        .pointerInput(palmMute) {
                            detectTapGestures(onPress = {
                                NativeBridge.triggerPowerChord(midi, palmMute)
                                tryAwaitRelease()
                                NativeBridge.releasePowerChord()
                            })
                        },
                    contentAlignment = Alignment.Center
                ) { Text(label, color = Color(0xFFFF2A85), fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            }
        }
    }
}
