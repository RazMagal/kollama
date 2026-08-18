package com.kollama

/** A downloadable GGUF model. */
data class ModelInfo(
    val name: String,
    val fileName: String,
    val url: String,
    val approxSizeMb: Int,
    val note: String,
)

/**
 * Curated small instruct models that run acceptably on Boox-class CPUs.
 * All are Q4_K_M GGUF. URLs point at Hugging Face `resolve/main` direct downloads;
 * update them if a repo moves. (Custom URLs / importing existing GGUFs is on the
 * roadmap — see ROADMAP.md "Better model management".)
 */
object ModelCatalog {
    val recommended = listOf(
        ModelInfo(
            name = "Qwen2.5 1.5B Instruct",
            fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
            url = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
            approxSizeMb = 1010,
            note = "Best all-round quality/speed on Boox. Recommended default.",
        ),
        ModelInfo(
            name = "Qwen2.5 0.5B Instruct",
            fileName = "qwen2.5-0.5b-instruct-q4_k_m.gguf",
            url = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf",
            approxSizeMb = 400,
            note = "Fastest / lowest RAM. Good for dictionary & short answers.",
        ),
        ModelInfo(
            name = "Llama 3.2 1B Instruct",
            fileName = "Llama-3.2-1B-Instruct-Q4_K_M.gguf",
            url = "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf",
            approxSizeMb = 810,
            note = "Snappy; solid for translate/explain.",
        ),
        ModelInfo(
            name = "Gemma 2 2B it",
            fileName = "gemma-2-2b-it-Q4_K_M.gguf",
            url = "https://huggingface.co/bartowski/gemma-2-2b-it-GGUF/resolve/main/gemma-2-2b-it-Q4_K_M.gguf",
            approxSizeMb = 1640,
            note = "Nicer writing; needs a bit more RAM.",
        ),
    )
}
