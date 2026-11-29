package com.kaisen.jarvis

class PromptBuilder(
    private val tokenizer: BpeTokenizer,
    private val config: ModelConfig
) {
    fun buildPromptTokens(messages: List<Message>, intent: PromptIntent, maxTokens: Int = 500): IntArray {
        return when (config.promptStyle) {
            PromptStyle.QWEN2_5, PromptStyle.QWEN3 -> when (intent) {
                is PromptIntent.QA -> buildQwenChatPrompt(messages, intent.systemPrompt, maxTokens)
            }
        }
    }

    private fun buildQwenQA(userInput: String, systemPromptOverride: String?): IntArray {
        val systemPrompt = systemPromptOverride ?: config.defaultSystemPrompt
        val userPrompt = "Q: $userInput\nA:"

        val systemTokens = tokenizer.tokenize(systemPrompt)
        val userTokens = tokenizer.tokenize(userPrompt)

        return buildList {
            addAll(config.roleTokenIds.systemStart)
            addAll(systemTokens.toList())
            add(config.roleTokenIds.endToken)

            addAll(config.roleTokenIds.userStart)
            addAll(userTokens.toList())
            add(config.roleTokenIds.endToken)

            addAll(config.roleTokenIds.assistantStart)
        }.toIntArray()
    }

    fun buildQwenChatPrompt(messages: List<Message>, systemPrompt: String? = null, maxTokens: Int = 500): IntArray {
        require(maxTokens > 0) { "maxTokens must be positive." }

        val systemStart = config.roleTokenIds.systemStart
        val assistantStart = config.roleTokenIds.assistantStart
        val end = config.roleTokenIds.endToken
        val systemTokens = tokenizer.tokenize(systemPrompt ?: config.defaultSystemPrompt)

        // Keep the system prompt bounded so it cannot consume the entire context
        // window and silently remove the user's messages.
        val markerBudget = systemStart.size + 1 + assistantStart.size
        val systemBudget = minOf(systemTokens.size, 128, (maxTokens - markerBudget - 1).coerceAtLeast(0))
        val result = mutableListOf<Int>()
        result.addAll(systemStart)
        result.addAll(systemTokens.take(systemBudget))
        result.add(end)

        val remainingBudget = (maxTokens - result.size - assistantStart.size).coerceAtLeast(0)
        val selectedTurns = ArrayDeque<List<Int>>()
        var usedTokens = 0

        // Preserve the newest conversation turns and never split role/end markers.
        for (message in messages.asReversed()) {
            val roleTokens = if (message.isUser) config.roleTokenIds.userStart else assistantStart
            val bodyTokens = tokenizer.tokenize(message.text).toList()
            val markerCost = roleTokens.size + 1
            val available = remainingBudget - usedTokens
            if (available < markerCost) break

            val bodyBudget = available - markerCost
            val keptBody = if (bodyTokens.size > bodyBudget) bodyTokens.takeLast(bodyBudget) else bodyTokens
            selectedTurns.addFirst(buildList {
                addAll(roleTokens)
                addAll(keptBody)
                add(end)
            })
            usedTokens += markerCost + keptBody.size

            if (keptBody.size < bodyTokens.size) break
        }

        selectedTurns.forEach(result::addAll)
        result.addAll(assistantStart)
        return result.toIntArray()
    }
}
