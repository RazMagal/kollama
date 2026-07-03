# KoLlama

**Offline AI for KOReader on Android e-ink devices — without Termux.**

KoLlama is a small Android app that runs a local LLM and exposes an **OpenAI-compatible**
endpoint on `http://127.0.0.1:8080`. Point the KOReader
[Assistant plugin](https://github.com/RazMagal/koassistant) at it (`provider = "openai_local"`)
and you get Ask / Translate / Dictionary fully offline, with no cloud API and no bill.

It's the LLM sibling of [KoSpeaker](https://github.com/RazMagal/kospeaker) (offline TTS): a
one-tap engine app that KOReader talks to, built for Onyx Boox and other Android e-readers.

```
KOReader (Assistant plugin) ──HTTP──► 127.0.0.1:8080/v1/chat/completions
                                             │  (loopback, on-device)
                                             ▼
                                   KoLlama foreground service
                                             │
                                             ▼
                                   bundled llama.cpp llama-server + your GGUF model
```

## Why a bundled binary (not JNI)

llama.cpp's `llama-server` already implements the full OpenAI chat API and is battle-tested.
Rather than reimplement inference and an HTTP server through JNI, KoLlama **bundles the
`llama-server` binary** (shipped as `libllamaserver.so` so Android makes it executable) and
manages its lifecycle from a foreground service. Less native code, more reliability. See
[docs/DESIGN.md](docs/DESIGN.md).

## What it does

- **Model manager** — download a curated small GGUF (Qwen2.5-1.5B, Llama-3.2-1B, …) or keep
  your own in the app's storage.
- **One-tap start/stop** of the local server, kept alive by a foreground service + wake lock
  (important on Boox, which aggressively kills background apps).
- **Loopback only** — the server binds to `127.0.0.1`; nothing is exposed to the network.

## Status

⚠️ **Early scaffold.** The app code is complete and self-contained, but the APK only
functions once the native `llama-server` binary is built and bundled (it is intentionally not
in git). It has not yet been run on-device. Build + test steps are in
[docs/BUILD.md](docs/BUILD.md); contributions/testing welcome.

## Build (short version)

```bash
# 1. Build the arm64 inference binary (needs Android NDK r26+)
ANDROID_NDK_HOME=/path/to/ndk ./scripts/build-llama-server.sh

# 2. Build the APK
./gradlew assembleDebug
#   -> app/build/outputs/apk/debug/app-debug.apk
```

Or push to GitHub and let [the CI workflow](.github/workflows/build.yml) build both for you.
Full details, sideloading, and Boox keep-alive tips: [docs/BUILD.md](docs/BUILD.md).

## Using it with KOReader

1. Install KoLlama, open it, download a model, tap **Start server**.
2. In KOReader's Assistant plugin `configuration.lua`, set `provider = "openai_local"` (the
   entry already ships in the plugin's `configuration.sample.lua`, pointed at
   `http://127.0.0.1:8080/v1/chat/completions`).
3. Highlight text → AI Assistant → Ask. See the plugin's
   [docs/OFFLINE_MODELS.md](https://github.com/RazMagal/koassistant/blob/main/docs/OFFLINE_MODELS.md).

## License

MIT. Bundles [llama.cpp](https://github.com/ggml-org/llama.cpp) (MIT) at build time.
