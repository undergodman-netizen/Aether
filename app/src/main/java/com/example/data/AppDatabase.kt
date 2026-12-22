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
    version = 14,
    exportSchema = true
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

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Deduplicate pre-existing duplicate URIs before enforcing UNIQUE indices.
                db.execSQL(
                    """
                    DELETE FROM videos
                    WHERE id NOT IN (
                        SELECT v1.id
                        FROM videos v1
                        WHERE NOT EXISTS (
                            SELECT 1 FROM videos v2
                            WHERE v2.uri = v1.uri
                              AND (
                                  v2.lastWatchedAt > v1.lastWatchedAt
                                  OR (v2.lastWatchedAt = v1.lastWatchedAt AND v2.id > v1.id)
                              )
                        )
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    DELETE FROM pdfs
                    WHERE id NOT IN (
                        SELECT p1.id
                        FROM pdfs p1
                        WHERE NOT EXISTS (
                            SELECT 1 FROM pdfs p2
                            WHERE p2.uri = p1.uri
                              AND (
                                  p2.lastOpenedAt > p1.lastOpenedAt
                                  OR (p2.lastOpenedAt = p1.lastOpenedAt AND p2.id > p1.id)
                              )
                        )
                    )
                    """.trimIndent()
                )

                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_videos_uri ON videos (uri)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_videos_subject ON videos (subject)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_videos_lastWatchedAt ON videos (lastWatchedAt)")

                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_pdfs_uri ON pdfs (uri)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_pdfs_subject ON pdfs (subject)")

                db.execSQL("CREATE INDEX IF NOT EXISTS index_video_shots_videoUri ON video_shots (videoUri)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_video_notes_videoUri ON video_notes (videoUri)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_chat_messages_videoUri ON ai_chat_messages (videoUri)")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "aether_video_database"
                )
                    .addMigrations(MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
