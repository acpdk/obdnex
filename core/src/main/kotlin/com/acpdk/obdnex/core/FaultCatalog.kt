package com.acpdk.obdnex.core

import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class FaultInfo(
    val code: String,
    val title: String,
    val description: String = "",
    val causes: List<Cause> = emptyList(),
    val symptoms: List<String> = emptyList(),
    val repair: Repair? = null,
    val flags: Flags = Flags(),
    val related: List<String> = emptyList(),
) {
    @Serializable
    data class Cause(val label: String, val likelihood: Likelihood)

    @Serializable
    data class Repair(val difficulty: Difficulty, val diy: Boolean = false, val cost: String, val hours: String)

    @Serializable
    data class Flags(
        val engineLight: Boolean = false,
        val emissions: Boolean = false,
        val driveCycle: Boolean = false,
        val limpMode: Boolean = false,
    )
}

@Serializable
enum class Likelihood {
    @SerialName("high") High,
    @SerialName("medium") Medium,
    @SerialName("low") Low,
}

@Serializable
enum class Difficulty {
    @SerialName("easy") Easy,
    @SerialName("medium") Medium,
    @SerialName("hard") Hard,
    @SerialName("shop_only") Workshop,
}

@Serializable
data class FaultTitle(val code: String, val title: String)

/**
 * The offline fault catalog, split at build time so no lookup reads all of it: [TITLES] lists every code and title,
 * one `code<TAB>title` per line, and [shard] holds the full entries whose code starts the same way.
 * [open] gives one of those files by name.
 */
class FaultCatalog(private val open: (String) -> InputStream) {

    private val json = Json { ignoreUnknownKeys = true }
    private val loading = Mutex()
    @Volatile private var titles: Map<String, String>? = null
    @Volatile private var lowered: List<Pair<String, String>> = emptyList()

    suspend fun search(query: String, limit: Int = LIMIT): List<FaultTitle> {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter(String::isNotEmpty)
        if (words.isEmpty()) return emptyList()
        val all = titles()
        return withContext(Dispatchers.Default) {
            lowered.asSequence()
                .filter { (code, title) -> code.startsWith(query.trim(), ignoreCase = true) || words.all { it in title } }
                .take(limit)
                .map { (code) -> FaultTitle(code, all.getValue(code)) }
                .toList()
        }
    }

    suspend fun titles(codes: Collection<String>): Map<String, String> {
        val all = titles()
        return codes.mapNotNull { code -> all[code]?.let { code to it } }.toMap()
    }

    suspend fun find(code: String): FaultInfo? = withContext(Dispatchers.IO) {
        val name = shard(code) ?: return@withContext null
        val stream = try {
            open(name)
        } catch (_: IOException) {
            return@withContext null
        }
        stream.bufferedReader().useLines { lines ->
            lines.firstOrNull { it.startsWith("{\"code\":\"$code\"") }
                ?.let { json.decodeFromString<FaultInfo>(it) }
                ?.let { it.copy(title = sentence(it.title)) }
        }
    }

    private suspend fun titles(): Map<String, String> = titles ?: loading.withLock {
        titles ?: withContext(Dispatchers.IO) {
            open(TITLES).bufferedReader().useLines { lines ->
                lines.mapNotNull { line -> line.split('\t', limit = 2).takeIf { it.size == 2 } }.associate { (code, title) -> code to sentence(title) }
            }
        }.also { loaded ->
            lowered = loaded.map { (code, title) -> code to title.lowercase() }
            titles = loaded
        }
    }

    companion object {
        const val TITLES = "faults/titles.tsv"
        private const val SHARD = 3
        private const val LIMIT = 100

        /** The file holding [code]'s entry, or null for a code that cannot name one. */
        fun shard(code: String): String? = code.take(SHARD).takeIf { it.length == SHARD && it.all { c -> c in 'A'..'Z' || c in '0'..'9' } }?.let { "faults/$it.jsonl" }
    }
}

fun sentence(title: String) = title.split(' ').mapIndexed { index, word ->
    if (index == 0 || word.any(Char::isDigit) || word.none(Char::isLowerCase)) word else word.replaceFirstChar(Char::lowercase)
}.joinToString(" ")
