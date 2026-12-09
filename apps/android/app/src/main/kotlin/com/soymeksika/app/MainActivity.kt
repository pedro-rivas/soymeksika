package com.soymeksika.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.soymeksika.app.navigation.AppNavigation
import com.soymeksika.app.ui.theme.SoyMeksikaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The app is always dark, so force light status/navigation bar icons.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // Consent (only where required), then the ads SDK and the first rewarded ad, in the background.
        appContainer.ads.start(this)
        setContent {
            SoyMeksikaTheme {
                AppNavigation()
            }
        }
    }
}
