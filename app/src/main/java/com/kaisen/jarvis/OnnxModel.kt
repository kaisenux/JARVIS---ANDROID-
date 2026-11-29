package com.kaisen.jarvis

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.util.Log
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.nio.ShortBuffer

class OnnxModel(private val config: ModelConfig, private val modelFile: File) : AutoCloseable {

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val session: OrtSession = initializeModel()

    companion object {
        const val MAX_TOKENS = 1024
        const val MAX_INPUT_TOKENS = 512
        const val TEMPERATURE = 0.8f
        const val REPETITION_PENALTY = 1.5f
        private const val TAG = "OnnxModel"
    }

    // Initialize ONNX session from asset model path
    private fun initializeModel(): OrtSession {
        require(modelFile.isFile && modelFile.length() > 500_000_000L) {
            "Qwen3 model file is missing or incomplete."
        }
        Log.d(TAG, "Loading model from: ${modelFile.absolutePath}")
        val opts = OrtSession.SessionOptions()
        return try {
            opts.setIntraOpNumThreads(4)
            env.createSession(modelFile.absolutePath, opts)
        } finally {
            opts.close()
        }
    }

    override fun close() {
        session.close()
    }

    // Temperature scaling for logits
    private fun applyTemperature(logits: FloatArray, temperature: Float): FloatArray {
        if (temperature == 1.0f) return logits
        Log.d(TAG, "Applying temperature: $temperature")
        return FloatArray(logits.size) { i -> logits[i] / temperature }
    }

    // Penalize previously generated tokens to reduce repetition
    private fun applyRepetitionPenalty(logits: FloatArray, generated: List<Int>, penalty: Float): FloatArray {
        if (penalty == 1.0f) return logits
        Log.d(TAG, "Applying repetition penalty: $penalty")
        val adjusted = logits.copyOf()
        for (tokenId in generated) {
            if (tokenId in adjusted.indices) {
                if (adjusted[tokenId] < 0) {
                    adjusted[tokenId] *= penalty
                } else {
                    adjusted[tokenId] /= penalty
                }
            }
        }
        return adjusted
    }

    // Normal inference all iterations at once
    fun runInference(
        inputIds: IntArray,
        maxTokens: Int = 1024,
        endTokenId: Int = 151645
    ): IntArray {
        val generated = inputIds.toMutableList()

        for (i in 0 until maxTokens) {
            val seqLen = generated.size.toLong()
            // val inputNameMap = session.inputNames.associateBy { it }

            // Create input_ids tensor
            val inputIdsArray = generated.map { it.toLong() }.toLongArray()
            val inputIdsBuffer = LongBuffer.wrap(inputIdsArray)
            val inputTensor = OnnxTensor.createTensor(env, inputIdsBuffer, longArrayOf(1, seqLen))

            // Create attention_mask tensor
            val attnMaskArray = LongArray(seqLen.toInt()) { 1L }
            val attnMaskBuffer = LongBuffer.wrap(attnMaskArray)
            val attnTensor = OnnxTensor.createTensor(env, attnMaskBuffer, longArrayOf(1, seqLen))

            // Create position_ids tensor
            val posIdsArray = LongArray(seqLen.toInt()) { it.toLong() }
            val posIdsBuffer = LongBuffer.wrap(posIdsArray)
            val posTensor = OnnxTensor.createTensor(env, posIdsBuffer, longArrayOf(1, seqLen))

            val inputs: Map<String, OnnxTensor> = mapOf(
                "input_ids" to inputTensor,
                "attention_mask" to attnTensor,
                "position_ids" to posTensor
            )

            val results = session.run(inputs)
            val output = results[0].value as Array<Array<FloatArray>>
            val logits = output[0].last()  // last token's logits
            val nextTokenId = logits.indices.maxByOrNull { logits[it] } ?: 0
            generated.add(nextTokenId)

            // Close tensors
            inputTensor.close()
            attnTensor.close()
            posTensor.close()
            results.close()

            // Break if end token
            if (nextTokenId == endTokenId) break
        }

        return generated.toIntArray()
    }

