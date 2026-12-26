package com.findly.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class FindlyTypeConverters {
    @TypeConverter
    fun fromConnectionState(state: ConnectionState): String = state.name

    @TypeConverter
    fun toConnectionState(raw: String): ConnectionState =
        runCatching { ConnectionState.valueOf(raw) }.getOrDefault(ConnectionState.OFFLINE)
}

@Database(
    entities = [
        PairedDeviceEntity::class,
        DiscoveryEventEntity::class,
        LocationRecordEntity::class,
        ConnectionTimelineEntity::class,
        RoomFingerprintEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(FindlyTypeConverters::class)
abstract class FindlyDatabase : RoomDatabase() {
    abstract fun dao(): FindlyDao

    companion object {
        @Volatile
        private var INSTANCE: FindlyDatabase? = null

        fun getInstance(context: Context): FindlyDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FindlyDatabase::class.java,
                    "findly.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
