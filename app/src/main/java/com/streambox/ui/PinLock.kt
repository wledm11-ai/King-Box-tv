package com.streambox.ui

import android.content.Context
import java.security.MessageDigest

/** Parental PIN + locked folders, stored locally. */
object PinLock {
    private fun prefs(context: Context) = context.getSharedPreferences(
        "streambox_pin_lock", Context.MODE_PRIVATE
    )

    private fun hash(pin: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest("streambox:$pin".toByteArray())
            .joinToString("") { "%02x".format(it) }

    fun hasPin(context: Context): Boolean =
        prefs(context).getString("pin_hash", null) != null

    fun setPin(context: Context, pin: String) {
        prefs(context).edit().putString("pin_hash", hash(pin)).apply()
    }

    fun clearPin(context: Context) {
        prefs(context).edit().remove("pin_hash")
            .remove("locked_folders").apply()
    }

    fun verify(context: Context, pin: String): Boolean =
        prefs(context).getString("pin_hash", null) == hash(pin)

    fun lockedFolders(context: Context): Set<String> =
        prefs(context).getStringSet("locked_folders", emptySet())
            ?: emptySet()

    fun isLocked(context: Context, key: String): Boolean =
        key in lockedFolders(context)

    fun setLocked(context: Context, key: String, locked: Boolean) {
        val current = lockedFolders(context).toMutableSet()
        if (locked) current.add(key) else current.remove(key)
        prefs(context).edit()
            .putStringSet("locked_folders", current).apply()
    }
}

/** Folders unlocked during this app session. */
object PinSession {
    val unlocked = mutableSetOf<String>()
}
