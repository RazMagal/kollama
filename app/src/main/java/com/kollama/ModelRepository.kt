package com.kollama

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Manages GGUF model files stored in filesDir/models. */
class ModelRepository(context: Context) {

    val modelsDir: File = File(context.filesDir, "models").apply { mkdirs() }

    fun installed(): List<File> =
        modelsDir.listFiles { f -> f.isFile && f.name.endsWith(".gguf") }?.sortedBy { it.name } ?: emptyList()

    fun isInstalled(fileName: String): Boolean = File(modelsDir, fileName).exists()

    fun fileFor(fileName: String): File = File(modelsDir, fileName)

    fun delete(fileName: String): Boolean = File(modelsDir, fileName).delete()

    /**
     * Download [url] into models/[fileName], reporting progress in [0f, 1f].
     * Downloads to a .part file and renames on success so partial files aren't
     * mistaken for complete models. Returns the final File.
     */
    suspend fun download(
        url: String,
        fileName: String,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val target = File(modelsDir, fileName)
        val part = File(modelsDir, "$fileName.part")
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 30_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "KoLlama")
            }
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code while downloading model")

            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var read: Int
                    var downloaded = 0L
                    while (input.read(buf).also { read = it } != -1) {
                        output.write(buf, 0, read)
                        downloaded += read
                        if (total > 0) onProgress((downloaded.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) error("Could not finalize downloaded file")
            onProgress(1f)
            target
        } catch (e: Exception) {
            Log.w("KoLlama", "Download failed: ${e.message}")
            part.delete()
            throw e
        } finally {
            conn?.disconnect()
        }
    }
}
