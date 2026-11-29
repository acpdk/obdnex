package com.acpdk.obdnex.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.acpdk.obdnex.core.Sensor
import com.acpdk.obdnex.core.Units

object Display {
    var units by mutableStateOf(Units())
}

val Sensor.shownUnit get() = Display.units.unit(unit)

fun Sensor.shown(value: Float) = Display.units.shown(unit, value)

fun temperature(celsius: Float) = "%.0f %s".format(Display.units.shown("°C", celsius), Display.units.unit("°C"))

fun speed(kmh: Float) = "%.0f %s".format(Display.units.shown("km/h", kmh), Display.units.unit("km/h"))
