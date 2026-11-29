package com.acpdk.obdnex.core

import kotlinx.serialization.Serializable

enum class ModuleRole { Engine, Transmission, Other }

@Serializable
data class Module(val id: String, val role: ModuleRole, val request: String? = null)

fun module(id: String) = Module(
    id,
    when (if (id.length == 3) id else id.takeLast(2)) {
        "7E8", "7E0", "10" -> ModuleRole.Engine
        "7E9", "7E1", "18" -> ModuleRole.Transmission
        else -> ModuleRole.Other
    },
)