    // Run Inference streaming the output
    fun runInferenceStreaming(
        inputIds: IntArray,
        maxTokens: Int = 1024,
        endTokenIds: Set<Int> = setOf(151645),
        shouldStop: () -> Boolean = { false },
        onTokenGenerated: (Int) -> Unit
    ) {
        val generated = inputIds.toMutableList()

        for (i in 0 until maxTokens) {
            if (shouldStop()) break

            val seqLen = generated.size.toLong()

            val inputIdsTensor = OnnxTensor.createTensor(
                env,
                LongBuffer.wrap(generated.map { it.toLong() }.toLongArray()),
                longArrayOf(1, seqLen)
            )
            val attnTensor = OnnxTensor.createTensor(
                env, LongBuffer.wrap(LongArray(seqLen.toInt()) { 1L }), longArrayOf(1, seqLen)
            )
            val posTensor = OnnxTensor.createTensor(
                env,
                LongBuffer.wrap(LongArray(seqLen.toInt()) { it.toLong() }),
                longArrayOf(1, seqLen)
            )

            val inputs = mapOf(
                "input_ids" to inputIdsTensor,
                "attention_mask" to attnTensor,
                "position_ids" to posTensor
            )

            val results = session.run(inputs)
            val output = results[0].value as Array<Array<FloatArray>>
            val logits = output[0].last()
            val nextTokenId = logits.indices.maxByOrNull { logits[it] } ?: 0
            generated.add(nextTokenId)

            inputIdsTensor.close()
            attnTensor.close()
            posTensor.close()
            results.close()

            onTokenGenerated(nextTokenId)
            if (nextTokenId in endTokenIds) break
        }
    }

