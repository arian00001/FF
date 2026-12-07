package com.ffanalyzer.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SessionEntity::class,
        ConnectionEntity::class,
        DnsEntity::class,
        BookmarkEntity::class,
        WatchlistEntity::class,
        HttpMetadataEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun connectionDao(): ConnectionDao
    abstract fun dnsDao(): DnsDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun watchlistDao(): WatchlistDao
    abstract fun httpMetadataDao(): HttpMetadataDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE sessions ADD COLUMN notes TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE connections ADD COLUMN capture_event_id TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE connections ADD COLUMN dns_timestamp INTEGER"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_connections_capture_event_id ON connections(capture_event_id)"
                )
                db.execSQL(
                    "ALTER TABLE dns_records ADD COLUMN response_status TEXT NOT NULL DEFAULT 'NOERROR'"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS watchlist_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        item_type TEXT NOT NULL,
                        value TEXT NOT NULL,
                        label TEXT NOT NULL DEFAULT '',
                        created_at INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_watchlist_items_item_type_value ON watchlist_items(item_type, value)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS http_metadata (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        session_id TEXT NOT NULL,
                        destination_ip TEXT NOT NULL,
                        destination_port INTEGER NOT NULL,
                        method TEXT NOT NULL,
                        url TEXT NOT NULL,
                        path TEXT NOT NULL,
                        status_code INTEGER,
                        content_type TEXT,
                        request_timestamp INTEGER NOT NULL,
                        response_timestamp INTEGER,
                        FOREIGN KEY(session_id) REFERENCES sessions(session_id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_http_metadata_session_id ON http_metadata(session_id)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_http_metadata_request_timestamp ON http_metadata(request_timestamp)"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ff_network_analyzer.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
