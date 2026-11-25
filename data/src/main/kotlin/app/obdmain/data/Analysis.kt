package app.obdmain.data

import app.obdmain.core.DriveTestResult
import app.obdmain.core.FreezeFrame
import app.obdmain.core.FullScan
import app.obdmain.core.LiveRecording
import app.obdmain.core.QuickScan
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
sealed interface Analysis {
    @Serializable
    @SerialName("quick")
    data class Quick(val scan: QuickScan) : Analysis

    @Serializable
    @SerialName("full")
    data class Full(val scan: FullScan) : Analysis

    @Serializable
    @SerialName("freeze")
    data class Freeze(val frames: List<FreezeFrame>) : Analysis

    @Serializable
    @SerialName("live")
    data class Live(val recording: LiveRecording) : Analysis

    @Serializable
    @SerialName("drive")
    data class Drive(val result: DriveTestResult) : Analysis
}

val JSON = Json { ignoreUnknownKeys = true }

fun Analysis.session(profileId: Long?, time: Long) = Session(
    profileId = profileId,
    time = time,
    kind = when (this) {
        is Analysis.Quick -> Kind.QuickScan
        is Analysis.Full -> Kind.FullScan
        is Analysis.Freeze -> Kind.FreezeFrame
        is Analysis.Live -> Kind.Live
        is Analysis.Drive -> Kind.DriveTest
    },
    verdict = when (this) {
        is Analysis.Quick -> scan.verdict
        is Analysis.Full -> scan.verdict
        is Analysis.Drive -> result.verdict
        else -> null
    },
    codes = when (this) {
        is Analysis.Quick -> scan.codes.size
        is Analysis.Full -> scan.codes.size
        is Analysis.Freeze -> frames.size
        is Analysis.Live -> null
        is Analysis.Drive -> null
    },
    payload = JSON.encodeToString(Analysis.serializer(), stored()),
)

private fun Analysis.stored() = when (this) {
    is Analysis.Live -> Analysis.Live(recording.compact())
    is Analysis.Drive -> Analysis.Drive(result.copy(recording = result.recording.compact()))
    else -> this
}

val Session.analysis get() = runCatching { JSON.decodeFromString(Analysis.serializer(), payload) }.getOrNull()
