package com.githubhub.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.githubhub.app.ui.theme.AppTheme

/**
 * Pengaturan aplikasi yang tidak sensitif. Disimpan di SharedPreferences biasa.
 * Token login TIDAK disimpan di sini (tetap di TokenStore yang terenkripsi).
 */
object AppSettings {
    const val DEFAULT_COMMIT_MESSAGE = "Update project from Android"
    private const val PREFS = "app_settings"
    private const val KEY_NOTIFY = "notify_upload"
    private const val KEY_COMMIT = "default_commit_message"
    private const val KEY_DARK = "dark_theme"

    private var prefs: SharedPreferences? = null

    private val _notifyUpload = MutableStateFlow(true)
    val notifyUpload: StateFlow<Boolean> = _notifyUpload.asStateFlow()

    private val _commitMessage = MutableStateFlow(DEFAULT_COMMIT_MESSAGE)
    val commitMessage: StateFlow<String> = _commitMessage.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val p = try {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        } catch (e: Exception) {
            null
        }
        prefs = p
        _notifyUpload.value = p?.getBoolean(KEY_NOTIFY, true) ?: true
        _commitMessage.value = p?.getString(KEY_COMMIT, DEFAULT_COMMIT_MESSAGE)
            ?.takeIf { it.isNotBlank() } ?: DEFAULT_COMMIT_MESSAGE
        AppTheme.isDark = p?.getBoolean(KEY_DARK, true) ?: true
    }

    fun setDarkTheme(enabled: Boolean) {
        AppTheme.isDark = enabled
        write { it.putBoolean(KEY_DARK, enabled) }
    }

    fun setNotifyUpload(enabled: Boolean) {
        _notifyUpload.value = enabled
        write { it.putBoolean(KEY_NOTIFY, enabled) }
    }

    fun setCommitMessage(message: String) {
        val value = message.trim().ifEmpty { DEFAULT_COMMIT_MESSAGE }
        _commitMessage.value = value
        write { it.putString(KEY_COMMIT, value) }
    }

    private fun write(block: (SharedPreferences.Editor) -> Unit) {
        val editor = prefs?.edit() ?: return
        try {
            block(editor)
            editor.apply()
        } catch (e: Exception) {
            // Nilai tetap berlaku sampai aplikasi ditutup.
        }
    }
}
