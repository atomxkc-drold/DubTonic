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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.feature.navigation.AppNavHost
import com.dubtonic.app.feature.onboarding.OnboardingScreen
import com.dubtonic.app.feature.player.PlaybackConnection
import com.dubtonic.app.feature.splash.LaunchMark
import com.dubtonic.app.feature.splash.LaunchSplash
import com.dubtonic.app.ui.chrome.ChromeTheme
import com.dubtonic.app.ui.theme.DubTonicTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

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

        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle()
            val ready by settingsRepository.ready.collectAsStateWithLifecycle()
            // Ask only after the welcome screen is gone, so the first-run reveal is not
            // covered by a system dialog.
            LaunchedEffect(ready, settings.onboardingCompleted) {
                if (ready && settings.onboardingCompleted) {
                    requestNotificationPermissionIfNeeded()
                }
            }
            DubTonicTheme {
                ChromeTheme(
                    tintIntensity = settings.ui.tintIntensity,
                    lightBackgroundWhite = settings.ui.lightBackgroundWhite,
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
                            AppNavHost()
                            com.dubtonic.app.feature.sync.SyncStatusBanner(
                                modifier = Modifier
                                    .align(androidx.compose.ui.Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(bottom = 96.dp, start = 16.dp, end = 16.dp),
                            )
                            var splashDone by rememberSaveable { mutableStateOf(false) }
                            if (!splashDone) {
                                LaunchSplash(
                                    reducedMotion = settings.ui.reducedMotion,
                                    onFinished = { splashDone = true },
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
