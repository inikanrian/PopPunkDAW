package com.poppunkdaw.ui
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.poppunkdaw.audio.NativeBridge
import com.poppunkdaw.state.CHORD_OPTIONS
import com.poppunkdaw.state.DawViewModel

@Composable
fun DawScreen(vm: DawViewModel) {
    val isPlaying by vm.isPlaying.collectAsState()
    val bpm by vm.bpm.collectAsState()
    val palmMute by vm.palmMute.collectAsState()
    val autoChords by vm.autoChords.collectAsState()
    val curStep by vm.currentStep.collectAsState()
    val curBar by vm.currentBar.collectAsState()
    val grid by vm.grid.collectAsState()
    val chordSlots by vm.chordSlots.collectAsState()
    val preset by vm.drumPreset.collectAsState()
    val drumVol by vm.drumVol.collectAsState()
    val guitarVol by vm.guitarVol.collectAsState()

    val rowNames = listOf("KICK", "SNARE", "HAT", "CRASH")
    val rowColors = listOf(Color(0xFF00E5FF), Color(0xFFFF4081), Color(0xFF76FF03), Color(0xFFFFD740))
    val presetNames = listOf("Pop Punk", "D-Beat", "Half-Time")
    val liveChords = CHORD_OPTIONS.dropLast(1)

    Column(Modifier.fillMaxSize().background(Color(0xFF101014)).padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("PopPunkDAW", color = Color(0xFF00E5FF), fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Button(
                onClick = { vm.togglePlay() },
                colors = ButtonDefaults.buttonColors(containerColor = if (isPlaying) Color(0xFFFF2A85) else Color(0xFF00C853)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(32.dp)
            ) { Text(if (isPlaying) "STOP" else "PLAY", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            TextButton(onClick = { vm.changeBpm(-5f) }, modifier = Modifier.height(32.dp)) { Text("-5", color = Color.White) }
            Text("${bpm.toInt()} BPM", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { vm.changeBpm(5f) }, modifier = Modifier.height(32.dp)) { Text("+5", color = Color.White) }
            FilterChip(selected = autoChords, onClick = { vm.toggleAutoChords() }, label = { Text("Auto Chord", fontSize = 11.sp) }, modifier = Modifier.height(30.dp))
            FilterChip(selected = palmMute, onClick = { vm.togglePalmMute() }, label = { Text("Palm Mute", fontSize = 11.sp) }, modifier = Modifier.height(30.dp))
            Spacer(Modifier.weight(1f))
            Text("D", color = Color(0xFF00E5FF), fontSize = 11.sp)
            Slider(value = drumVol, onValueChange = { vm.setDrumVolume(it) }, modifier = Modifier.width(68.dp).height(24.dp))
            Text("G", color = Color(0xFFFF2A85), fontSize = 11.sp)
            Slider(value = guitarVol, onValueChange = { vm.setGuitarVolume(it) }, modifier = Modifier.width(68.dp).height(24.dp))
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            presetNames.forEachIndexed { idx, name ->
                FilterChip(selected = preset == idx, onClick = { vm.selectPreset(idx) }, label = { Text(name, fontSize = 10.sp) }, modifier = Modifier.height(28.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text("Loop:", color = Color.Gray, fontSize = 11.sp)
            chordSlots.forEachIndexed { slot, optIdx ->
                val active = isPlaying && curBar == slot
                Box(
                    Modifier.weight(1f).height(28.dp).clip(RoundedCornerShape(6.dp))
                        .background(if (active) Color(0xFFFF2A85) else Color(0xFF262630))
                        .clickable { vm.cycleChordSlot(slot) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("B${slot + 1}: ${CHORD_OPTIONS[optIdx].first}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rowNames.forEachIndexed { ch, label ->
                Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(label, color = rowColors[ch], fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(42.dp))
                    grid[ch].forEachIndexed { step, on ->
                        val isPlayhead = isPlaying && curStep == step
                        val bg = when {
                            on && isPlayhead -> Color.White
                            on -> rowColors[ch]
                            isPlayhead -> Color(0xFF3E4A59)
                            (step / 4) % 2 == 0 -> Color(0xFF1F1F27)
                            else -> Color(0xFF2A2A35)
                        }
                        Box(
                            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp))
                                .background(bg).clickable { vm.toggleStep(ch, step) }
                        )
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            liveChords.forEach { (label, midi) ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF252530))
                        .pointerInput(palmMute) {
                            detectTapGestures(onPress = {
                                NativeBridge.triggerPowerChord(midi, palmMute)
                                tryAwaitRelease()
                                NativeBridge.releasePowerChord()
                            })
                        },
                    contentAlignment = Alignment.Center
                ) { Text(label, color = Color(0xFFFF2A85), fontWeight = FontWeight.Bold, fontSize = 13.sp) }
            }
        }
    }
}
