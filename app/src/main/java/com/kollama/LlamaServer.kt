package com.kollama

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Owns the bundled `llama-server` child process.
 *
 * The server binary is shipped as `libllamaserver.so` in jniLibs so Android extracts it
 * to nativeLibraryDir as an executable file (see build.gradle.kts / AndroidManifest). It
 * already speaks the OpenAI API, so KOReader's `openai_local` provider talks to it directly
 * at http://127.0.0.1:<port>/v1/chat/completions — KoLlama just manages its lifecycle.
 */
object LlamaServer {
    private const val TAG = "KoLlama"

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running

    private val _status = MutableStateFlow("Stopped")
    val status: StateFlow<String> = _status

    @Volatile private var process: Process? = null

    fun binaryFile(context: Context): File =
        File(context.applicationInfo.nativeLibraryDir, "libllamaserver.so")

    fun binaryPresent(context: Context): Boolean = binaryFile(context).exists()

    val isAlive: Boolean get() = process?.isAlive == true

    fun start(context: Context, model: File, port: Int, ctx: Int, threads: Int) {
        stop()
        val bin = binaryFile(context)
        if (!bin.exists()) {
            _status.value = "Server binary missing — build & bundle it (see BUILD.md)"
            _running.value = false
            return
        }
        if (!model.exists()) {
            _status.value = "Model file not found"
            _running.value = false
            return
        }
        val cmd = listOf(
            bin.absolutePath,
            "-m", model.absolutePath,
            "--host", "127.0.0.1",
            "--port", port.toString(),
            "-c", ctx.toString(),
            "-t", threads.toString(),
        )
        Log.i(TAG, "Starting: ${cmd.joinToString(" ")}")
        try {
            val p = ProcessBuilder(cmd)
                .directory(context.filesDir)
                .redirectErrorStream(true)
                .start()
            process = p
            _running.value = true
            _status.value = "Loading model…"

            // Drain output to logcat; notice when the HTTP server is listening.
            Thread {
                try {
                    p.inputStream.bufferedReader().forEachLine { line ->
                        Log.i(TAG, line)
                        if (line.contains("listening", ignoreCase = true) ||
                            line.contains("server is listening", ignoreCase = true)
                        ) {
                            _status.value = "Running · 127.0.0.1:$port"
                        }
                    }
                } catch (_: Exception) {
                }
            }.apply { isDaemon = true }.start()

            // Log sniffing above fires when the HTTP layer is up; /health only returns 200
            // once the model is actually loaded, so poll it for the authoritative signal.
            Thread {
                while (p.isAlive) {
                    if (health(port)) {
                        _status.value = "Running · 127.0.0.1:$port"
                        break
                    }
                    try {
                        Thread.sleep(1000)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }.apply { isDaemon = true }.start()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to start server: ${e.message}")
            _status.value = "Failed to start: ${e.message}"
            _running.value = false
        }
    }

    fun stop() {
        val p = process
        process = null
        _running.value = false
        if (p == null) return // nothing was launched — keep any failure status visible
        _status.value = "Stopped"
        // SIGTERM, then SIGKILL if the server doesn't exit — off-thread so callers
        // (service main thread) never block on a hung process.
        Thread {
            try {
                p.destroy()
                if (!p.waitFor(3, TimeUnit.SECONDS)) {
                    p.destroyForcibly()
                    p.waitFor(2, TimeUnit.SECONDS)
                }
            } catch (_: InterruptedException) {
            }
        }.apply { isDaemon = true }.start()
    }

    /** Blocking health probe (llama-server returns 200 on /health once the model is ready). */
    fun health(port: Int): Boolean = try {
        val c = (URL("http://127.0.0.1:$port/health").openConnection() as HttpURLConnection).apply {
            connectTimeout = 1500
            readTimeout = 1500
        }
        val ok = c.responseCode == 200
        c.disconnect()
        ok
    } catch (_: Exception) {
        false
    }
}
