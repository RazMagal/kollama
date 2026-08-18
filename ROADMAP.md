# KoLlama Roadmap

Milestones toward a polished, Termux-free, offline LLM server app that feeds KOReader's
Assistant plugin an OpenAI-compatible endpoint on Android e-ink devices. Each item is one
focused change set, kept green in CI, and verified on-device where relevant.

## Milestones

- [x] **v0.1 — bundled `llama-server` + foreground service + model downloader.** Ship llama.cpp's server as `libllamaserver.so` (executable from `nativeLibraryDir`), run it from a foreground service with a wake lock, download GGUF models in-app, and expose the OpenAI API on `127.0.0.1:8080`. _Verified working end-to-end on an Onyx Boox (server healthy, streaming into KOReader, fully offline)._
- [ ] **GPU/NPU acceleration where available.** Build `llama-server` with a GPU backend (Vulkan via `GGML_VULKAN`; evaluate OpenCL) and offload layers (`-ngl`) on Boox SoCs whose drivers support it, falling back to CPU otherwise. Measure real speedup first — e-ink SoC GPUs are weak and Vulkan driver quality varies, so this ships only where it actually helps.
- [ ] **On-demand server lifecycle (start on request, stop when idle / reader closed).** Instead of running continuously: start the model when a request arrives (or when KOReader is foregrounded), and unload the model + stop the service after an idle timeout or when KOReader closes. Expose an externally-triggerable start/stop (Android intent / broadcast) so the plugin can drive it. _Pairs with the koassistant "on-demand local server" item — the plugin triggers, KoLlama serves._
- [ ] **Idle model unloading / keep-alive tuning.** Free the ~500 MB resident model from RAM after N minutes idle. Critical on 3.6 GB Boox hardware, where a loaded model + KOReader leaves little headroom.
- [ ] **In-app settings.** Surface port, context size, thread count, temperature, `max_tokens`, and model selection in the UI (today these are defaults/prefs only).
- [ ] **Better model management.** Larger catalog, custom Hugging Face URL, import an existing GGUF already on the device, download resume, and storage/space display.
- [ ] **Status & diagnostics.** Show load state, tokens/sec, and memory use; add a "Test" button that hits `/health` plus a sample completion so users can confirm the server before opening KOReader.
- [ ] **Reproducible builds — pin llama.cpp.** Build from a tagged llama.cpp release in CI instead of `master`, so the bundled binary is deterministic and won't break when upstream renames the target.
- [ ] **Signed release APK + GitHub Release.** Automate a signed release build and attach the APK to a GitHub Release for a stable, one-tap download link (no local toolchain needed). _Partially done: `release.yml` already publishes an APK to a GitHub Release on every `v*` tag; it's debug-signed until the release keystore secrets are configured in the repo._
- [ ] **Shrink the binary further.** Trim unused ggml backends, evaluate LTO, and measure size vs. speed to get the APK well under its current ~14 MB.

## Exit criteria

KoLlama is "done" as a baseline when offline AI is one-tap on a Boox, the server starts on
demand and frees RAM when idle, GPU acceleration is used wherever it measurably helps, CI is
green, and a signed release APK is published. Remaining items are enhancements on that base.
