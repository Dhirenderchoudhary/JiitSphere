package com.jiitsphere.app.core

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

interface SecretStore {
    fun read(key: String): String?
    fun write(key: String, value: String?)
}

class MemoryStore : SecretStore {
    private val values = mutableMapOf<String, String>()
    override fun read(key: String) = values[key]
    override fun write(key: String, value: String?) {
        if (value == null) values.remove(key) else values[key] = value
    }
}

class EncryptedStore(context: Context) : SecretStore {
    private val prefs = EncryptedSharedPreferences.create(
        context,
        "jiitsphere_secure",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    override fun read(key: String): String? = prefs.getString(key, null)
    override fun write(key: String, value: String?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }
}

data class SavedLogin(val token: String, val userId: String, val isDemo: Boolean)

/** Signed-in state, persisted encrypted so a launch restores the portal. */
class AuthState(private val store: SecretStore, private val service: JiitService = JiitService(), resetSession: Boolean = false) {
    private val _login = MutableStateFlow<SavedLogin?>(null)
    val login: StateFlow<SavedLogin?> = _login

    init {
        if (resetSession) listOf("token", "userId", "demo").forEach { store.write(it, null) }
        val token = store.read("token")
        val userId = store.read("userId")
        if (token != null && userId != null) _login.value = SavedLogin(token, userId, store.read("demo") == "1")
    }

    fun signIn(token: String, userId: String, isDemo: Boolean) {
        store.write("token", token)
        store.write("userId", userId)
        store.write("demo", if (isDemo) "1" else "0")
        _login.value = SavedLogin(token, userId, isDemo)
    }

    fun signOut() {
        listOf("token", "userId", "demo").forEach { store.write(it, null) }
        _login.value = null
    }

    fun renew(token: String) {
        val l = _login.value ?: return
        signIn(token, l.userId, l.isDemo)
    }

    /** Validates the restored token and keeps its sliding window alive. */
    suspend fun validateRestoredSession() {
        val l = _login.value ?: return
        try {
            service.me(l.token)["token"].str?.let(::renew)
        } catch (e: ApiError.SessionExpired) {
            signOut()
        } catch (_: Exception) {
        }
    }

    fun targetKey() = "attendanceTarget:${_login.value?.userId?.lowercase() ?: "default"}"

    fun readTarget(): Int = store.read(targetKey())?.toIntOrNull() ?: AttendanceMath.DEFAULT_TARGET
    fun writeTarget(v: Int) = store.write(targetKey(), v.toString())
}
