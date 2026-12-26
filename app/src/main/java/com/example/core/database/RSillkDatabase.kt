package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CategoryEntity::class,
        SkillEntity::class,
        SkillFileEntity::class,
        SkillVersionEntity::class,
        GitHubRepositoryEntity::class,
        RepositoryMappingEntity::class,
        SyncOperationEntity::class,
        SyncConflictEntity::class,
        SyncLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class RSillkDatabase : RoomDatabase() {
    abstract fun dao(): RSillkDao

    companion object {
        @Volatile
        private var INSTANCE: RSillkDatabase? = null

        fun getInstance(context: Context): RSillkDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RSillkDatabase::class.java,
                    "rsillk_library.db"
                )
                    .fallbackToDestructiveMigrationOnDowngrade(true)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
