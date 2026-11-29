package com.acpdk.obdnex.core

enum class ClearOutcome { Cleared, Rejected, Silent }

data class ClearReply(val module: Module?, val outcome: ClearOutcome, val reason: Int? = null)

fun clearReply(module: Module?, data: List<Int>, service: Int): ClearReply? = when {
    data.firstOrNull() == service + Elm327.POSITIVE -> ClearReply(module, ClearOutcome.Cleared)
    data.size >= 3 && data[0] == NEGATIVE && data[1] == service -> ClearReply(module, ClearOutcome.Rejected, data[2])
    else -> null
}

enum class ClearReason { Conditions, Tool, Unsupported, Pending, Other }

fun clearReason(code: Int?) = when (code) {
    0x22 -> ClearReason.Conditions
    0x33, 0x7E, 0x7F -> ClearReason.Tool
    0x11, 0x12, 0x31 -> ClearReason.Unsupported
    0x78 -> ClearReason.Pending
    else -> ClearReason.Other
}

const val OBD_CLEAR = 0x04
const val UDS_CLEAR = 0x14
private const val NEGATIVE = 0x7F
