package com.kaisen.jarvis

/** Local-only Qwen3 chat adapter. No prompts are sent to a remote service. */
class LocalQwenEngine private constructor(
    private val model: OnnxModel,
    private val tokenizer: BpeTokenizer,
    private val promptBuilder: PromptBuilder,
    private val config: ModelConfig
) : AutoCloseable {
    internal fun generate(history: List<AMessage>): String {
        val messages = history.takeLast(8).map { Message(it.content, it.role == "user") }
        val inputIds = promptBuilder.buildPromptTokens(
            messages, PromptIntent.QA(config.defaultSystemPrompt + " /no_think"), maxTokens = 512
        )
        val generated = mutableListOf<Int>()
        model.runInferenceStreamingWithPastKV(
            inputIds = inputIds,
            maxTokens = 256,
            endTokenIds = config.eosTokenIds,
            shouldStop = { false },
            onTokenGenerated = { generated.add(it) }
        )
        return tokenizer.decode(generated.drop(4).toIntArray())
            .replace("<|im_end|>", "").replace("<|endoftext|>", "").trim()
            .ifBlank { "I couldn't generate a response. Try asking another way." }
    }

    override fun close() = model.close()

    companion object {
        fun load(files: QwenModelFiles): LocalQwenEngine {
            require(files.isReady()) { "Download Qwen3 before loading it." }
            val tokenizer = BpeTokenizer(files.tokenizerFile)
            val roles = RoleTokenIds(
                systemStart = listOf(tokenizer.getTokenId("<|im_start|>"), tokenizer.getTokenId("system"), tokenizer.getTokenId("Ċ")),
                userStart = listOf(tokenizer.getTokenId("<|im_start|>"), tokenizer.getTokenId("user"), tokenizer.getTokenId("Ċ")),
                assistantStart = listOf(tokenizer.getTokenId("<|im_start|>"), tokenizer.getTokenId("assistant"), tokenizer.getTokenId("Ċ")),
                endToken = tokenizer.getTokenId("<|im_end|>")
            )
            val config = ModelConfig(
                modelName = "Qwen3",
                modelPath = files.modelFile.absolutePath,
                promptStyle = PromptStyle.QWEN3,
                eosTokenIds = setOf(151643, 151645),
                numLayers = 28,
                numKvHeads = 8,
                headDim = 128,
                batchSize = 1,
                defaultSystemPrompt = "You are JARVIS, a helpful on-device assistant. Be clear, accurate, and concise. If unsure, say so.",
                roleTokenIds = roles,
                scalarPosId = true,
                dtype = "float16",
                IsThinkingModeAvailable = true
            )
            val model = OnnxModel(config, files.modelFile)
            return LocalQwenEngine(model, tokenizer, PromptBuilder(tokenizer, config), config)
        }
    }
}
