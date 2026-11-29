package com.acpdk.obdnex.core

import kotlinx.serialization.Serializable

enum class CodeKind(val mode: String) { Stored("03"), Pending("07"), Permanent("0A") }

@Serializable
data class TroubleCode(val code: String, val kind: CodeKind, val module: Module? = null, val failure: Int? = null)

fun troubleCode(high: Int, low: Int): String? {
    if (high == 0 && low == 0) return null
    val system = "PCBU"[high shr 6]
    return "$system%X%X%02X".format((high shr 4) and 3, high and 15, low)
}

fun troubleCodes(data: List<Int>): List<String> =
    data.drop(data.size % 2).chunked(2).mapNotNull { (high, low) -> troubleCode(high, low) }

fun moduleCodes(reply: List<Int>, module: Module): List<TroubleCode> =
    reply.drop(3).chunked(4).filter { it.size == 4 }.mapNotNull { (high, low, failure, status) ->
        val kind = if (status and CONFIRMED == 0 && status and PENDING != 0) CodeKind.Pending else CodeKind.Stored
        troubleCode(high, low)?.let { TroubleCode(it, kind, module, failure.takeIf { it != 0 }) }
    }

private const val PENDING = 0x04
private const val CONFIRMED = 0x08
