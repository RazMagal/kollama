# Building & installing KoLlama

## Prerequisites
- **JDK 17** and the **Android SDK** (Android Studio, or command-line tools).
- **Android NDK r26+** — needed to cross-compile `llama-server`. Note its path.
- `cmake` and `git` on `PATH`.

## Step 1 — Build the inference binary
The APK needs the native server binary bundled first (it's not in git):

```bash
ANDROID_NDK_HOME=/path/to/android-ndk ./scripts/build-llama-server.sh
```

This clones llama.cpp, cross-compiles `llama-server` for `arm64-v8a` (static, no OpenMP, no
curl), and copies it to `app/src/main/jniLibs/arm64-v8a/libllamaserver.so`.

Pin a specific llama.cpp release for reproducibility:

```bash
ANDROID_NDK_HOME=/path/to/ndk ./scripts/build-llama-server.sh b4000
```

## Step 2 — Build the APK
```bash
./gradlew assembleDebug
# -> app/build/outputs/apk/debug/app-debug.apk
```

## Step 3 — Sideload to the Boox
Copy the APK to the device and open it to install (allow "install from unknown sources" for
your file manager), or:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Step 4 — First run
1. Open **KoLlama**, pick a model under **Download a model**, wait for it to finish.
2. Select the model, tap **Start server**. Grant the notification permission when asked.
3. Confirm it's up — from a terminal on the device, or another app:
   `http://127.0.0.1:8080/v1/models` should respond.

## Step 5 — Point KOReader at it
In the Assistant plugin's `configuration.lua`:
```lua
provider = "openai_local",   -- already defined in configuration.sample.lua
```
Then highlight text → **AI Assistant** → **Ask**.

## Keeping it alive on Boox (important)
Onyx firmware kills background apps. To keep the server running while you read:
- **Whitelist KoLlama** in the device's battery/optimization settings ("keep running" / don't
  optimize / allow background).
- KoLlama already runs a foreground service + wake lock, but the OS whitelist is still needed
  on many Boox builds.
- Keep the KoLlama notification present.

## CI builds
`.github/workflows/build.yml` builds the binary and the APK on GitHub Actions and uploads the
APK as an artifact. Trigger it via **Actions → Build APK → Run workflow**, or on push to
`main`.

`.github/workflows/release.yml` publishes an installable APK to a GitHub Release when you
push a `v*` tag (`git tag v0.1.0 && git push origin v0.1.0`) — signed with the project key if
the `KEYSTORE_*` secrets are configured, debug-signed otherwise.

## Troubleshooting
- **"Server binary missing" in the app** → Step 1 didn't produce
  `app/src/main/jniLibs/arm64-v8a/libllamaserver.so`. Re-run the build script and rebuild.
- **Server starts then dies immediately** → usually out-of-memory. Use a smaller model/quant
  or lower the context size.
- **KOReader can't reach it** → make sure the server is started and the port matches; some
  firewall/VPN apps intercept loopback (rare).
- **Build script can't find `llama-server`** → llama.cpp renamed/moved the target; check the
  `bin/` output dir of the cmake build and adjust the script's `find`.
