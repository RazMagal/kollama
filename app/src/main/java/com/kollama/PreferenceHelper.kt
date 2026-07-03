package com.kollama

import android.content.Context

/** Small SharedPreferences wrapper (same pattern as KoSpeaker's PreferenceHelper). */
class PreferenceHelper(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var port: Int
        get() = prefs.getInt(PORT, 8080)
        set(v) = prefs.edit().putInt(PORT, v).apply()

    /** Context window (tokens). Smaller = less RAM and faster prompt processing. */
    var contextSize: Int
        get() = prefs.getInt(CTX, 4096)
        set(v) = prefs.edit().putInt(CTX, v).apply()

    /** Inference threads. Default to a sensible fraction of available cores. */
    var threads: Int
        get() = prefs.getInt(THREADS, defaultThreads())
        set(v) = prefs.edit().putInt(THREADS, v).apply()

    /** File name (not full path) of the selected model inside the models dir. */
    var selectedModel: String?
        get() = prefs.getString(MODEL, null)
        set(v) = prefs.edit().putString(MODEL, v).apply()

    companion object {
        private const val PREFS = "com.kollama.prefs"
        private const val PORT = "port"
        private const val CTX = "ctx"
        private const val THREADS = "threads"
        private const val MODEL = "model"

        fun defaultThreads(): Int {
            val cores = Runtime.getRuntime().availableProcessors()
            // Leave headroom for the UI / system; clamp to [2, 6].
            return (cores - 2).coerceIn(2, 6)
        }
    }
}
