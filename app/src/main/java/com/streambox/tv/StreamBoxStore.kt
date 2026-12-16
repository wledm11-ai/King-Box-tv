package com.streambox.tv

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

/**
 * All on-device persistence for Stream Box, rebuilt from the original
 * IptvSubscriptionStore / SettingsStorage / UserPortalStorage /
 * PlaybackProgressStore. Preference file names and keys match the original
 * app so data stays recognisable. Xtream passwords are encrypted with an
 * AndroidKeyStore AES/GCM key (original KeystorePasswordCipher).
 */
object StreamBoxStore {

    private const val SUBS_PREFS = "streambox_iptv_subscriptions_prefs"
    private const val KEY_SOURCES_JSON = "sources_json"
    private const val KEY_ACTIVE_SOURCE_ID = "active_source_id"
    private const val KEY_ENCRYPTED_PASSWORDS_JSON = "encrypted_passwords_json"

    private const val SETTINGS_PREFS = "streambox_settings_prefs"

    private const val PROFILE_PREFS = "streambox_multi_profile_prefs"
    private const val KEY_ACTIVE_PROFILE_ID = "active_profile_id"
    private const val KEY_PROFILES_JSON = "profiles_json"

    private const val PROGRESS_PREFS = "streambox_playback_progress_prefs"

    private fun subs(context: Context): SharedPreferences =
        context.getSharedPreferences(SUBS_PREFS, Context.MODE_PRIVATE)

