package com.acpdk.obdnex.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [Profile::class, Session::class, Pending::class], version = 2, autoMigrations = [AutoMigration(from = 1, to = 2)])
abstract class HistoryDatabase : RoomDatabase() {
    abstract fun dao(): HistoryDao

    abstract fun outbox(): OutboxDao

    companion object {
        @Volatile
        private var instance: HistoryDatabase? = null

        fun get(context: Context): HistoryDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, HistoryDatabase::class.java, "history").build().also { instance = it }
        }
    }
}
