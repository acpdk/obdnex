package com.acpdk.obdnex.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {

    @Query("SELECT * FROM Profile ORDER BY name COLLATE NOCASE")
    fun profiles(): Flow<List<Profile>>

    @Query("SELECT * FROM Profile WHERE id = :id")
    suspend fun profile(id: Long): Profile?

    @Query("SELECT * FROM Profile WHERE vin = :vin LIMIT 1")
    suspend fun profileWithVin(vin: String): Profile?

    @Upsert
    suspend fun save(profile: Profile): Long

    @Delete
    suspend fun delete(profile: Profile)

    @Query("SELECT id, profileId, time, kind, verdict, codes, '' AS payload FROM Session WHERE profileId IS :profileId ORDER BY time DESC")
    fun sessions(profileId: Long?): Flow<List<Session>>

    @Query("SELECT id, profileId, time, kind, verdict, codes, '' AS payload FROM Session WHERE profileId IS :profileId AND kind IN ('Recording', 'Live') ORDER BY time DESC")
    fun recorded(profileId: Long?): Flow<List<Session>>

    @Query("SELECT * FROM Session WHERE id = :id")
    suspend fun session(id: Long): Session?

    @Query("SELECT * FROM Session WHERE profileId IS :profileId AND kind IN ('QuickScan', 'FullScan') AND time < :time ORDER BY time DESC LIMIT 1")
    suspend fun scanBefore(profileId: Long?, time: Long): Session?

    @Insert
    suspend fun insert(session: Session): Long

    @Query("UPDATE Session SET payload = :payload WHERE id = :id AND kind IN ('Live', 'Recording')")
    suspend fun updateLive(id: Long, payload: String): Int

    @Query("SELECT payload FROM Session WHERE kind = 'Recording'")
    suspend fun recordingPayloads(): List<String>

    @Query("UPDATE Session SET profileId = :profileId WHERE id = :id")
    suspend fun move(id: Long, profileId: Long?)

    @Query("DELETE FROM Session WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("SELECT * FROM Profile")
    suspend fun allProfiles(): List<Profile>

    @Query("SELECT * FROM Session")
    suspend fun allSessions(): List<Session>

    @Query("DELETE FROM Profile")
    suspend fun deleteProfiles()

    @Query("DELETE FROM Session")
    suspend fun deleteSessions()

    @Insert
    suspend fun insertProfiles(profiles: List<Profile>)

    @Insert
    suspend fun insertSessions(sessions: List<Session>)

    @Transaction
    suspend fun replace(profiles: List<Profile>, sessions: List<Session>) {
        deleteSessions()
        deleteProfiles()
        insertProfiles(profiles)
        insertSessions(sessions)
    }
}
