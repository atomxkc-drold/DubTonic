package com.dubtonic.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.feature.hints.ContextualHintsHost
import com.dubtonic.app.feature.navigation.AppNavHost
import com.dubtonic.app.feature.onboarding.OnboardingScreen
import com.dubtonic.app.feature.player.PlaybackConnection
import com.dubtonic.app.feature.splash.LaunchMark
import com.dubtonic.app.feature.splash.LaunchSplash
import com.dubtonic.app.ui.chrome.ChromeTheme
import com.dubtonic.app.ui.chrome.LocalDarkTheme
import com.dubtonic.app.ui.chrome.LocalThemeMode
import com.dubtonic.app.ui.theme.DubTonicTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var playbackConnection: PlaybackConnection

    /** Read at the root so the tint control reaches every glass surface. */
    @Inject
    lateinit var settingsRepository: SettingsRepository

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Denial only affects the notification; playback still works. */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        playbackConnection.connect()

        val activityWindow = window
        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle()
            val ready by settingsRepository.ready.collectAsStateWithLifecycle()
            var nowPlayingVisible by rememberSaveable { mutableStateOf(false) }
            val baseDensity = LocalDensity.current
            val uiScale = settings.ui.uiScale.coerceIn(0.80f, 1.20f)
            val themeMode = settings.ui.themeMode.uppercase()
            val darkTheme = when (themeMode) {
                "LIGHT" -> false
                "DARK" -> true
                else -> isSystemInDarkTheme()
            }
            LaunchedEffect(settings.systemBars, nowPlayingVisible, darkTheme) {
                val controller = WindowCompat.getInsetsController(
                    activityWindow,
                    activityWindow.decorView,
                )
                // Light mode needs dark status/navigation icons so the text stays readable
                // over the light canvas; dark mode keeps light icons.
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
                val navVisible = settings.systemBars.navigationBar.visibleOn(nowPlayingVisible)
                // Hiding the nav bar with sticky-transient behaviour steals the edge swipe
                // from Android's back gesture. Use BEHAVIOR_DEFAULT while it is hidden so
                // gesture back keeps working on every screen; the Settings toggle restores it.
                controller.systemBarsBehavior = if (navVisible) {
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                } else {
                    WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                }
                if (settings.systemBars.statusBar.visibleOn(nowPlayingVisible)) {
                    controller.show(WindowInsetsCompat.Type.statusBars())
                } else {
                    controller.hide(WindowInsetsCompat.Type.statusBars())
                }
                if (navVisible) {
                    controller.show(WindowInsetsCompat.Type.navigationBars())
                } else {
                    controller.hide(WindowInsetsCompat.Type.navigationBars())
                }
            }
            // Ask only after the welcome screen is gone, so the first-run reveal is not
            // covered by a system dialog.
            LaunchedEffect(ready, settings.onboardingCompleted) {
                if (ready && settings.onboardingCompleted) {
                    requestNotificationPermissionIfNeeded()
                }
            }
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = baseDensity.density * uiScale,
                    fontScale = baseDensity.fontScale * uiScale,
                ),
                LocalThemeMode provides themeMode,
                LocalDarkTheme provides darkTheme,
            ) {
            DubTonicTheme(darkTheme = darkTheme) {
                ChromeTheme(
                    tintIntensity = settings.ui.tintIntensity,
                    lightBackgroundWhite = settings.ui.lightBackgroundWhite,
                    builtInTheme = settings.ui.builtInTheme,
                ) {
                    when {
                        // The first frame waits for the stored flag. Guessing either way
                        // flashes the wrong screen before DataStore answers.
                        !ready -> com.dubtonic.app.feature.splash.LaunchMark()

                        !settings.onboardingCompleted -> OnboardingScreen(
                            reducedMotion = settings.ui.reducedMotion,
                        )

                        else -> androidx.compose.foundation.layout.Box(
                            Modifier.fillMaxSize(),
                        ) {
                            AppNavHost(
                                onNowPlayingChanged = { nowPlayingVisible = it },
                            )
                            com.dubtonic.app.feature.sync.SyncStatusBanner(
                                modifier = Modifier
                                    .align(androidx.compose.ui.Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(bottom = 96.dp, start = 16.dp, end = 16.dp),
                            )
                            var splashDone by rememberSaveable { mutableStateOf(false) }
                            val scope = rememberCoroutineScope()
                            if (!splashDone) {
                                LaunchSplash(
                                    reducedMotion = settings.ui.reducedMotion,
                                    onFinished = { splashDone = true },
                                )
                            }
                            ContextualHintsHost(
                                hints = settings.hints,
                                active = splashDone,
                                onScreenSeen = { screen ->
                                    scope.launch {
                                        settingsRepository.update { current ->
                                            current.copy(
                                                hints = current.hints.copy(
                                                    visitedScreens = (current.hints.visitedScreens + screen)
                                                        .distinct(),
                                                ),
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

}
