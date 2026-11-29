package com.acpdk.obdnex.core

enum class FuelType { Petrol, Methanol, Ethanol, Diesel, Lpg, Cng, Propane, Electric, Hybrid, Other }

fun fuelType(code: Int) = when (code) {
    0 -> null
    1 -> FuelType.Petrol
    2 -> FuelType.Methanol
    3 -> FuelType.Ethanol
    4 -> FuelType.Diesel
    5 -> FuelType.Lpg
    6 -> FuelType.Cng
    7 -> FuelType.Propane
    8 -> FuelType.Electric
    in 0x11..0x16 -> FuelType.Hybrid
    else -> FuelType.Other
}
