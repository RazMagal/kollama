# KoLlama design

## Goal
Give KOReader's Assistant plugin an **offline** backend on Android e-ink devices with no
Termux and no manual server juggling — a one-tap app, mirroring how KoSpeaker provides
offline TTS.

## Approach: bundle `llama-server`, don't write JNI
llama.cpp already ships `llama-server`, a mature OpenAI-compatible HTTP server. Reusing it:
- avoids reimplementing tokenization, sampling, chat templating, and an HTTP layer;
- tracks upstream llama.cpp performance/model support for free;
- keeps our code to lifecycle + UI.

### Making a binary executable on Android
Android blocks executing files from arbitrary app storage (W^X), but files named `lib*.so`
in `jniLibs/<abi>/` are extracted into `nativeLibraryDir` and marked executable. So we ship
the server as `libllamaserver.so` and launch it from `nativeLibraryDir` with `ProcessBuilder`
(`LlamaServer.kt`). `android:extractNativeLibs="true"` + `useLegacyPackaging = true` ensure
it's a real on-disk file, not compressed inside the APK.

The binary is built **statically** (`-DBUILD_SHARED_LIBS=OFF`) so there's a single
self-contained file with no companion `.so`s to resolve.

## Process & lifecycle
- `LlamaServerService` is a **foreground service** (type `specialUse`) holding a
  `PARTIAL_WAKE_LOCK`. Foreground + wake lock are what keep inference alive on Boox, whose
  firmware kills background apps aggressively.
- The service starts `llama-server`, streams its stdout/stderr to logcat, and watches the
  process; if it exits (crash, OOM, manual stop) the service tears itself down.
- `LlamaServer` (singleton) exposes `running`/`status` as `StateFlow`s the Compose UI
  observes.

## Security / privacy
- The server binds to `127.0.0.1` only — never reachable off-device.
- Only apps on the same device can reach loopback; KOReader connecting to it is normal
  loopback IPC, not a network exposure.
- Model downloads are the only outbound traffic, and only when the user taps Download.

## Models
Curated Q4_K_M GGUF models sized for Boox-class CPUs (`ModelCatalog.kt`), stored in
`filesDir/models`. Importing user-supplied GGUFs is on the roadmap (the dir is app-private,
so there's no way to drop one in without adb today). Recommended default:
Qwen2.5-1.5B-Instruct.

## What KOReader sees
Exactly an OpenAI endpoint: `POST http://127.0.0.1:8080/v1/chat/completions`. The plugin's
`openai` handler already speaks this; the shipped `openai_local` provider points at it. No
plugin changes are required to use KoLlama.

## Deliberately out of scope (for now)
- GPU/NPU offload (Boox SoCs vary; CPU is the reliable path).
- Multiple concurrent models.
- armeabi-v7a (all modern e-ink devices are arm64).
