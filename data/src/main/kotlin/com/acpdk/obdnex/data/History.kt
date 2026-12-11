package com.acpdk.obdnex.data

import android.content.Context
import androidx.core.content.edit
import com.acpdk.obdnex.core.Baseline
import com.acpdk.obdnex.core.LiveRecording
import com.acpdk.obdnex.core.learn
import com.acpdk.obdnex.core.readRecording
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.withContext
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

private const val BACKUP_VERSION = 1
private val BASELINES = MapSerializer(String.serializer(), Baseline.serializer())

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Backup(@EncodeDefault val version: Int = BACKUP_VERSION, val profiles: List<Profile>, val sessions: List<Session>)

class History(private val context: Context) {

    private val database = HistoryDatabase.get(context)
    private val dao = database.dao()
    private val preferences = context.getSharedPreferences("history", Context.MODE_PRIVATE)
    private val _active = MutableStateFlow(preferences.getLong(ACTIVE, NONE).takeIf { it != NONE })

    /** Recordings are kept as files next to the database, too large for a row. */
    val recordings = File(context.filesDir, "recordings")

    /** What each vehicle usually reads, one file per profile, rewritten whole as it is small. */
    private val learned = File(context.filesDir, "learned")
    private val _learning = MutableStateFlow(0)

    /** Bumps whenever what was learned changes, so open screens read it again. */
    val learning = _learning.asStateFlow()

    /** The VIN the connected car gave, kept for a new profile made while connected. */
    var vin: String? = null
        private set

    val active = _active.asStateFlow()
    val profiles = dao.profiles()

    @OptIn(ExperimentalCoroutinesApi::class)
    val sessions = _active.flatMapLatest { dao.sessions(it) }

    /** The active vehicle's recordings and saved live sessions, newest first. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val recorded = _active.flatMapLatest { dao.recorded(it) }

    fun activate(id: Long?) {
        _active.value = id
        preferences.edit { putLong(ACTIVE, id ?: NONE) }
    }

    suspend fun profile(id: Long) = dao.profile(id)

    suspend fun profileWithVin(vin: String) = dao.profileWithVin(vin)

    suspend fun save(profile: Profile): Long = dao.save(profile).takeIf { it > 0 } ?: profile.id

    suspend fun delete(profile: Profile) {
        dao.delete(profile)
        if (_active.value == profile.id) activate(null)
        forget(profile.id)
    }

    suspend fun baselines(profileId: Long): Map<String, Baseline> = withContext(Dispatchers.IO) {
        File(learned, "$profileId.json").takeIf { it.isFile }
            ?.let { file -> runCatching { JSON.decodeFromString(BASELINES, file.readText()) }.getOrNull() }
            .orEmpty()
    }

    /** Adds what a drive taught about a vehicle. [counted] are the sensors this drive was already counted for. */
    suspend fun learn(profileId: Long, new: Map<String, Baseline>, counted: Set<String>) {
        if (new.isEmpty()) return
        val kept = baselines(profileId).learn(new, counted)
        withContext(Dispatchers.IO) {
            learned.mkdirs()
            val file = File(learned, "$profileId.json")
            val next = File(learned, "$profileId.json.new")
            next.writeText(JSON.encodeToString(BASELINES, kept))
            if (!next.renameTo(file)) {
                file.delete()
                next.renameTo(file)
            }
        }
        _learning.value++
    }

    suspend fun forget(profileId: Long) {
        withContext(Dispatchers.IO) { File(learned, "$profileId.json").delete() }
        _learning.value++
    }

    suspend fun record(analysis: Analysis): Long =
        dao.insert(withContext(Dispatchers.Default) { analysis.session(_active.value, System.currentTimeMillis()) })

    suspend fun keep(id: Long?, live: Analysis.Live): Long {
        if (id == null) return record(live)
        dao.updateLive(id, withContext(Dispatchers.Default) { live.session(null, 0).payload })
        return id
    }

    suspend fun session(id: Long) = dao.session(id)

    suspend fun scanBefore(session: Session) = dao.scanBefore(session.profileId, session.time)

    suspend fun move(session: Session, profileId: Long?) = dao.move(session.id, profileId)

    suspend fun delete(session: Session) {
        dao.deleteSession(session.id)
        session.analysis.let { it as? Analysis.Live }?.file?.let(::recording)?.let { withContext(Dispatchers.IO) { it.delete() } }
    }

    /** The whole recording when its file is still there, else the shortened copy kept in the database. */
    suspend fun full(live: Analysis.Live): LiveRecording = live.file
        ?.let(::recording)
        ?.let { file -> withContext(Dispatchers.IO) { file.takeIf { it.isFile }?.readText()?.let(::readRecording) } }
        ?: live.recording

    /** Deletes recording files no session points to any more, after a vehicle was deleted or a backup restored. */
    suspend fun prune() {
        val payloads = dao.recordingPayloads()
        val kept = withContext(Dispatchers.Default) {
            payloads.mapNotNullTo(mutableSetOf()) { payload ->
                runCatching { JSON.decodeFromString(Analysis.serializer(), payload) }.getOrNull().let { it as? Analysis.Live }?.file
            }
        }
        val recent = System.currentTimeMillis() - RECENT
        withContext(Dispatchers.IO) { recordings.listFiles()?.filter { it.name !in kept && it.lastModified() < recent }?.forEach { it.delete() } }
    }

    suspend fun connected(vin: String?) {
        this.vin = vin
        if (vin == null) return
        val owner = dao.profileWithVin(vin)
        val current = _active.value?.let { dao.profile(it) }
        when {
            owner != null -> activate(owner.id)
            current != null && current.vin == null -> dao.save(current.copy(vin = vin))
            current != null -> activate(null)
        }
    }

    suspend fun identify(vin: String, make: String?, model: String?, year: Int?) {
        val profile = dao.profileWithVin(vin) ?: return
        dao.save(
            profile.copy(
                make = profile.make.ifBlank { make.orEmpty() },
                model = profile.model.ifBlank { model.orEmpty() },
                year = profile.year ?: year,
            ),
        )
    }

    suspend fun backup(): String {
        val backup = Backup(profiles = dao.allProfiles(), sessions = dao.allSessions())
        return withContext(Dispatchers.Default) { JSON.encodeToString(Backup.serializer(), backup) }
    }

    suspend fun restore(json: String) {
        val backup = withContext(Dispatchers.Default) {
            JSON.decodeFromString(Backup.serializer(), json).also { backup ->
                require(backup.version == BACKUP_VERSION)
                backup.sessions.forEach { session ->
                    val file = (JSON.decodeFromString(Analysis.serializer(), session.payload) as? Analysis.Live)?.file
                    require(file == null || RECORDING_NAME.matches(file)) { "Not a recording name: $file" }
                }
            }
        }
        dao.replace(backup.profiles, backup.sessions)
        activate(null)
    }

    suspend fun deleteAll() {
        dao.replace(emptyList(), emptyList())
        database.outbox().clear()
        activate(null)
        context.cacheDir.resolve("reports").deleteRecursively()
        withContext(Dispatchers.IO) {
            recordings.deleteRecursively()
            learned.deleteRecursively()
        }
        _learning.value++
    }

    /** The file of a recording, or null when [name] is not one the recorder makes: a backup cannot point outside [recordings]. */
    private fun recording(name: String) = name.takeIf { RECORDING_NAME.matches(it) }?.let { File(recordings, it) }

    private companion object {
        val RECORDING_NAME = Regex("[0-9]{1,19}\\.csv")
        const val ACTIVE = "active"
        const val NONE = -1L
        const val RECENT = 10 * 60 * 1000L
    }
}
