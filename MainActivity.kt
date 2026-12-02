package com.mist.launcher

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {

    private val state by lazy { LauncherState(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            // Lock: jab tak sahi unlock code na ho, sirf LockScreen dikhti hai (LicenseGate.kt).
            var unlocked by remember { mutableStateOf(LicenseGate.isUnlocked(this@MainActivity)) }
            if (unlocked) {
                LauncherRoot(state)
            } else {
                LockScreen(onUnlocked = { unlocked = true })
            }
        }
    }

    // Settings se wapas aane par permission status dobara check hota hai.
    override fun onResume() {
        super.onResume()
        state.refreshPermissions()
    }

    // Home button dabane par saare menus band karke home pe wapas.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            state.closeAll()
        }
    }
}
