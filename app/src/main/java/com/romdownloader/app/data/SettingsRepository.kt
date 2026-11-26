package com.romdownloader.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore("settings")

enum class AuthMode { PASSWORD, TOKEN }

data class AppSettings(
    val serverUrl: String = "",
    val authMode: AuthMode = AuthMode.PASSWORD,
    val username: String = "",
    val password: String = "",
    val token: String = "",
    val trustAllCerts: Boolean = false,
    val rootTreeUri: String? = null,
    val signedIn: Boolean = false,
    val consoleConfigs: Map<String, ConsoleConfig> = emptyMap(),
    /** Show games RomM couldn't match to any metadata source. Hidden by default. */
    val showUnidentified: Boolean = false,
    /** Check GitHub for a newer app version on launch. */
    val checkUpdates: Boolean = true,
    /** A release version the user chose to skip. */
    val skippedUpdate: String? = null,
) {
    fun config(id: String) = consoleConfigs[id] ?: ConsoleConfig(id)
    val hasServer get() = serverUrl.isNotBlank() && signedIn
}

class SettingsRepository(private val context: Context) {
    private object K {
        val SERVER = stringPreferencesKey("server_url")
        val MODE = stringPreferencesKey("auth_mode")
        val USER = stringPreferencesKey("username")
        val PASS = stringPreferencesKey("password_enc")
        val TOKEN = stringPreferencesKey("token_enc")
        val TRUST = booleanPreferencesKey("trust_all")
        val ROOT = stringPreferencesKey("root_tree")
        val SIGNED_IN = booleanPreferencesKey("signed_in")
        val CONSOLES = stringPreferencesKey("console_configs")
        val SHOW_UNIDENTIFIED = booleanPreferencesKey("show_unidentified")
        val CHECK_UPDATES = booleanPreferencesKey("check_updates")
        val SKIPPED_UPDATE = stringPreferencesKey("skipped_update")
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val listSer = ListSerializer(ConsoleConfig.serializer())

    val settings: Flow<AppSettings> = context.dataStore.data.map(::toSettings)

    suspend fun current(): AppSettings = settings.first()

    private fun toSettings(p: Preferences): AppSettings {
        val configs = p[K.CONSOLES]?.let { runCatching { json.decodeFromString(listSer, it) }.getOrNull() }
            ?.associateBy { it.consoleId } ?: emptyMap()
        return AppSettings(
            serverUrl = p[K.SERVER] ?: "",
            authMode = runCatching { AuthMode.valueOf(p[K.MODE] ?: "PASSWORD") }.getOrDefault(AuthMode.PASSWORD),
            username = p[K.USER] ?: "",
            password = Crypto.decrypt(p[K.PASS]),
            token = Crypto.decrypt(p[K.TOKEN]),
            trustAllCerts = p[K.TRUST] ?: false,
            rootTreeUri = p[K.ROOT],
            signedIn = p[K.SIGNED_IN] ?: false,
            consoleConfigs = configs,
            showUnidentified = p[K.SHOW_UNIDENTIFIED] ?: false,
            checkUpdates = p[K.CHECK_UPDATES] ?: true,
            skippedUpdate = p[K.SKIPPED_UPDATE],
        )
    }

    suspend fun saveServer(url: String, mode: AuthMode, user: String, pass: String, token: String, trustAll: Boolean) {
        context.dataStore.edit {
            it[K.SERVER] = url
            it[K.MODE] = mode.name
            it[K.USER] = user
            it[K.PASS] = Crypto.encrypt(pass)
            it[K.TOKEN] = Crypto.encrypt(token)
            it[K.TRUST] = trustAll
            it[K.SIGNED_IN] = true
        }
    }

    suspend fun signOut() {
        context.dataStore.edit {
            it[K.SIGNED_IN] = false
            it.remove(K.PASS)
            it.remove(K.TOKEN)
        }
    }

    suspend fun setRootTree(uri: String?) {
        context.dataStore.edit { if (uri == null) it.remove(K.ROOT) else it[K.ROOT] = uri }
    }

    suspend fun setShowUnidentified(v: Boolean) { context.dataStore.edit { it[K.SHOW_UNIDENTIFIED] = v } }
    suspend fun setCheckUpdates(v: Boolean) { context.dataStore.edit { it[K.CHECK_UPDATES] = v } }
    suspend fun skipUpdate(version: String?) {
        context.dataStore.edit { if (version == null) it.remove(K.SKIPPED_UPDATE) else it[K.SKIPPED_UPDATE] = version }
    }

    suspend fun updateConsole(config: ConsoleConfig) {
        context.dataStore.edit { p ->
            val existing = p[K.CONSOLES]?.let { runCatching { json.decodeFromString(listSer, it) }.getOrNull() } ?: emptyList()
            val merged = existing.filter { it.consoleId != config.consoleId } + config
            p[K.CONSOLES] = json.encodeToString(listSer, merged)
        }
    }
}
