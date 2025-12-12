package com.freites.lashesbymonse.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ClientEntity::class, SessionEntity::class],
    version = 3,
    exportSchema = false
)
abstract class LashesDatabase : RoomDatabase() {

    abstract fun clientDao(): ClientDao
    abstract fun sessionDao(): SessionDao

    companion object {
        @Volatile
        private var INSTANCE: LashesDatabase? = null

        fun getInstance(context: Context): LashesDatabase {
            return INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    LashesDatabase::class.java,
                    "lashes_db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

