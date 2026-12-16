package com.streambox.tv.player

import android.content.Context
import com.streambox.tv.StreamBoxStore
import org.json.JSONObject

/** Saved resume point for one item, as in the original project. */
data class SavedPlaybackProgress(
    val itemId: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtMs: Long = 0L
) {
    val fraction: Float
        get() = if (durationMs > 0) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

/**
 * Resume-position store, rebuilt from the decompiled original:
 * positions live in SharedPreferences scoped by the active profile,
 * and the watched fraction is mirrored into [StreamBoxStore] so the
 * Continue Watching rows (keyed by stream URL / series id) stay in sync.
 */
object PlaybackProgressStore {

    private const val PREFS_NAME = "streambox_playback_progress_prefs"
    private const val COMPLETE_THRESHOLD = 0.95f
    private const val RESUME_MIN_MS = 5_000L

    private fun scopedKey(context: Context, itemId: String): String =
        "${StreamBoxStore.activeProfileId(context) ?: "default"}__$itemId"

    fun getProgress(context: Context, itemId: String): SavedPlaybackProgress? {
        if (itemId.isBlank()) return null
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(scopedKey(context, itemId), null) ?: return null
        return try {
            val obj = JSONObject(raw)
            SavedPlaybackProgress(
                itemId = itemId,
                positionMs = obj.optLong("positionMs", 0L).coerceAtLeast(0L),
                durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                updatedAtMs = obj.optLong("updatedAtMs", 0L)
            )
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Position to resume from, or 0 to start over: nothing saved, less
     * than 5s watched, already finished (>=95%), or less than 5s left.
     * Falls back to the position mirrored in [StreamBoxStore].
     */
    fun getResumePositionMs(context: Context, itemId: String): Long {
        val saved = getProgress(context, itemId)
        if (saved == null) {
            val mirrored = StreamBoxStore.progressPositionMs(context, itemId)
            return if (mirrored >= RESUME_MIN_MS) mirrored else 0L
        }
        if (saved.positionMs < RESUME_MIN_MS) return 0L
        if (saved.durationMs > 0 && saved.fraction >= COMPLETE_THRESHOLD) return 0L
        if (saved.durationMs <= 0 || saved.durationMs - saved.positionMs >= RESUME_MIN_MS) {
            return saved.positionMs
        }
        return 0L
    }

    fun saveProgress(
        context: Context,
        itemId: String,
        progressTitleKey: String,
        positionMs: Long,
        durationMs: Long
    ) {
        if (itemId.isBlank() || durationMs <= 0L) return
        val safePosition = positionMs.coerceIn(0L, durationMs)
        val fraction = (safePosition.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        val storedPosition = if (fraction >= COMPLETE_THRESHOLD) durationMs else safePosition
        val storedFraction = if (fraction >= COMPLETE_THRESHOLD) 1f else fraction
        val payload = JSONObject()
            .put("positionMs", storedPosition)
            .put("durationMs", durationMs)
            .put("updatedAtMs", System.currentTimeMillis())
            .toString()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(scopedKey(context, itemId), payload)
            .apply()
        val mirrorKey = progressTitleKey.ifBlank { itemId }
        StreamBoxStore.saveProgress(context, mirrorKey, storedFraction, storedPosition, durationMs)
    }

    fun clearProgress(context: Context, itemId: String, progressTitleKey: String = "") {
        if (itemId.isBlank()) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(scopedKey(context, itemId))
            .apply()
        val mirrorKey = progressTitleKey.ifBlank { itemId }
        StreamBoxStore.saveProgress(context, mirrorKey, 0f, 0L, 0L)
    }
}
