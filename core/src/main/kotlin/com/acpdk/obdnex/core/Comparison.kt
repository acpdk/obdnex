package com.acpdk.obdnex.core

data class MonitorChange(val monitor: Monitor, val before: Boolean?, val after: Boolean?)

data class Comparison(val added: List<String>, val cleared: List<String>, val kept: List<String>, val monitors: List<MonitorChange>)

fun compare(before: List<TroubleCode>, beforeStatus: EngineStatus?, after: List<TroubleCode>, afterStatus: EngineStatus?): Comparison {
    val old = before.map { it.code }.toSet()
    val new = after.map { it.code }.toSet()
    val oldMonitors = beforeStatus?.monitors.orEmpty().associate { it.monitor to it.complete }
    val newMonitors = afterStatus?.monitors.orEmpty().associate { it.monitor to it.complete }
    val monitors = (oldMonitors.keys + newMonitors.keys)
        .map { MonitorChange(it, oldMonitors[it], newMonitors[it]) }
        .filter { it.before != it.after }
    return Comparison((new - old).sorted(), (old - new).sorted(), (new intersect old).sorted(), monitors)
}
