package fr.caddio.app

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import fr.caddio.app.ui.CaddioApp
import kotlin.math.ceil

class MainActivity : ComponentActivity() {
    private val vm: CaddioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false

        splash.setKeepOnScreenCondition { vm.state == null }
        // Le logo monte par à-coups pendant que le ticket sort dessous.
        splash.setOnExitAnimationListener { provider ->
            vm.logoGone = true
            provider.view.setBackgroundColor(Color.TRANSPARENT)
            // Certains lanceurs n'affichent pas l'icône : iconView lève alors une exception.
            val icon = runCatching { provider.iconView }.getOrNull()
            if (icon == null) provider.remove()
            else icon.animate()
                .translationY(-provider.view.height.toFloat())
                .setDuration(900)
                .setInterpolator { ceil(it * 10) / 10 }
                .withEndAction { provider.remove() }
        }
        setContent { CaddioApp(vm) }
    }
}
