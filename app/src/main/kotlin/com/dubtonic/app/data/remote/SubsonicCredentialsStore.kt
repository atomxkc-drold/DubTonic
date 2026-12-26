package com.dubtonic.app.data.remote

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stores a salted token, never the account password. The token keeps working across
 * restarts exactly like a password would.
 *
 * Values live in EncryptedSharedPreferences (Android Keystore). A one-time copy is
 * taken from the old plaintext file if it still exists. If the Keystore is unavailable
 * the store falls back to a private prefs file so login still works.
 */
@Singleton
class SubsonicCredentialsStore @Inject constructor(
    @ApplicationContext context: Context,
) : SubsonicSessionProvider {

    private val preferences = openPreferences(context)

    private val state = MutableStateFlow(readSession())

    /** Observable form of [current], so headers can show the signed-in user. */
    val session: StateFlow<SubsonicSession?> = state.asStateFlow()

    override fun current(): SubsonicSession? = state.value

    fun require(): SubsonicSession = state.value ?: throw SubsonicNotConfiguredException()

    fun save(baseUrl: String, username: String, password: String): SubsonicSession {
        val normalized = SubsonicBaseUrls.normalize(baseUrl)
        require(SubsonicBaseUrls.isValid(normalized)) { "Enter a valid server URL" }
        val salt = SubsonicAuth.newSalt()
        val session = SubsonicSession(
            baseUrl = normalized,
            username = username.trim(),
            salt = salt,
            token = SubsonicAuth.deriveToken(password, salt),
        )
        persist(session)
        return session
    }

    /** Updates the negotiated API version after a successful ping. */
    fun updateApiVersion(apiVersion: String) {
        val current = state.value ?: return
        if (current.apiVersion == apiVersion) return
        persist(current.copy(apiVersion = apiVersion))
    }

    fun clear() {
        preferences.edit().clear().apply()
        state.value = null
    }

    private fun persist(session: SubsonicSession) {
        preferences.edit()
            .putString(KEY_BASE_URL, session.baseUrl)
            .putString(KEY_USERNAME, session.username)
            .putString(KEY_SALT, session.salt)
            .putString(KEY_TOKEN, session.token)
            .putString(KEY_API_VERSION, session.apiVersion)
            .apply()
        state.value = session
    }

    private fun readSession(): SubsonicSession? {
        val baseUrl = preferences.getString(KEY_BASE_URL, null) ?: return null
        val username = preferences.getString(KEY_USERNAME, null) ?: return null
        val salt = preferences.getString(KEY_SALT, null) ?: return null
        val token = preferences.getString(KEY_TOKEN, null) ?: return null
        return SubsonicSession(
            baseUrl = SubsonicBaseUrls.normalize(baseUrl),
            username = username,
            salt = salt,
            token = token,
            apiVersion = preferences.getString(KEY_API_VERSION, null) ?: DEFAULT_API_VERSION,
        )
    }

    internal fun normalizeBaseUrl(value: String): String = SubsonicBaseUrls.normalize(value)

    private companion object {
        const val PREFS_NAME = "subsonic_session"
        const val ENCRYPTED_PREFS_NAME = "subsonic_session_encrypted"
        const val KEY_BASE_URL = "base_url"
        const val KEY_USERNAME = "username"
        const val KEY_SALT = "salt"
        const val KEY_TOKEN = "token"
        const val KEY_API_VERSION = "api_version"
        const val DEFAULT_API_VERSION = "1.16.1"

        fun openPreferences(context: Context): SharedPreferences {
            val plaintext = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val encrypted = runCatching {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    context,
                    ENCRYPTED_PREFS_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                )
            }.getOrNull()
            if (encrypted == null) return plaintext
            migrate(plaintext, encrypted)
            return encrypted
        }

        fun migrate(from: SharedPreferences, to: SharedPreferences) {
            val snapshot = from.all
            if (snapshot.isEmpty()) return
            val editor = to.edit()
            snapshot.forEach { (key, value) ->
                when (value) {
                    is String -> editor.putString(key, value)
                    is Boolean -> editor.putBoolean(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                }
            }
            editor.apply()
            from.edit().clear().apply()
        }
    }
}

class SubsonicNotConfiguredException : IllegalStateException("Music server is not configured")
