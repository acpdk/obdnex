package com.acpdk.obdnex.core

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

class FaultCatalog(private val open: () -> InputStream) {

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
        open().bufferedReader().useLines { lines ->
            lines.firstOrNull { it.startsWith("{\"code\":\"$code\"") }
                ?.let { json.decodeFromString<FaultInfo>(it) }
                ?.let { it.copy(title = sentence(it.title)) }
        }
    }

    private suspend fun titles(): Map<String, String> = titles ?: loading.withLock {
        titles ?: withContext(Dispatchers.IO) {
            open().bufferedReader().useLines { lines ->
                lines.mapNotNull { runCatching { json.decodeFromString<FaultTitle>(it) }.getOrNull() }.associate { it.code to sentence(it.title) }
            }
        }.also { loaded ->
            lowered = loaded.map { (code, title) -> code to title.lowercase() }
            titles = loaded
        }
    }

    private companion object {
        const val LIMIT = 100
    }
}

fun sentence(title: String) = title.split(' ').mapIndexed { index, word ->
    if (index == 0 || word.any(Char::isDigit) || word.none(Char::isLowerCase)) word else word.replaceFirstChar(Char::lowercase)
}.joinToString(" ")
