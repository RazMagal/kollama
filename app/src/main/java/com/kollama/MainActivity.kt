package com.kollama

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val requestNotif =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    KoLlamaScreen()
                }
            }
        }
    }
}

@Composable
private fun KoLlamaScreen() {
    val context = LocalContext.current
    val prefs = remember { PreferenceHelper(context) }
    val repo = remember { ModelRepository(context) }
    val scope = rememberCoroutineScope()

    val running by LlamaServer.running.collectAsState()
    val status by LlamaServer.status.collectAsState()
    val binaryPresent = remember { LlamaServer.binaryPresent(context) }

    var installed by remember { mutableStateOf(repo.installed().map { it.name }) }
    var selected by remember {
        // The persisted selection may point at a model that was since deleted.
        mutableStateOf(prefs.selectedModel?.takeIf { name -> repo.isInstalled(name) } ?: installed.firstOrNull())
    }
    val port = remember { mutableStateOf(prefs.port) }
    val progress = remember { mutableStateMapOf<String, Float>() }
    var downloadError by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        installed = repo.installed().map { it.name }
        if (selected == null || selected !in installed) selected = installed.firstOrNull()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("KoLlama", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Offline AI server for KOReader — runs a local model and exposes an OpenAI-compatible endpoint.",
            style = MaterialTheme.typography.bodySmall,
        )

        // ---- Status card ----
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(status, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Endpoint: http://127.0.0.1:${port.value}/v1/chat/completions",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (!binaryPresent) {
                    Text(
                        "⚠ llama-server binary not bundled. Build it (scripts/build-llama-server.sh) " +
                            "and place it at app/src/main/jniLibs/arm64-v8a/libllamaserver.so, then rebuild.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(4.dp))
                if (running) {
                    Button(
                        onClick = { stopServer(context) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Stop server") }
                } else {
                    Button(
                        onClick = {
                            val m = selected ?: return@Button
                            prefs.selectedModel = m
                            prefs.port = port.value
                            startServer(context, repo.fileFor(m).absolutePath, port.value,
                                prefs.contextSize, prefs.threads)
                        },
                        enabled = binaryPresent && selected != null,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (selected == null) "Download a model first" else "Start server") }
                }
            }
        }

        // ---- Installed models ----
        if (installed.isNotEmpty()) {
            HorizontalDivider()
            Text("Installed models", style = MaterialTheme.typography.titleMedium)
            installed.forEach { name ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = selected == name,
                        onClick = { selected = name; prefs.selectedModel = name },
                        enabled = !running,
                    )
                    Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(
                        onClick = { repo.delete(name); refresh() },
                        enabled = !running,
                    ) { Text("Delete") }
                }
            }
        }

        // ---- Downloadable catalog ----
        HorizontalDivider()
        Text("Download a model", style = MaterialTheme.typography.titleMedium)
        downloadError?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        ModelCatalog.recommended.forEach { model ->
            val isInstalled = model.fileName in installed
            val p = progress[model.fileName]
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(model.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${model.approxSizeMb} MB · ${model.note}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    when {
                        isInstalled -> Text("✓ Installed", style = MaterialTheme.typography.labelMedium)
                        p != null -> LinearProgressIndicator(
                            progress = { p },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        else -> OutlinedButton(onClick = {
                            downloadError = null
                            progress[model.fileName] = 0f
                            scope.launch {
                                try {
                                    repo.download(model.url, model.fileName) { frac ->
                                        progress[model.fileName] = frac
                                    }
                                    progress.remove(model.fileName)
                                    refresh()
                                } catch (e: CancellationException) {
                                    progress.remove(model.fileName)
                                    throw e
                                } catch (e: Exception) {
                                    progress.remove(model.fileName)
                                    downloadError =
                                        "Download failed (${model.name}): ${e.message ?: e.javaClass.simpleName}"
                                }
                            }
                        }) { Text("Download") }
                    }
                }
            }
        }

        HorizontalDivider()
        Text(
            "In KOReader's Assistant plugin, set provider = \"openai_local\" with " +
                "base_url = http://127.0.0.1:${port.value}/v1/chat/completions",
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Start,
        )
    }
}

private fun startServer(context: android.content.Context, modelPath: String, port: Int, ctx: Int, threads: Int) {
    val i = Intent(context, LlamaServerService::class.java).apply {
        action = LlamaServerService.ACTION_START
        putExtra(LlamaServerService.EXTRA_MODEL, modelPath)
        putExtra(LlamaServerService.EXTRA_PORT, port)
        putExtra(LlamaServerService.EXTRA_CTX, ctx)
        putExtra(LlamaServerService.EXTRA_THREADS, threads)
    }
    ContextCompat.startForegroundService(context, i)
}

private fun stopServer(context: android.content.Context) {
    val i = Intent(context, LlamaServerService::class.java).apply {
        action = LlamaServerService.ACTION_STOP
    }
    context.startService(i)
}
