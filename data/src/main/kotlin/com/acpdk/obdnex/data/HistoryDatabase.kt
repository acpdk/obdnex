package com.acpdk.obdnex.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.DeleteTable
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec

@Database(
    entities = [Profile::class, Session::class],
    version = 3,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3, spec = HistoryDatabase.DropOutbox::class)],
)
abstract class HistoryDatabase : RoomDatabase() {
    abstract fun dao(): HistoryDao

    /** Version 3 drops the outbox of the removed report upload. */
    @DeleteTable(tableName = "Pending")
    class DropOutbox : AutoMigrationSpec

    companion object {
        @Volatile
        private var instance: HistoryDatabase? = null

        fun get(context: Context): HistoryDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, HistoryDatabase::class.java, "history").build().also { instance = it }
        }
    }
}
