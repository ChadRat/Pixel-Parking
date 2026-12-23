package com.example.util

import android.content.Context
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.getAppStrings
import com.example.ui.i18n.getSavedAppLanguage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Manages the What's New window triggers and release notes.
 *
 * Characteristics:
 * - Decoupled from GitHub releases.
 * - Displays dynamically translated notes according to the active language (English / Greek).
 * - Allows developer override in developer options.
 */
object WhatsNewManager {

    private const val PREFS_NAME = "pixel_parking_whats_new"
    private const val KEY_LAST_SEEN_MESSAGE = "last_seen_message"
    private const val KEY_LAST_SEEN_CANONICAL_ID = "last_seen_canonical_id"
    private const val KEY_LAST_SEEN_VERSION_CODE = "last_seen_version_code"
    private const val KEY_CUSTOM_DEV_MESSAGE = "custom_dev_message"
    private const val KEY_PENDING_SHOW = "pending_show"

    /**
     * Default What's New message for the latest version.
     */
    const val CURRENT_MESSAGE: String =
        "Finally the Walk Away feature is stable and power efficient so feel free to try it out :)"

    private val _showWhatsNewEvent = MutableSharedFlow<String>(
        replay = 0,
        extraBufferCapacity = 1
    )
    val showWhatsNewEvent = _showWhatsNewEvent.asSharedFlow()

    /**
     * Language-independent identifier for the currently active release note so switching
     * between English and Greek does not falsely mark the message as unseen.
     */
    fun getCanonicalMessageId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val customDev = prefs.getString(KEY_CUSTOM_DEV_MESSAGE, null)
        return if (!customDev.isNullOrBlank()) {
            "custom:$customDev"
        } else {
            "default:${com.example.BuildConfig.VERSION_CODE}:$CURRENT_MESSAGE"
        }
    }

    /**
     * Retrieves the active message. If a developer custom message is configured, it is returned;
     * otherwise the localized whatsNewMessage from strings (or current saved language) is used.
     */
    fun getActiveMessage(context: Context, strings: AppStrings? = null): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val customDev = prefs.getString(KEY_CUSTOM_DEV_MESSAGE, null)
        if (!customDev.isNullOrBlank()) return customDev

        return strings?.whatsNewMessage
            ?: getAppStrings(context.getSavedAppLanguage()).whatsNewMessage
    }

    /**
     * Allows developer to change the message.
     * When changed, emits the event immediately.
     */
    fun setDeveloperMessage(context: Context, newMessage: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_CUSTOM_DEV_MESSAGE, newMessage).apply()

        if (hasMessageChanged(context)) {
            _showWhatsNewEvent.tryEmit(newMessage)
        }
    }

    /**
     * Checks if the What's New message differs from what was last marked seen (language-independent).
     */
    fun hasMessageChanged(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentId = getCanonicalMessageId(context)
        val lastSeenId = prefs.getString(KEY_LAST_SEEN_CANONICAL_ID, null)
        if (lastSeenId != null) {
            return lastSeenId != currentId
        }
        val lastSeenVersion = prefs.getInt(KEY_LAST_SEEN_VERSION_CODE, -1)
        if (lastSeenVersion == com.example.BuildConfig.VERSION_CODE) {
            val customDev = prefs.getString(KEY_CUSTOM_DEV_MESSAGE, null)
            if (customDev.isNullOrBlank()) return false
        }
        val activeMsg = getActiveMessage(context)
        val lastSeen = prefs.getString(KEY_LAST_SEEN_MESSAGE, null)
        return lastSeen != activeMsg
    }

    /**
     * Called when ACTION_MY_PACKAGE_REPLACED broadcast is received upon update installation.
     */
    fun onPackageReplaced(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_PENDING_SHOW, true).apply()
    }

    /**
     * Checks if What's New should show as soon as the user opens the app after updating.
     */
    fun checkShouldShowAfterUpdate(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastSeenVersionCode = prefs.getInt(KEY_LAST_SEEN_VERSION_CODE, -1)
        val currentVersionCode = com.example.BuildConfig.VERSION_CODE
        val pending = prefs.getBoolean(KEY_PENDING_SHOW, false)

        if (pending) {
            prefs.edit().putBoolean(KEY_PENDING_SHOW, false).apply()
            return true
        }

        // Show once when upgrading to a new versionCode (or when canonical release note changed)
        if (lastSeenVersionCode != currentVersionCode) {
            prefs.edit().putBoolean(KEY_PENDING_SHOW, false).apply()
            return true
        }

        return false
    }

    fun checkAndConsumePendingShow(context: Context): Boolean {
        return checkShouldShowAfterUpdate(context)
    }

    fun markMessageSeen(context: Context, message: String = getActiveMessage(context)) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_LAST_SEEN_MESSAGE, message)
            .putString(KEY_LAST_SEEN_CANONICAL_ID, getCanonicalMessageId(context))
            .putInt(KEY_LAST_SEEN_VERSION_CODE, com.example.BuildConfig.VERSION_CODE)
            .putBoolean(KEY_PENDING_SHOW, false)
            .apply()
    }

    fun resetSeenState(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(KEY_LAST_SEEN_MESSAGE)
            .remove(KEY_LAST_SEEN_CANONICAL_ID)
            .remove(KEY_LAST_SEEN_VERSION_CODE)
            .remove(KEY_PENDING_SHOW)
            .apply()
    }

    fun resetToDefaultMessage(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(KEY_CUSTOM_DEV_MESSAGE)
            .apply()
    }
}
