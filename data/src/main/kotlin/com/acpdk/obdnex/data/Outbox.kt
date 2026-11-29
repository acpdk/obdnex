package com.acpdk.obdnex.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity
data class Pending(@PrimaryKey val id: String, val created: Long, val report: String)

@Dao
interface OutboxDao {

    @Insert
    suspend fun add(pending: Pending)

    @Query("SELECT * FROM Pending ORDER BY created LIMIT :limit")
    suspend fun oldest(limit: Int): List<Pending>

    @Query("DELETE FROM Pending WHERE id IN (:ids)")
    suspend fun remove(ids: List<String>)

    @Query("SELECT count(*) FROM Pending")
    fun count(): Flow<Int>

    @Query("DELETE FROM Pending")
    suspend fun clear()
}
