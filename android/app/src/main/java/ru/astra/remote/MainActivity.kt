package ru.astra.remote

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import ru.astra.remote.ui.screens.ConnectScreen
import ru.astra.remote.ui.screens.PinDialog
import ru.astra.remote.ui.screens.RemoteScreen
import ru.astra.remote.ui.screens.SettingsScreen
import ru.astra.remote.ui.theme.AstraTheme
import ru.astra.remote.ui.theme.Brand

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = SystemBarStyle.dark(Brand.Graphite.toArgb())
        enableEdgeToEdge(statusBarStyle = dark, navigationBarStyle = dark)
        handleIntent(intent)
        setContent {
            AstraTheme {
                Box(Modifier.fillMaxSize().background(Brand.Graphite)) {
                    when {
                        vm.showSettings -> SettingsScreen(vm)
                        vm.connected -> RemoteScreen(vm)
                        else -> ConnectScreen(vm)
                    }
                    PinDialog(vm)
                }
                val msg = vm.message
                LaunchedEffect(msg) {
                    if (msg != null) {
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                        vm.message = null
                    }
                }
                val keepOn = vm.connected && vm.prefs.keepScreenOn
                LaunchedEffect(keepOn) {
                    if (keepOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        vm.onStart()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.getStringExtra("tab")) {
            "touchpad" -> vm.tab = Tab.Touchpad
            "media" -> vm.tab = Tab.Media
            "keyboard" -> vm.tab = Tab.Keyboard
            "3d" -> vm.tool = Tool.Nav3D
            "cad" -> vm.tool = Tool.Cad2D
            "system" -> vm.tab = Tab.System
        }
    }

    /** Phone volume rocker controls the PC volume while the remote is open. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if ((code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            vm.connected && vm.prefs.volumeKeys
        ) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                vm.client.volume(if (code == KeyEvent.KEYCODE_VOLUME_UP) "up" else "down")
                vm.haptics.tick()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
