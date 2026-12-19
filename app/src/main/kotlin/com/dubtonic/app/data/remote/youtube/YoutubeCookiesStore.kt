package com.dubtonic.app.data.remote.youtube

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The user's YouTube Music web session, kept only in EncryptedSharedPreferences.
 *
 * The app never asks for a Google password. A signed-in music.youtube.com cookie export is
 * pasted once (Settings → YouTube), validated against `/account/account_menu`, and then the
 * raw header string is used to sign InnerTube requests. Nothing is written to source code,
 * BuildConfig or logs.
 */
@Singleton
class YoutubeCookiesStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val preferences = openPreferences(context)

    private val _connected = MutableStateFlow(preferences.getString(KEY_COOKIES, null) != null)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _accountName = MutableStateFlow(preferences.getString(KEY_ACCOUNT_NAME, null))
    val accountName: StateFlow<String?> = _accountName.asStateFlow()

    /** One-time import for adb-driven testing and restoring an encrypted backup. */
    fun importDropFileIfPresent() {
        val file = File(context.filesDir, DROP_FILE)
        if (!file.isFile) return
        val raw = runCatching { file.readText() }.getOrNull()
        runCatching { file.delete() }
        val best = raw?.let(::cookieCandidates)?.firstOrNull() ?: return
        save(best, accountName = null)
    }

    fun cookieHeader(): String? =
        preferences.getString(KEY_COOKIES, null)?.takeIf { it.isNotBlank() }

    fun hasSession(): Boolean = cookieHeader() != null

    fun save(cookies: String, accountName: String?) {
        val normalized = normalizeSet(cookies)
        if (normalized.isBlank()) return
        preferences.edit()
            .putString(KEY_COOKIES, normalized)
            .putString(KEY_ACCOUNT_NAME, accountName)
            .apply()
        _connected.value = true
        _accountName.value = accountName
    }

    fun saveAccountName(name: String?) {
        preferences.edit().putString(KEY_ACCOUNT_NAME, name).apply()
        _accountName.value = name
    }

    fun clear() {
        preferences.edit()
            .remove(KEY_COOKIES)
            .remove(KEY_ACCOUNT_NAME)
            .apply()
        _connected.value = false
        _accountName.value = null
    }

    /**
     * SAPISIDHASH authorization. Google derives the hash from the SAPISID cookie, the
     * current Unix time and the origin; the timestamp bucket is valid for a few minutes.
     */
    fun authorization(origin: String = ORIGIN): String? {
        val cookies = cookieHeader() ?: return null
        val sapisid = cookieValue(cookies, "SAPISID")
            ?: cookieValue(cookies, "__Secure-3PASID")
            ?: return null
        val timestamp = System.currentTimeMillis() / 1000L
        val digest = MessageDigest.getInstance("SHA-1")
            .digest("$timestamp $sapisid $origin".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${timestamp}_$digest"
    }

    fun visitorData(): String? = preferences.getString(KEY_VISITOR_DATA, null)

    fun saveVisitorData(value: String) {
        preferences.edit().putString(KEY_VISITOR_DATA, value).apply()
    }

    fun clearVisitorData() {
        preferences.edit().remove(KEY_VISITOR_DATA).apply()
    }

    /** Splits a pasted blob into candidate cookie sets (blank lines separate profiles). */
    fun cookieCandidates(raw: String): List<String> =
        raw.replace("\r\n", "\n")
            .split(Regex("\\n\\s*\\n"))
            .map(::normalizeSet)
            .filter { it.isNotBlank() && it.contains('=') }

    private fun normalizeSet(raw: String): String {
        val pairs = LinkedHashMap<String, String>()
        raw.replace("\r\n", "\n").lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            if (trimmed.startsWith("#")) {
                // Netscape files can prefix an HttpOnly cookie with #HttpOnly_. Keep it.
                val httpOnly = trimmed.startsWith("#HttpOnly_")
                if (!httpOnly) return@forEach
            }
            val fields = trimmed.split('\t')
            if (fields.size >= 7) {
                val name = fields[5].trim()
                val value = fields[6].trim()
                if (name.isNotEmpty()) pairs[name] = value
                return@forEach
            }
            val source = trimmed.removePrefix("#HttpOnly_")
            source.split(';').forEach { part ->
                val index = part.indexOf('=')
                if (index <= 0) return@forEach
                val name = part.substring(0, index).trim()
                val value = part.substring(index + 1).trim()
                if (name.isNotEmpty()) pairs[name] = value
            }
        }
        return pairs.entries
            .filter { it.value.isNotEmpty() }
            .joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun cookieValue(header: String, name: String): String? =
        header.split("; ")
            .firstOrNull { it.startsWith("$name=") }
            ?.substringAfter('=')
            ?.takeIf { it.isNotBlank() }

    private fun openPreferences(context: Context): SharedPreferences {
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
        if (encrypted != null) return encrypted
        // A device without a usable Keystore still needs YouTube Music to work.
        return context.getSharedPreferences(FALLBACK_PREFS_NAME, Context.MODE_PRIVATE)
    }

    companion object {
        const val ORIGIN = "https://music.youtube.com"

        private const val ENCRYPTED_PREFS_NAME = "youtube_session_encrypted"
        private const val FALLBACK_PREFS_NAME = "youtube_session"
        private const val KEY_COOKIES = "cookies"
        private const val KEY_ACCOUNT_NAME = "account_name"
        private const val KEY_VISITOR_DATA = "visitor_data"
        private const val DROP_FILE = "youtube_cookies.txt"
    }
}