    private fun settingsPrefs(context: Context): SharedPreferences =
        context.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)

    private fun profilePrefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PROFILE_PREFS, Context.MODE_PRIVATE)

    private fun progressPrefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PROGRESS_PREFS, Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- sources

    fun sources(context: Context): List<IPTVSource> {
        val raw = subs(context).getString(KEY_SOURCES_JSON, null)
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<IPTVSource>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val name = obj.optString("name")
                if (id.isBlank() || name.isBlank()) continue
                val type = if (obj.optString("type") == "M3U") {
                    IPTVSourceType.M3U
                } else {
                    IPTVSourceType.XTREAM
                }
                val status = try {
                    IPTVConnectionStatus.valueOf(
                        obj.optString("connectionStatus", "UNKNOWN")
                    )
                } catch (e: Exception) {
                    IPTVConnectionStatus.UNKNOWN
                }
                val accObj = obj.optJSONObject("accountInfo")
                val accountInfo = accObj?.let {
                    AccountInfo(
                        status = it.optString("status"),
                        expiryDate = it.optString("expiryDate"),
                        maxConnections = if (it.has("maxConnections") &&
                            !it.isNull("maxConnections")
                        ) {
                            it.optInt("maxConnections")
                        } else {
                            null
                        },
                        activeConnections = if (it.has("activeConnections") &&
                            !it.isNull("activeConnections")
                        ) {
                            it.optInt("activeConnections")
                        } else {
                            null
                        },
                        isTrial = if (it.has("isTrial") && !it.isNull("isTrial")) {
                            it.optBoolean("isTrial")
                        } else {
                            null
                        }
                    )
                }
                out.add(
                    IPTVSource(
                        id = id,
                        name = name,
                        type = type,
                        serverUrl = obj.optString("serverUrl"),
                        username = obj.optString("username"),
                        playlistUrl = obj.optString("playlistUriOrUrl"),
                        connectionStatus = status,
                        lastStatusMessage = obj.optString("lastStatusMessage"),
                        lastUpdatedEpochMs = if (obj.has("lastUpdatedEpochMs") &&
                            !obj.isNull("lastUpdatedEpochMs")
                        ) {
                            obj.optLong("lastUpdatedEpochMs")
                        } else {
                            null
                        },
                        accountInfo = accountInfo
                    )
                )
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun writeSources(context: Context, list: List<IPTVSource>) {
        val arr = JSONArray()
        for (src in list) {
            val obj = JSONObject()
            obj.put("id", src.id)
            obj.put("name", src.name)
            obj.put("type", src.type.name)
            obj.put("serverUrl", src.serverUrl)
            obj.put("username", src.username)
            obj.put("playlistUriOrUrl", src.playlistUrl)
            obj.put("connectionStatus", src.connectionStatus.name)
            obj.put("lastStatusMessage", src.lastStatusMessage)
            if (src.lastUpdatedEpochMs != null) {
                obj.put("lastUpdatedEpochMs", src.lastUpdatedEpochMs)
            } else {
                obj.put("lastUpdatedEpochMs", JSONObject.NULL)
            }
            val acc = src.accountInfo
            if (acc != null) {
                val accObj = JSONObject()
                accObj.put("status", acc.status)
                accObj.put("expiryDate", acc.expiryDate)
                acc.maxConnections?.let { accObj.put("maxConnections", it) }
                acc.activeConnections?.let { accObj.put("activeConnections", it) }
                acc.isTrial?.let { accObj.put("isTrial", it) }
                obj.put("accountInfo", accObj)
            } else {
                obj.put("accountInfo", JSONObject.NULL)
            }
            arr.put(obj)
        }
        subs(context).edit().putString(KEY_SOURCES_JSON, arr.toString()).apply()
    }

    fun saveSource(context: Context, source: IPTVSource, password: String? = null) {
        val current = sources(context).toMutableList()
        val index = current.indexOfFirst { it.id == source.id }
        if (index >= 0) {
            current[index] = source
        } else {
            current.add(source)
        }
        writeSources(context, current)
        if (password != null) {
            savePassword(context, source.id, password)
        }
        if (activeSourceId(context) == null) {
            setActiveSourceId(context, source.id)
        }
    }

    fun deleteSource(context: Context, id: String) {
        writeSources(context, sources(context).filter { it.id != id })
        removePassword(context, id)
        if (activeSourceId(context) == id) {
            setActiveSourceId(context, sources(context).firstOrNull()?.id)
        }
    }

    fun activeSourceId(context: Context): String? =
        subs(context).getString(KEY_ACTIVE_SOURCE_ID, null)?.takeIf { it.isNotBlank() }

    fun setActiveSourceId(context: Context, id: String?) {
        val editor = subs(context).edit()
        if (id.isNullOrBlank()) {
            editor.remove(KEY_ACTIVE_SOURCE_ID)
        } else {
            editor.putString(KEY_ACTIVE_SOURCE_ID, id)
        }
        editor.apply()
    }

    // -------------------------------------------------------------- passwords

    private fun passwordsJson(context: Context): JSONObject {
        val raw = subs(context).getString(KEY_ENCRYPTED_PASSWORDS_JSON, null)
        if (raw.isNullOrBlank()) return JSONObject()
        return try {
            JSONObject(raw)
        } catch (e: Exception) {
            JSONObject()
        }
    }

    private fun savePassword(context: Context, id: String, plainPassword: String) {
        val obj = passwordsJson(context)
        val encrypted = PasswordCipher.encrypt(plainPassword)
        if (encrypted.isNullOrBlank()) {
            obj.remove(id)
        } else {
            obj.put(id, encrypted)
        }
        subs(context).edit()
            .putString(KEY_ENCRYPTED_PASSWORDS_JSON, obj.toString())
            .apply()
    }

    private fun removePassword(context: Context, id: String) {
        val obj = passwordsJson(context)
        obj.remove(id)
        subs(context).edit()
            .putString(KEY_ENCRYPTED_PASSWORDS_JSON, obj.toString())
            .apply()
    }

    fun password(context: Context, id: String): String {
        val encrypted = passwordsJson(context).optString(id)
        if (encrypted.isBlank()) return ""
        return PasswordCipher.decrypt(encrypted)
    }

    // --------------------------------------------------------------- settings

    fun settings(context: Context): StreamBoxSettingsState {
        val prefs = settingsPrefs(context)
        return StreamBoxSettingsState(
            language = prefs.getString("language", "English") ?: "English",
            fontSize = prefs.getString("font_size", "Medium") ?: "Medium",
            accentTheme = prefs.getString("accent_theme", "Cyan - Magenta")
                ?: "Cyan - Magenta",
            autoPlayNext = prefs.getBoolean("auto_play_next", true),
            resumePlayback = prefs.getBoolean("resume_playback", true),
            hardwareDecoding = prefs.getBoolean("hw_decoding", true),
            subtitlesEnabled = prefs.getBoolean("sub_enabled", true),
            subtitleLanguage = prefs.getString("sub_lang", "Arabic") ?: "Arabic",
            subtitleFontSize = prefs.getString("sub_font_size", "Medium") ?: "Medium",
            subtitleTextColor = prefs.getString("sub_text_color", "White") ?: "White",
            subtitleBgColor = prefs.getString("sub_bg_color", "Semi-Transparent Black")
                ?: "Semi-Transparent Black",
            subtitlePosition = prefs.getString("sub_position", "Bottom") ?: "Bottom",
            subtitleDelayMs = prefs.getInt("sub_delay_ms", 0),
            subtitleShadow = prefs.getString("sub_shadow", "Outline") ?: "Outline",
            cardSize = prefs.getString("card_size", "Normal") ?: "Normal",
            cardShape = prefs.getString("card_shape", "Poster") ?: "Poster",
            openSubtitlesApiKey = prefs.getString("os_api_key", "") ?: "",
            openSubtitlesUsername = prefs.getString("os_username", "") ?: "",
            openSubtitlesStatus = prefs.getString("os_status", "Not tested yet")
                ?: "Not tested yet",
            tmdbApiKey = prefs.getString("tmdb_api_key", "") ?: "",
            tmdbStatus = prefs.getString("tmdb_status", "Not tested yet")
                ?: "Not tested yet",
            localFavoritesNotesCount = prefs.getInt("fav_count", 0)
        )
    }

    fun saveSettings(context: Context, state: StreamBoxSettingsState) {
        settingsPrefs(context).edit()
            .putString("language", state.language)
            .putString("font_size", state.fontSize)
            .putString("accent_theme", state.accentTheme)
            .putBoolean("auto_play_next", state.autoPlayNext)
            .putBoolean("resume_playback", state.resumePlayback)
            .putBoolean("hw_decoding", state.hardwareDecoding)
            .putBoolean("sub_enabled", state.subtitlesEnabled)
            .putString("sub_lang", state.subtitleLanguage)
            .putString("sub_font_size", state.subtitleFontSize)
            .putString("sub_text_color", state.subtitleTextColor)
            .putString("sub_bg_color", state.subtitleBgColor)
            .putString("sub_position", state.subtitlePosition)
            .putInt("sub_delay_ms", state.subtitleDelayMs)
            .putString("sub_shadow", state.subtitleShadow)
            .putString("card_size", state.cardSize)
            .putString("card_shape", state.cardShape)
            .putString("os_api_key", state.openSubtitlesApiKey)
            .putString("os_username", state.openSubtitlesUsername)
            .putString("os_status", state.openSubtitlesStatus)
            .putString("tmdb_api_key", state.tmdbApiKey)
            .putString("tmdb_status", state.tmdbStatus)
            .putInt("fav_count", state.localFavoritesNotesCount)
            .apply()
    }

    // --------------------------------------------------------------- profiles

    private fun defaultProfiles(): List<UserProfileData> = listOf(
        UserProfileData(
            id = "profile_main",
            name = "Main Profile",
            avatarCode = "P1",
            accentHex = 4281263840L,
            favorites = listOf(
                SavedWatchlistEntry(
                    id = "movie_the_dark_world",
                    kind = SavedEntryKind.MOVIE,
                    title = "THE DARK WORLD",
                    subtitle = "Action • 2025",
                    category = "Action",
                    imageUrl = "https://images.unsplash.com/" +
                        "photo-1519608487953-e999c86e7455?w=900&q=85",
                    year = "2025",
                    progress = 0.65f
                ),
                SavedWatchlistEntry(
                    id = "channel_arena_sport_1",
                    kind = SavedEntryKind.CHANNEL,
                    title = "Arena Sport 1",
                    subtitle = "Championship Live Coverage • 4K",
                    imageUrl = "https://images.unsplash.com/" +
                        "photo-1574629810360-7efbbe195018?w=400&q=80"
                )
            ),
            watchProgress = mapOf(
                "THE DARK WORLD" to 0.65f,
                "LAST MISSION" to 0.35f,
                "BEYOND SPACE" to 0.8f,
                "THE FINAL GAME" to 0.5f
            )
        ),
        UserProfileData(
            id = "profile_brother",
            name = "Brother",
            avatarCode = "BRO",
            accentHex = 4280978672L,
            favorites = listOf(
                SavedWatchlistEntry(
                    id = "movie_last_mission",
                    kind = SavedEntryKind.MOVIE,
                    title = "LAST MISSION",
                    subtitle = "Action • 2026",
                    category = "Action",
                    imageUrl = "https://images.unsplash.com/" +
                        "photo-1500530855697-b586d89ba3ee?w=900&q=85",
                    year = "2026",
                    progress = 0.45f
                )
            ),
            watchProgress = mapOf(
                "THE DARK WORLD" to 0.2f,
                "LAST MISSION" to 0.45f,
                "BEYOND SPACE" to 0.15f,
                "THE FINAL GAME" to 0.9f
            )
        )
    )

    fun profiles(context: Context): List<UserProfileData> {
        val raw = profilePrefs(context).getString(KEY_PROFILES_JSON, null)
        if (raw.isNullOrBlank()) {
            val initial = defaultProfiles()
            saveProfiles(context, initial)
            return initial
        }
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<UserProfileData>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val name = obj.optString("name")
                if (id.isBlank() || name.isBlank()) continue
                val favs = ArrayList<SavedWatchlistEntry>()
                val favArr = obj.optJSONArray("favorites") ?: JSONArray()
                for (j in 0 until favArr.length()) {
                    val f = favArr.optJSONObject(j) ?: continue
                    val title = f.optString("title")
                    if (title.isBlank()) continue
                    val kind = when (f.optString("kind")) {
                        "SERIES" -> SavedEntryKind.SERIES
                        "CHANNEL", "LIVE_TV" -> SavedEntryKind.CHANNEL
                        else -> SavedEntryKind.MOVIE
                    }
                    favs.add(
                        SavedWatchlistEntry(
                            id = f.optString("id").ifBlank { title },
                            kind = kind,
                            title = title,
                            subtitle = f.optString("subtitle"),
                            category = f.optString("category"),
                            imageUrl = f.optString("imageUrl"),
                            year = f.optString("year"),
                            progress = f.optDouble("progress", 0.0).toFloat()
                        )
                    )
                }
                val progress = HashMap<String, Float>()
                val progObj = obj.optJSONObject("watchProgress")
                if (progObj != null) {
                    val keys = progObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        progress[key] = progObj.optDouble(key, 0.0).toFloat()
                    }
                }
                out.add(
                    UserProfileData(
                        id = id,
                        name = name,
                        avatarCode = obj.optString("avatarCode", "P1"),
                        accentHex = obj.optLong("accentHex", 4281263840L),
                        favorites = favs,
                        watchProgress = progress
                    )
                )
            }
            if (out.isEmpty()) defaultProfiles() else out
        } catch (e: Exception) {
            defaultProfiles()
        }
    }

    fun saveProfiles(context: Context, profiles: List<UserProfileData>) {
        val arr = JSONArray()
        for (p in profiles) {
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("name", p.name)
            obj.put("avatarCode", p.avatarCode)
            obj.put("accentHex", p.accentHex)
            val favArr = JSONArray()
            for (f in p.favorites) {
                val fo = JSONObject()
                fo.put("id", f.id)
                fo.put("title", f.title)
                fo.put("subtitle", f.subtitle)
                fo.put("imageUrl", f.imageUrl)
                fo.put("kind", f.kind.name)
                fo.put("category", f.category)
                fo.put("year", f.year)
                fo.put("progress", f.progress.toDouble())
                favArr.put(fo)
            }
            obj.put("favorites", favArr)
            val progObj = JSONObject()
            for ((key, value) in p.watchProgress) {
                progObj.put(key, value.toDouble())
            }
            obj.put("watchProgress", progObj)
            arr.put(obj)
        }
        profilePrefs(context).edit()
            .putString(KEY_PROFILES_JSON, arr.toString())
            .apply()
    }

    fun activeProfileId(context: Context): String? =
        profilePrefs(context).getString(KEY_ACTIVE_PROFILE_ID, null)
            ?.takeIf { it.isNotBlank() }

    fun setActiveProfileId(context: Context, id: String) {
        profilePrefs(context).edit().putString(KEY_ACTIVE_PROFILE_ID, id).apply()
    }

    fun activeProfile(context: Context): UserProfileData {
        val all = profiles(context)
        val activeId = activeProfileId(context)
        return all.firstOrNull { it.id == activeId } ?: all.first()
    }

    fun saveProfile(context: Context, profile: UserProfileData) {
        val current = profiles(context).toMutableList()
        val index = current.indexOfFirst { it.id == profile.id }
        if (index >= 0) {
            current[index] = profile
        } else {
            current.add(profile)
        }
        saveProfiles(context, current)
    }

    // --------------------------------------------------------------- progress

    private fun scopedKey(profileId: String, key: String): String = "$profileId|$key"

    fun progressMap(context: Context): Map<String, Float> {
        val profile = activeProfile(context)
        val out = HashMap<String, Float>(profile.watchProgress)
        val prefix = profile.id + "|"
        for ((storedKey, value) in progressPrefs(context).all) {
            if (!storedKey.startsWith(prefix)) continue
            val raw = value as? String ?: continue
            try {
                val obj = JSONObject(raw)
                out[storedKey.removePrefix(prefix)] =
                    obj.optDouble("fraction", 0.0).toFloat()
            } catch (e: Exception) {
                // Skip malformed entries.
            }
        }
        return out
    }

    fun saveProgress(
        context: Context,
        key: String,
        fraction: Float,
        positionMs: Long = 0,
        durationMs: Long = 0
    ) {
        if (key.isBlank()) return
        val profile = activeProfile(context)
        val clamped = fraction.coerceIn(0f, 1f)
        val obj = JSONObject()
        obj.put("fraction", clamped.toDouble())
        obj.put("positionMs", positionMs)
        obj.put("durationMs", durationMs)
        progressPrefs(context).edit()
            .putString(scopedKey(profile.id, key), obj.toString())
            .apply()
        saveProfile(
            context,
            profile.copy(watchProgress = profile.watchProgress + (key to clamped))
        )
    }

    fun progressPositionMs(context: Context, key: String): Long {
        val profile = activeProfile(context)
        val raw = progressPrefs(context)
            .getString(scopedKey(profile.id, key), null) ?: return 0L
        return try {
            JSONObject(raw).optLong("positionMs", 0L)
        } catch (e: Exception) {
            0L
        }
    }

    // -------------------------------------------------------------- favorites

    fun toggleFavorite(context: Context, entry: SavedWatchlistEntry): Boolean {
        val profile = activeProfile(context)
        val exists = profile.favorites.any { it.id == entry.id }
        val updated = if (exists) {
            profile.favorites.filter { it.id != entry.id }
        } else {
            profile.favorites + entry
        }
        saveProfile(context, profile.copy(favorites = updated))
        return !exists
    }

    fun isFavorite(context: Context, id: String): Boolean =
        activeProfile(context).favorites.any { it.id == id }
}

/** AES/GCM with an AndroidKeyStore key; format: [ivLen][iv][cipherText]. */
private object PasswordCipher {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "streambox_xtream_secret_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH_BITS = 128

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE)
        keyStore.load(null)
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun encrypt(plainText: String): String? {
        if (plainText.isEmpty()) return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + 1 + cipherText.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(cipherText, 0, combined, iv.size + 1, cipherText.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (e: Exception) {
            null
        }
    }

    fun decrypt(encoded: String): String {
        if (encoded.isBlank()) return ""
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size < 3) return ""
            val ivLen = combined[0].toInt() and 0xFF
            if (ivLen <= 0 || combined.size <= ivLen + 1) return ""
            val iv = combined.copyOfRange(1, ivLen + 1)
            val cipherText = combined.copyOfRange(ivLen + 1, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateKey(),
                GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
            )
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (e: Exception) {
            ""
        }
    }
}
