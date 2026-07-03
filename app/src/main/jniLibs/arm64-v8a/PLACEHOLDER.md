# Put the inference binary here

The bundled `llama-server` (built for `arm64-v8a`) must be placed in this folder as:

    libllamaserver.so

It is **not** checked into git (it's large and built from source). Produce it with:

    ANDROID_NDK_HOME=/path/to/ndk ./scripts/build-llama-server.sh

or let GitHub Actions build it (see `.github/workflows/build.yml`).

Android extracts and marks executable only files named `lib*.so` from `jniLibs`, which is
why the server binary is shipped under this name and launched from `nativeLibraryDir`
(see `LlamaServer.kt`).
