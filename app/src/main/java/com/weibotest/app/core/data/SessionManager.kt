package com.weibotest.app.core.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.weibotest.app.core.network.CookieStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.sessionPrefsDataStore by preferencesDataStore(name = "weibo_session_meta")

sealed interface SessionState {
    data object Loading : SessionState
    data object LoggedOut : SessionState
    data class LoggedIn(
        val uid: String,
        val screenName: String,
        val avatarUrl: String,
    ) : SessionState
    data object DemoMode : SessionState
}

class SessionManager(
    private val context: Context,
    private val cookieStore: CookieStore,
    private val onClearSession: suspend () -> Unit = {},
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val keyUid = stringPreferencesKey("uid")
    private val keyScreenName = stringPreferencesKey("screen_name")
    private val keyAvatarUrl = stringPreferencesKey("avatar_url")
    private val keyDemoMode = booleanPreferencesKey("demo_mode")

    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    val currentUid: String
        get() = when (val s = _state.value) {
            is SessionState.LoggedIn -> s.uid
            SessionState.DemoMode -> DemoWeiboData.DEMO_CURRENT_UID
            else -> ""
        }

    val isDemoMode: Boolean
        get() = _state.value is SessionState.DemoMode

    suspend fun initialize() {
        cookieStore.initialize()
        val prefs = context.sessionPrefsDataStore.data.first()
        val uid = prefs[keyUid].orEmpty()
        val screenName = prefs[keyScreenName].orEmpty()
        val avatarUrl = prefs[keyAvatarUrl].orEmpty()
        val hadDemoFlag = prefs[keyDemoMode] ?: false

        _state.value = if (cookieStore.hasValidSubCookie() && uid.isNotBlank()) {
            SessionState.LoggedIn(
                uid = uid,
                screenName = screenName.ifBlank { "微博用户" },
                avatarUrl = avatarUrl,
            )
        } else {
            if (hadDemoFlag) {
                context.sessionPrefsDataStore.edit { it[keyDemoMode] = false }
            }
            SessionState.LoggedOut
        }
    }

    suspend fun completeWebViewLogin(
        uid: String,
        screenName: String,
        avatarUrl: String,
    ) {
        val resolvedName = screenName.ifBlank { "微博用户" }
        context.sessionPrefsDataStore.edit { prefs ->
            prefs[keyUid] = uid
            prefs[keyScreenName] = resolvedName
            prefs[keyAvatarUrl] = avatarUrl
            prefs[keyDemoMode] = false
        }
        _state.value = SessionState.LoggedIn(
            uid = uid,
            screenName = resolvedName,
            avatarUrl = avatarUrl,
        )
    }

    fun updateAccountMeta(uid: String, screenName: String, avatarUrl: String) {
        if (uid.isBlank()) return
        val current = _state.value
        if (current is SessionState.LoggedIn) {
            _state.value = current.copy(
                uid = uid,
                screenName = screenName.ifBlank { current.screenName },
                avatarUrl = avatarUrl.ifBlank { current.avatarUrl },
            )
        }
        scope.launch {
            context.sessionPrefsDataStore.edit { prefs ->
                prefs[keyUid] = uid
                if (screenName.isNotBlank()) prefs[keyScreenName] = screenName
                if (avatarUrl.isNotBlank()) prefs[keyAvatarUrl] = avatarUrl
            }
        }
    }

    suspend fun enterDemoMode() {
        context.sessionPrefsDataStore.edit { prefs ->
            prefs[keyDemoMode] = true
        }
        _state.value = SessionState.DemoMode
    }

    suspend fun logout() {
        cookieStore.clearAll()
        onClearSession()
        context.sessionPrefsDataStore.edit { it.clear() }
        _state.value = SessionState.LoggedOut
    }
}
