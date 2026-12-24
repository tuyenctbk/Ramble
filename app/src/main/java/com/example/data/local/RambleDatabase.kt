package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [RambleNoteEntity::class],
    version = 5,
    exportSchema = false
)
abstract class RambleDatabase : RoomDatabase() {
    abstract fun rambleNoteDao(): RambleNoteDao

    companion object {
        @Volatile
        private var INSTANCE: RambleDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ramble_notes ADD COLUMN tagsJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE ramble_notes ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE ramble_notes ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ramble_notes ADD COLUMN photoFilePath TEXT")
                db.execSQL("ALTER TABLE ramble_notes ADD COLUMN taskMetaJson TEXT NOT NULL DEFAULT '{}'")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ramble_notes ADD COLUMN bookmarksJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE ramble_notes ADD COLUMN deletedAt INTEGER")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ramble_notes ADD COLUMN notebookId TEXT")
            }
        }

        fun getInstance(context: Context): RambleDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RambleDatabase::class.java,
                    "ramble_notes.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
