package app.obdmain.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val ORDER = "ABCDEFGHJKLMNPRSTUVWXYZ1234567890"
private const val YEARS = "ABCDEFGHJKLMNPRSTVWXY123456789"
private const val VALUES = "0123456789.ABCDEFGH..JKLMN.P.R..STUVWXYZ"
private const val FIRST_YEAR = 1980
private const val CYCLE = 30
private const val CHECKED_REGIONS = "12345L"
private val WEIGHTS = listOf(8, 7, 6, 5, 4, 3, 2, 10, 0, 9, 8, 7, 6, 5, 4, 3, 2)
private val NO_YEAR = setOf("WDB", "WDD", "WDC", "WDF", "W1K", "W1N", "W1V")
private val SHAPE = Regex("[A-HJ-NPR-Z0-9]{17}")

@Serializable
class VinTable(val countries: List<List<String>> = emptyList(), val makers: Map<String, String> = emptyMap())

data class Vin(val text: String, val maker: String?, val country: String?, val year: Int?, val misread: Boolean, val make: String? = null, val model: String? = null)

class VinDecoder(private val table: VinTable, private val types: List<VinType> = emptyList()) {

    constructor(json: String, types: String = "") : this(Json { ignoreUnknownKeys = true }.decodeFromString<VinTable>(json), vinTypes(types))

    fun decode(vin: String?, today: Int): Vin? {
        val text = vin?.trim()?.uppercase()?.takeIf(SHAPE::matches) ?: return null
        val sum = text.indices.sumOf { VALUES.indexOf(text[it]) % 10 * WEIGHTS[it] } % 11
        val checks = text[8] == if (sum == 10) 'X' else '0' + sum
        val index = YEARS.indexOf(text[9])
        val candidates = listOf(0, 1, 2).map { FIRST_YEAR + it * CYCLE + index }.filter { index >= 0 && it <= today + 1 }
        val checked = checks && text[0] in CHECKED_REGIONS
        val modern = if (text[6].isLetter()) 1 else 0
        val type = types.filter { it.matches(text) }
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
            make = dated.firstOrNull()?.make ?: maker?.let(::carMake),
            model = dated.map { it.model }.distinct().singleOrNull(),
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

data class VinType(val makers: Set<String>, val offset: Int, val prefix: String, val make: String, val model: String, val years: IntRange) {
    fun matches(vin: String) = vin.take(3) in makers && vin.startsWith(prefix, offset)
}

fun vinTypes(text: String) = text.lineSequence().map { it.split('\t') }.filter { it.size >= TYPE_FIELDS }.mapNotNull { row ->
    val from = row[5].toIntOrNull() ?: return@mapNotNull null
    VinType(row[0].split(',').toSet(), row[1].toInt(), row[2], row[3], row[4], from..(row[6].toIntOrNull() ?: Int.MAX_VALUE))
}.toList()

private const val TYPE_FIELDS = 7