    // Run Inference with streaming and past key values
    fun runInferenceStreamingWithPastKV(
        inputIds: IntArray,
        maxTokens: Int = MAX_TOKENS,
        endTokenIds: Set<Int> = config.eosTokenIds,
        shouldStop: () -> Boolean = { false },
        onTokenGenerated: (Int) -> Unit
    ) {
        require(inputIds.isNotEmpty()) { "The prompt must contain at least one token." }
        require(maxTokens >= 0) { "maxTokens cannot be negative." }

        val generated = inputIds.toMutableList()
        val numLayers = config.numLayers
        val numKvHeads = config.numKvHeads
        val headDim = config.headDim
        val batchSize = config.batchSize
        val isQwen3 = config.modelName.contains("qwen3", ignoreCase = true)
        val modelInputNames = session.inputNames

        val cacheInputPattern = Regex("""past_key_values\.(\d+)\.(key|value)""")
        val cacheOutputPattern = Regex("""(?:present|past_key_values)[._](\d+)[._](key|value)""")
        val cacheInputNames = session.inputNames.filter { cacheInputPattern.matches(it) }
        require(cacheInputNames.size == numLayers * 2) {
            "The loaded ONNX graph exposes ${cacheInputNames.size} KV-cache inputs; expected ${numLayers * 2}."
        }
        val cacheOutputNames = session.outputNames.associateBy { name ->
            cacheOutputPattern.matchEntire(name)?.groupValues?.let { "${it[1]}.${it[2]}" }
        }.filterKeys { it != null }.mapKeys { it.key!! }
        require(cacheOutputNames.size == numLayers * 2) {
            "The loaded ONNX graph does not expose all expected KV-cache outputs."
        }

        val pastKeyValues = mutableMapOf<String, OnnxTensor>()
        cacheInputNames.forEach { name ->
            val match = cacheInputPattern.matchEntire(name)
                ?: error("Unexpected KV-cache input name: $name")
            val layer = match.groupValues[1].toInt()
            require(layer in 0 until numLayers) { "Unexpected KV-cache layer: $layer" }
            val shape = longArrayOf(batchSize.toLong(), numKvHeads.toLong(), 0, headDim.toLong())
            pastKeyValues[name] = if (config.dtype == "float16") {
                OnnxTensor.createTensor(env, ShortBuffer.wrap(ShortArray(0)), shape, OnnxJavaType.FLOAT16)
            } else {
                OnnxTensor.createTensor(env, FloatBuffer.wrap(FloatArray(0)), shape)
            }
        }
        val initialPastValues = pastKeyValues.values.toList()
        var initialPastOwned = true
        var currentResult: OrtSession.Result? = null
        var totalPosition = inputIds.size.toLong()

        try {
            for (i in 0 until maxTokens) {
                if (shouldStop()) break

                val currentInput = if (i == 0) inputIds else intArrayOf(generated.last())
                val seqLen = currentInput.size.toLong()
                val inputTensors = mutableListOf<OnnxTensor>()

                try {
                    val inputIdsTensor = OnnxTensor.createTensor(
                        env,
                        LongBuffer.wrap(currentInput.map { it.toLong() }.toLongArray()),
                        longArrayOf(1, seqLen)
                    ).also(inputTensors::add)

                    val attentionTensor = if (isQwen3) {
                        OnnxTensor.createTensor(
                            env,
                            LongBuffer.wrap(LongArray(totalPosition.toInt()) { 1L }),
                            longArrayOf(1, totalPosition)
                        )
                    } else {
                        OnnxTensor.createTensor(
                            env,
                            LongBuffer.wrap(LongArray(seqLen.toInt()) { 1L }),
                            longArrayOf(1, seqLen)
                        )
                    }.also(inputTensors::add)

                    val startPos = totalPosition - seqLen
                    val inputs = mutableMapOf<String, OnnxTensor>(
                        "input_ids" to inputIdsTensor,
                        "attention_mask" to attentionTensor
                    )
                    // Exported Qwen ONNX graphs differ: some expose position_ids,
                    // while others derive positions internally. Pass it only when
                    // the loaded graph explicitly declares that input.
                    if ("position_ids" in modelInputNames) {
                        val positionTensor = OnnxTensor.createTensor(
                            env,
                            LongBuffer.wrap(LongArray(seqLen.toInt()) { j -> startPos + j }),
                            longArrayOf(1, seqLen)
                        ).also(inputTensors::add)
                        inputs["position_ids"] = positionTensor
                    }
                    inputs.putAll(pastKeyValues)

                    val results = session.run(inputs)
                    // The new run has consumed the previous KV cache. Keep its result
                    // alive as the owner of the returned cache tensors until the next run.
                    currentResult?.close()
                    if (initialPastOwned) {
                        initialPastValues.forEach { it.close() }
                        initialPastOwned = false
                    }
                    currentResult = results

                    repeat(numLayers) { layer ->
                        listOf("key", "value").forEach { kv ->
                            val inputName = "past_key_values.$layer.$kv"
                            val outputName = cacheOutputNames["$layer.$kv"]
                                ?: error("Missing ONNX KV-cache output for layer $layer ($kv).")
                            val outputValue = results.get(outputName).orElseThrow {
                                IllegalStateException("ONNX output '$outputName' is missing.")
                            }
                            pastKeyValues[inputName] = outputValue as? OnnxTensor
                                ?: error("ONNX output '$outputName' is not a tensor.")
                        }
                    }

                    val logitsName = session.outputNames.firstOrNull { it == "logits" }
                        ?: session.outputNames.firstOrNull { it.contains("logits", ignoreCase = true) }
                        ?: error("The ONNX graph does not expose a logits output.")
                    val logitsValue = results.get(logitsName).orElseThrow {
                        IllegalStateException("ONNX logits output is missing.")
                    }
                    val logits = (logitsValue.value as Array<Array<FloatArray>>)[0].last()
                    val nextTokenId = logits.indices.maxByOrNull { logits[it] } ?: break
                    if (nextTokenId in endTokenIds) break

                    onTokenGenerated(nextTokenId)
                    generated.add(nextTokenId)
                    totalPosition += 1
                } finally {
                    inputTensors.asReversed().forEach { tensor ->
                        runCatching { tensor.close() }
                    }
                }
            }
        } finally {
            if (currentResult != null) {
                runCatching { currentResult?.close() }
            } else if (initialPastOwned) {
                initialPastValues.forEach { tensor -> runCatching { tensor.close() } }
            }
        }
    }
}
