package com.acpdk.obdnex.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable

private const val BACKUP_VERSION = 1

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Backup(@EncodeDefault val version: Int = BACKUP_VERSION, val profiles: List<Profile>, val sessions: List<Session>)

class History(private val context: Context) {

    private val database = HistoryDatabase.get(context)
    private val dao = database.dao()
    private val preferences = context.getSharedPreferences("history", Context.MODE_PRIVATE)
    private val _active = MutableStateFlow(preferences.getLong(ACTIVE, NONE).takeIf { it != NONE })

    val active = _active.asStateFlow()
    val profiles = dao.profiles()

    @OptIn(ExperimentalCoroutinesApi::class)
    val sessions = _active.flatMapLatest { dao.sessions(it) }

    fun activate(id: Long?) {
        _active.value = id
        preferences.edit { putLong(ACTIVE, id ?: NONE) }
    }

    suspend fun profile(id: Long) = dao.profile(id)

    suspend fun save(profile: Profile): Long = dao.save(profile).takeIf { it > 0 } ?: profile.id

    suspend fun delete(profile: Profile) {
        dao.delete(profile)
        if (_active.value == profile.id) activate(null)
    }

    suspend fun record(analysis: Analysis): Long = dao.insert(analysis.session(_active.value, System.currentTimeMillis()))

    suspend fun keep(id: Long?, live: Analysis.Live): Long {
        if (id == null) return record(live)
        dao.updateLive(id, live.session(null, 0).payload)
        return id
    }

    suspend fun session(id: Long) = dao.session(id)

    suspend fun scanBefore(session: Session) = dao.scanBefore(session.profileId, session.time)

    suspend fun move(session: Session, profileId: Long?) = dao.move(session.id, profileId)

    suspend fun delete(session: Session) = dao.deleteSession(session.id)

    suspend fun connected(vin: String?) {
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

    suspend fun backup() = JSON.encodeToString(Backup.serializer(), Backup(profiles = dao.allProfiles(), sessions = dao.allSessions()))

    suspend fun restore(json: String) {
        val backup = JSON.decodeFromString(Backup.serializer(), json)
        require(backup.version == BACKUP_VERSION)
        backup.sessions.forEach { JSON.decodeFromString(Analysis.serializer(), it.payload) }
        dao.replace(backup.profiles, backup.sessions)
        activate(null)
    }

    suspend fun deleteAll() {
        dao.replace(emptyList(), emptyList())
        database.outbox().clear()
        activate(null)
        context.cacheDir.resolve("reports").deleteRecursively()
    }

    private companion object {
        const val ACTIVE = "active"
        const val NONE = -1L
    }
}
