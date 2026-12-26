package com.sonicsphere.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.sonicsphere.service.EngineHub

/** Single activity of Sonic Sphere; all screens are Compose destinations. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        EngineHub.init(applicationContext)
        // Apply the saved accent before the first frame to avoid a colour flash.
        SonicColors.setAccent(AccentTheme.fromKey(EngineHub.get().state.value.accentKey))
        setContent {
            SonicSphereTheme {
                SonicAppRoot()
            }
        }
    }
}
