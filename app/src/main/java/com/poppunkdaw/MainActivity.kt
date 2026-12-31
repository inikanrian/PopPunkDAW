package com.poppunkdaw
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import com.poppunkdaw.audio.NativeBridge
import com.poppunkdaw.state.DawViewModel
import com.poppunkdaw.ui.DawScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NativeBridge.initAssets(assets)
        NativeBridge.startEngine()
        setContent {
            val vm: DawViewModel = viewModel()
            DawScreen(vm)
        }
    }
    override fun onDestroy() {
        NativeBridge.stopEngine()
        super.onDestroy()
    }
}
