package com.acpdk.obdnex.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

data class Command(
    val header: String,
    val reply: String,
    val request: String,
    val seconds: Int,
    val flow: Boolean,
    val years: IntRange,
    val sensors: List<Sensor>,
) {
    fun decode(message: List<Int>): List<Reading> {
        val data = message.drop(request.length / 2 - 1)
        return sensors.filter { it.bit + it.bits <= data.size * BYTE }.map { Reading(it, it.decode(data)) }
    }
}

fun manufacturerCommands(lines: Sequence<String>, make: String?, model: String?, year: Int?): List<Command> {
    val brand = normal(make ?: return emptyList())
    val wanted = setOfNotNull(brand, model?.let { brand + normal(it) })
    val found = lines.filter { normal(key(it)) in wanted }
        .sortedBy { normal(key(it)) == brand }
        .flatMap { line -> Json.parseToJsonElement(line).jsonArray[1].jsonArray.map { command(it.jsonArray) } }
        .toList()
    return found.filter { year == null || year in it.years }.distinctBy { it.header + it.request }
}

/** The lines of [make]'s vehicles: all that [manufacturerCommands] and [moduleHeaders] need, so the file is read once for both. */
fun makeLines(lines: Sequence<String>, make: String?): List<String> {
    val brand = normal(make ?: return emptyList())
    return lines.filter { normal(key(it)).startsWith(brand) }.toList()
}

fun moduleHeaders(lines: Sequence<String>, make: String?): List<String> {
    val brand = normal(make ?: return emptyList())
    return lines.filter { normal(key(it)).startsWith(brand) }
        .flatMap { line -> HEADER.findAll(line).map { it.groupValues[1] } }
        .filter { it.startsWith('7') }
        .distinct()
        .sorted()
        .toList()
}

private val HEADER = Regex("\\[\"([0-9A-F]{3})\",\"[0-9A-F]{3}\"")

private fun command(row: JsonArray): Command {
    val text = { index: Int -> row[index].jsonPrimitive.content }
    val years = row[5].jsonArray.map { it.jsonPrimitive.int }
    val request = text(2)
    return Command(
        header = text(0),
        reply = text(1),
        request = request,
        seconds = row[3].jsonPrimitive.float.toInt().coerceAtLeast(1),
        flow = row[4].jsonPrimitive.int == 1,
        years = years[0]..(years[1].takeIf { it > 0 } ?: Int.MAX_VALUE),
        sensors = row[6].jsonArray.map { signal ->
            val values = signal.jsonArray
            val number = { index: Int -> values[index].jsonPrimitive.float }
            val bit = values[2].jsonPrimitive.int
            val bits = values[3].jsonPrimitive.int
            Sensor(
                pid = request,
                bytes = (bit + bits + BYTE - 1) / BYTE,
                id = MANUFACTURER_PREFIX + values[0].jsonPrimitive.content,
                name = values[1].jsonPrimitive.content,
                unit = values[8].jsonPrimitive.content,
                bit = bit,
                bits = bits,
                mul = number(4),
                div = number(5),
                add = number(6),
                signed = values[7].jsonPrimitive.int == 1,
            )
        },
    )
}

private fun key(line: String) = line.substringAfter('"').substringBefore('"')

private fun normal(text: String) = plain(text).filter(Char::isLetterOrDigit)

const val MANUFACTURER_PREFIX = "M_"
private const val BYTE = 8
