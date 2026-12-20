package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        VideoEntity::class,
        PdfEntity::class,
        PdfAnnotationEntity::class,
        VideoShotEntity::class,
        VideoNoteEntity::class,
        SubjectMetaEntity::class,
        AiChatMessageEntity::class
    ],
    version = 13,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun videoDao(): VideoDao
    abstract fun pdfDao(): PdfDao
    abstract fun pdfAnnotationDao(): PdfAnnotationDao
    abstract fun videoShotDao(): VideoShotDao
    abstract fun videoNoteDao(): VideoNoteDao
    abstract fun subjectMetaDao(): SubjectMetaDao
    abstract fun aiChatMessageDao(): AiChatMessageDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE videos ADD COLUMN duration INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE videos ADD COLUMN lastPlayedPosition INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE videos ADD COLUMN lastWatchedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE videos ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE videos ADD COLUMN isCompleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE videos ADD COLUMN linkedPdfUri TEXT")

                db.execSQL("ALTER TABLE pdfs ADD COLUMN lastPageIndex INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE pdfs ADD COLUMN lastOpenedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE pdfs ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE video_shots ADD COLUMN strokesJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE video_notes ADD COLUMN source TEXT NOT NULL DEFAULT 'USER'")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS subject_meta (
                        subject TEXT NOT NULL PRIMARY KEY,
                        isWeakSubject INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS ai_chat_messages (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        videoUri TEXT NOT NULL,
                        timestampMs INTEGER NOT NULL DEFAULT 0,
                        role TEXT NOT NULL,
                        content TEXT NOT NULL,
                        attachedImagePath TEXT,
                        createdAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE pdfs ADD COLUMN lastScrollOffsetFraction REAL NOT NULL DEFAULT 0")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "aether_video_database"
                )
                    .addMigrations(MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
