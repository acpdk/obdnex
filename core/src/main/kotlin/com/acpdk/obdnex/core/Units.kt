package com.acpdk.obdnex.core

import kotlinx.serialization.Serializable

enum class Temperature { Celsius, Fahrenheit }

enum class Distance { Kilometres, Miles }

enum class Pressure { Kilopascals, Bar, Psi }

enum class Economy { LitresPer100, KilometresPerLitre, MpgUs, MpgUk }

class Conversion(val unit: String, val apply: (Float) -> Float)

@Serializable
data class Units(
    val temperature: Temperature = Temperature.Celsius,
    val distance: Distance = Distance.Kilometres,
    val pressure: Pressure = Pressure.Kilopascals,
    val economy: Economy = Economy.LitresPer100,
) {
    fun conversion(unit: String): Conversion? = when (unit) {
        "°C" -> if (temperature == Temperature.Fahrenheit) Conversion("°F") { it * FAHRENHEIT + FREEZING } else null
        "km/h" -> if (distance == Distance.Miles) Conversion("mph") { it * MILE } else null
        "km" -> if (distance == Distance.Miles) Conversion("mi") { it * MILE } else null
        "kPa" -> when (pressure) {
            Pressure.Kilopascals -> null
            Pressure.Bar -> Conversion("bar") { it / KPA_PER_BAR }
            Pressure.Psi -> Conversion("psi") { it * PSI }
        }
        "L/100 km" -> when (economy) {
            Economy.LitresPer100 -> null
            Economy.KilometresPerLitre -> Conversion("km/L") { HUNDRED / it }
            Economy.MpgUs -> Conversion("mpg") { MPG_US / it }
            Economy.MpgUk -> Conversion("mpg") { MPG_UK / it }
        }
        else -> null
    }

    fun shown(unit: String, value: Float) = conversion(unit)?.apply?.invoke(value) ?: value

    fun unit(unit: String) = conversion(unit)?.unit ?: unit

    companion object {
        fun forCountry(country: String) = when (country.uppercase()) {
            "US", "PR", "LR", "MM" -> Units(Temperature.Fahrenheit, Distance.Miles, Pressure.Psi, Economy.MpgUs)
            "GB" -> Units(Temperature.Celsius, Distance.Miles, Pressure.Psi, Economy.MpgUk)
            else -> Units()
        }
    }
}

private const val FAHRENHEIT = 1.8f
private const val FREEZING = 32f
private const val MILE = 0.621371f
private const val KPA_PER_BAR = 100f
private const val PSI = 0.145038f
private const val HUNDRED = 100f
private const val MPG_US = 235.215f
private const val MPG_UK = 282.481f
