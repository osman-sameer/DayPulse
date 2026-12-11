package com.daypulse.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TaskEntity::class,
        TaskSessionEntity::class,
        LabelEntity::class,
        NoteEntity::class,
        FriendEntity::class,
        ChatMessageEntity::class,
        ChatGroupEntity::class,
        GroupMessageEntity::class
    ],
    version = 11,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class DayPulseDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun labelDao(): LabelDao
    abstract fun noteDao(): NoteDao
    abstract fun friendDao(): FriendDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun chatGroupDao(): ChatGroupDao
    abstract fun groupMessageDao(): GroupMessageDao

    companion object {
        @Volatile
        private var INSTANCE: DayPulseDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN taskType TEXT NOT NULL DEFAULT 'COMPLEX'")
                db.execSQL("ALTER TABLE tasks ADD COLUMN label TEXT NOT NULL DEFAULT 'General'")
                db.execSQL("ALTER TABLE tasks ADD COLUMN reminderTimesCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE task_sessions ADD COLUMN accumulatedIdleMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE task_sessions ADD COLUMN lastPausedAtEpochMs INTEGER")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS labels (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        colorIndex INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_labels_name ON labels (name)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS notes (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        contentText TEXT NOT NULL,
                        spansJson TEXT NOT NULL DEFAULT '[]',
                        label TEXT NOT NULL DEFAULT 'General',
                        accentColorIndex INTEGER NOT NULL DEFAULT 0,
                        isPinned INTEGER NOT NULL DEFAULT 0,
                        createdAtEpochMs INTEGER NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS friends (
                        peerId TEXT NOT NULL PRIMARY KEY,
                        handle TEXT NOT NULL,
                        displayName TEXT NOT NULL,
                        status TEXT NOT NULL DEFAULT 'PENDING_OUTGOING',
                        lastTransport TEXT NOT NULL DEFAULT 'OFFLINE',
                        lastHost TEXT,
                        lastPort INTEGER,
                        bluetoothAddress TEXT,
                        lastSeenEpochMs INTEGER NOT NULL,
                        addedAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS chat_messages (
                        id TEXT NOT NULL PRIMARY KEY,
                        peerId TEXT NOT NULL,
                        senderId TEXT NOT NULL,
                        direction TEXT NOT NULL,
                        messageType TEXT NOT NULL DEFAULT 'TEXT',
                        bodyText TEXT NOT NULL,
                        payloadJson TEXT NOT NULL DEFAULT '',
                        deliveryStatus TEXT NOT NULL DEFAULT 'PENDING',
                        actionState TEXT NOT NULL DEFAULT 'NONE',
                        isRead INTEGER NOT NULL DEFAULT 0,
                        createdAtEpochMs INTEGER NOT NULL,
                        FOREIGN KEY(peerId) REFERENCES friends(peerId) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_chat_messages_peerId_createdAtEpochMs ON chat_messages (peerId, createdAtEpochMs)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE friends ADD COLUMN vipStatus TEXT NOT NULL DEFAULT 'NONE'")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE friends ADD COLUMN publicKeyBase64 TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE friends ADD COLUMN wallpaperPresetId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE friends ADD COLUMN wallpaperCustomPath TEXT")
                db.execSQL("ALTER TABLE friends ADD COLUMN peerVipWallpaperSyncEnabled INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS chat_groups (
                        groupId TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        creatorId TEXT NOT NULL,
                        membersJson TEXT NOT NULL DEFAULT '[]',
                        createdAtEpochMs INTEGER NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS group_messages (
                        id TEXT NOT NULL PRIMARY KEY,
                        groupId TEXT NOT NULL,
                        senderId TEXT NOT NULL,
                        senderName TEXT NOT NULL,
                        senderHandle TEXT NOT NULL DEFAULT '',
                        direction TEXT NOT NULL,
                        messageType TEXT NOT NULL DEFAULT 'TEXT',
                        bodyText TEXT NOT NULL,
                        payloadJson TEXT NOT NULL DEFAULT '',
                        pendingRecipientIdsCsv TEXT NOT NULL DEFAULT '',
                        deliveryStatus TEXT NOT NULL DEFAULT 'PENDING',
                        actionState TEXT NOT NULL DEFAULT 'NONE',
                        isRead INTEGER NOT NULL DEFAULT 0,
                        createdAtEpochMs INTEGER NOT NULL,
                        FOREIGN KEY(groupId) REFERENCES chat_groups(groupId) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_group_messages_groupId_createdAtEpochMs ON group_messages (groupId, createdAtEpochMs)"
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN editedAtEpochMs INTEGER")
                db.execSQL("ALTER TABLE group_messages ADD COLUMN editedAtEpochMs INTEGER")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chat_groups ADD COLUMN tripPlanJson TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE friends ADD COLUMN peerShareLastSeen INTEGER NOT NULL DEFAULT 1")
            }
        }

        fun getInstance(context: Context): DayPulseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DayPulseDatabase::class.java,
                    "daypulse.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
