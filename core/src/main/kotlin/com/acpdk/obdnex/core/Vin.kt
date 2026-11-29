package com.acpdk.obdnex.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val ORDER = "ABCDEFGHJKLMNPRSTUVWXYZ1234567890"
private const val YEARS = "ABCDEFGHJKLMNPRSTVWXY123456789"
private const val VALUES = "0123456789.ABCDEFGH..JKLMN.P.R..STUVWXYZ"
private const val FIRST_YEAR = 1980
private const val CYCLE = 30
private const val CHECKED_REGIONS = "12345L"
private val WEIGHTS = listOf(8, 7, 6, 5, 4, 3, 2, 10, 0, 9, 8, 7, 6, 5, 4, 3, 2)
private const val DESCRIPTOR_END = 8
private val NO_YEAR = setOf("WDB", "WDD", "WDC", "WDF", "W1K", "W1N", "W1V")
private val SHAPE = Regex("[A-HJ-NPR-Z0-9]{17}")

@Serializable
class VinTable(val countries: List<List<String>> = emptyList(), val makers: Map<String, String> = emptyMap())

data class Vin(val text: String, val maker: String?, val country: String?, val year: Int?, val misread: Boolean, val make: String? = null, val model: String? = null)

class VinDecoder(private val table: VinTable, private val patterns: Map<String, List<VinPattern>> = emptyMap()) {

    constructor(json: String, types: String = "", patterns: String = "") : this(Json { ignoreUnknownKeys = true }.decodeFromString<VinTable>(json), vinPatterns(types, patterns))

    fun decode(vin: String?, today: Int): Vin? {
        val text = vin?.trim()?.uppercase()?.takeIf(SHAPE::matches) ?: return null
        val sum = text.indices.sumOf { VALUES.indexOf(text[it]) % 10 * WEIGHTS[it] } % 11
        val checks = text[8] == if (sum == 10) 'X' else '0' + sum
        val index = YEARS.indexOf(text[9])
        val candidates = listOf(0, 1, 2).map { FIRST_YEAR + it * CYCLE + index }.filter { index >= 0 && it <= today + 1 }
        val checked = checks && text[0] in CHECKED_REGIONS
        val modern = if (text[6].isLetter()) 1 else 0
        val descriptor = text.substring(DESCRIPTOR_START, DESCRIPTOR_END)
        val type = patterns[text.take(3)].orEmpty().filter { it.matches(descriptor) }.sortedByDescending { it.weight }
        val coded = when {
            checked -> candidates.firstOrNull { (it - FIRST_YEAR) / CYCLE % 2 == modern } ?: candidates.lastOrNull()
            type.isNotEmpty() -> candidates.lastOrNull { year -> type.any { year in it.years } }
            text.take(3) in NO_YEAR -> null
            else -> candidates.lastOrNull()
        }
        val dated = type.filter { coded == null || coded in it.years }.ifEmpty { type }
        val maker = table.makers[text.take(3)] ?: table.makers[text.take(2)]
        return Vin(
            text = text,
            maker = maker,
            make = (dated.firstOrNull()?.make?.let { carMake(it) ?: it }) ?: maker?.let(::carMake),
            model = dated.firstOrNull()?.model,
            country = table.countries.firstOrNull { (first, last) -> within(text, first, last) }?.get(2),
            year = coded ?: dated.singleOrNull()?.years?.takeIf { it.last - it.first <= 1 }?.last,
            misread = !checks && text[0] in CHECKED_REGIONS,
        )
    }

    private fun within(vin: String, first: String, last: String): Boolean {
        fun rank(code: String) = code.fold(0) { total, char -> total * ORDER.length + ORDER.indexOf(char) }
        return rank(vin.take(first.length)) in rank(first)..rank(last)
    }
}

data class VinPattern(val pattern: String, val make: String, val model: String, val years: IntRange) {
    val weight get() = pattern.count { it != '*' && it != '[' && it != ']' }

    fun matches(descriptor: String): Boolean {
        var at = 0
        var index = 0
        while (index < pattern.length) {
            val seen = descriptor.getOrNull(at++) ?: return false
            if (pattern[index] == '[') {
                val end = pattern.indexOf(']', index)
                if (end < 0 || !choice(pattern.substring(index + 1, end), seen)) return false
                index = end + 1
            } else {
                if (pattern[index] != '*' && pattern[index] != seen) return false
                index++
            }
        }
        return true
    }

    private fun choice(set: String, char: Char): Boolean {
        val negated = set.startsWith('^')
        val body = set.removePrefix("^")
        var index = 0
        var found = false
        while (index < body.length) {
            if (body.getOrNull(index + 1) == '-' && index + 2 < body.length) {
                found = found || char in body[index]..body[index + 2]
                index += RANGE_STEP
            } else {
                found = found || char == body[index]
                index++
            }
        }
        return found != negated
    }
}

fun vinPatterns(types: String, patterns: String): Map<String, List<VinPattern>> {
    val fromTypes = types.lineSequence().map { it.split('\t') }.filter { it.size >= FIELDS }.flatMap { row ->
        val pattern = "*".repeat(row[1].toInt() - DESCRIPTOR_START) + row[2]
        row[0].split(',').map { it to VinPattern(pattern, row[3], row[4], span(row[5], row[6])) }
    }
    val fromCatalog = patterns.lineSequence().map { it.split('\t') }.filter { it.size >= FIELDS - 1 }.map { row ->
        row[0] to VinPattern(row[3], row[4], row[5], span(row[1], row[2]))
    }
    return (fromTypes + fromCatalog).groupBy({ it.first }, { it.second })
}

private fun span(first: String, last: String) = (first.toIntOrNull() ?: 0)..(last.toIntOrNull() ?: Int.MAX_VALUE)

private const val FIELDS = 7
private const val DESCRIPTOR_START = 3
private const val RANGE_STEP = 3
