package com.dubtonic.app.data.remote

import com.dubtonic.app.core.model.ServerHealth
import com.dubtonic.app.core.model.ServerHealthGrade
import com.dubtonic.app.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Measures how long a real Subsonic `ping` takes, so Settings and Now Playing can show
 * a green/amber/red connection dot instead of a binary "connected" claim.
 *
 * Polling is lazy: the loop only runs while a screen collects [health], and stops five
 * seconds after the last collector leaves. The privacy kill-switch and a signed-out
 * session both short-circuit to DISABLED, so no request leaves the phone.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ServerHealthMonitor @Inject constructor(
    private val api: SubsonicApi,
    private val urls: SubsonicUrls,
    private val credentials: SubsonicCredentialsStore,
    private val settings: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Bumped by [refresh] to restart the loop with an immediate sample. */
    private val refreshTick = MutableStateFlow(0L)

    val health: StateFlow<ServerHealth> = combine(
        credentials.session.map { it != null }.distinctUntilChanged(),
        settings.settings.map { it.ui.privacyKillSwitch }.distinctUntilChanged(),
        refreshTick,
    ) { configured, privacy, _ ->
        configured to privacy
    }.flatMapLatest { (configured, privacy) ->
        if (!configured || privacy) {
            flowOf(
                ServerHealth(
                    grade = ServerHealthGrade.DISABLED,
                    checkedAtMillis = System.currentTimeMillis(),
                ),
            )
        } else {
            flow {
                while (true) {
                    emit(measure())
                    delay(POLL_INTERVAL_MS)
                }
            }
        }
    }.stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = ServerHealth(),
    )

    /** Ask for a fresh sample now; the next UI frame gets the result. */
    fun refresh() {
        refreshTick.value = refreshTick.value + 1
    }

    private suspend fun measure(): ServerHealth {
        if (credentials.current() == null) {
            return ServerHealth(
                grade = ServerHealthGrade.DISABLED,
                checkedAtMillis = System.currentTimeMillis(),
            )
        }
        val startedAt = System.nanoTime()
        return try {
            // The normal client has 15 s connect/30 s read timeouts. A health probe should
            // never wait that long, so cap the whole call and treat a timeout as offline.
            val ping = withTimeoutOrNull(PROBE_TIMEOUT_MS) {
                // A cache-busting query keeps the sample an honest network round-trip;
                // the shared OkHttp client has a 64 MB GET cache.
                api.ping(urls.rest("ping") + "?ts=${System.nanoTime()}").validated()
            }
            val checkedAt = System.currentTimeMillis()
            if (ping == null) {
                ServerHealth(grade = ServerHealthGrade.OFFLINE, checkedAtMillis = checkedAt)
            } else {
                val millis = ((System.nanoTime() - startedAt) / 1_000_000L).toInt()
                ServerHealth(
                    millis = millis,
                    grade = ServerHealth.gradeFor(millis),
                    checkedAtMillis = checkedAt,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ServerHealth(
                grade = ServerHealthGrade.OFFLINE,
                checkedAtMillis = System.currentTimeMillis(),
            )
        }
    }

    private companion object {
        const val POLL_INTERVAL_MS = 30_000L
        const val STOP_TIMEOUT_MS = 5_000L
        const val PROBE_TIMEOUT_MS = 6_000L
    }
}
