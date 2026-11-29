package com.kaisen.jarvis

import android.util.Log
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.Normalizer

/** Byte-level BPE tokenizer for the Qwen3 tokenizer.json format. */
class BpeTokenizer(tokenizerFile: File) {
    private val vocab: Map<String, Int>
    private val idToToken: Map<Int, String>
    private val bpeRanks: Map<Pair<String, String>, Int>
    private val specialTokens: Map<String, Int>
    private val specialById: Map<Int, String>
    private val nfcNormalize: Boolean
    private val byteEncoder: Map<Int, Char>
    private val byteDecoder: Map<Char, Int>

    companion object { private const val TAG = "BpeTokenizer" }

    private val preTokenPattern = Regex(
        """(?i:'s|'t|'re|'ve|'m|'ll|'d)|[^\r\n\p{L}\p{N}]?+\p{L}+|\p{N}{1,3}| ?[^\s\p{L}\p{N}]++[\r\n]*|\s*[\r\n]|\s+(?!\S)|\s+"""
    )

    init {
        require(tokenizerFile.isFile && tokenizerFile.length() > 1_000_000L) { "Qwen tokenizer file is missing or incomplete." }
        val json = JSONObject(tokenizerFile.readText(Charsets.UTF_8))
        val model = json.getJSONObject("model")
        vocab = model.getJSONObject("vocab").toIntMap()
        idToToken = vocab.entries.associate { it.value to it.key }
        val merges = model.getJSONArray("merges")
        val mergePairs = (0 until merges.length()).map { index ->
            when (val item = merges.get(index)) {
                is String -> item.split(" ").also { require(it.size == 2) }.let { it[0] to it[1] }
                is org.json.JSONArray -> item.getString(0) to item.getString(1)
                else -> error("Unsupported BPE merge entry.")
            }
        }
        bpeRanks = mergePairs.withIndex().associate { it.value to it.index }
        val added = json.optJSONArray("added_tokens")
        specialTokens = if (added == null) emptyMap() else
            (0 until added.length()).associate {
                val item = added.getJSONObject(it)
                item.getString("content") to item.getInt("id")
            }
        specialById = specialTokens.entries.associate { it.value to it.key }
        nfcNormalize = json.optJSONObject("normalizer")?.optString("type") == "NFC"

        val bytes = mutableListOf<Int>()
        (33..126).forEach(bytes::add)
        (161..172).forEach(bytes::add)
        (174..255).forEach(bytes::add)
        val codePoints = bytes.toMutableList()
        var extra = 0
        for (value in 0..255) if (value !in bytes) {
            bytes.add(value)
            codePoints.add(256 + extra++)
        }
        byteEncoder = bytes.indices.associate { bytes[it] to codePoints[it].toChar() }
        byteDecoder = byteEncoder.entries.associate { it.value to it.key }
        Log.d(TAG, "Loaded tokenizer vocab=${vocab.size}, merges=${bpeRanks.size}")
    }

    fun tokenize(text: String): IntArray {
        val result = mutableListOf<Int>()
        val normalized = if (nfcNormalize) Normalizer.normalize(text, Normalizer.Form.NFC) else text
        val specialRegex = specialTokens.keys.sortedByDescending { it.length }
            .takeIf { it.isNotEmpty() }?.joinToString("|") { Regex.escape(it) }?.let(::Regex)

        fun encodePlain(part: String) {
            preTokenPattern.findAll(part).forEach { match ->
                val encoded = buildString {
                    match.value.toByteArray(Charsets.UTF_8).forEach { byte ->
                        append(byteEncoder[byte.toInt() and 0xff] ?: '\uFFFD')
                    }
                }
                bpe(encoded).forEach { vocab[it]?.let(result::add) }
            }
        }

        if (specialRegex == null) encodePlain(normalized) else {
            var cursor = 0
            specialRegex.findAll(normalized).forEach { match ->
                if (match.range.first > cursor) encodePlain(normalized.substring(cursor, match.range.first))
                specialTokens[match.value]?.let(result::add)
                cursor = match.range.last + 1
            }
            if (cursor < normalized.length) encodePlain(normalized.substring(cursor))
        }
        return result.toIntArray()
    }

    fun decode(ids: IntArray): String {
        val output = StringBuilder()
        val pending = ByteArrayOutputStream()
        fun flush() {
            if (pending.size() > 0) {
                output.append(pending.toByteArray().toString(Charsets.UTF_8))
                pending.reset()
            }
        }
        ids.forEach { id ->
            val token = idToToken[id]
            if (token != null) token.forEach { char ->
                val byte = byteDecoder[char]
                if (byte != null) pending.write(byte) else { flush(); output.append(char) }
            } else {
                flush()
                output.append(specialById[id] ?: "")
            }
        }
        flush()
        val decoded = output.toString()
        return if (nfcNormalize) Normalizer.normalize(decoded, Normalizer.Form.NFC) else decoded
    }

    fun getTokenId(token: String): Int = specialTokens[token] ?: vocab[token]
        ?: throw IllegalArgumentException("Token '$token' is missing from tokenizer.json.")

    private fun bpe(token: String): List<String> {
        var word = token.map { it.toString() }.toMutableList()
        var pairs = getPairs(word)
        while (pairs.isNotEmpty()) {
            val best = pairs.minByOrNull { bpeRanks[it] ?: Int.MAX_VALUE } ?: break
            if (best !in bpeRanks) break
            val (first, second) = best
            val merged = mutableListOf<String>()
            var i = 0
            while (i < word.size) {
                if (i < word.size - 1 && word[i] == first && word[i + 1] == second) {
                    merged.add(first + second); i += 2
                } else { merged.add(word[i]); i++ }
            }
            word = merged
            pairs = getPairs(word)
        }
        return word
    }

    private fun getPairs(word: List<String>): Set<Pair<String, String>> =
        (0 until word.size - 1).map { word[it] to word[it + 1] }.toSet()

    private fun JSONObject.toIntMap(): Map<String, Int> =
        keys().asSequence().associateWith { getInt(it) }
}
