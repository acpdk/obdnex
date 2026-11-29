package com.acpdk.obdnex.core

enum class ScanStep { Status, Codes, Modules, Tests, Vehicle }

data class Progress(val step: ScanStep, val fraction: Float)

typealias OnProgress = (Progress) -> Unit

fun OnProgress.within(step: ScanStep, range: ClosedFloatingPointRange<Float>): (Float) -> Unit =
    { part -> this(Progress(step, range.start + (range.endInclusive - range.start) * part.coerceIn(0f, 1f))) }
