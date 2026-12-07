package com.ffanalyzer.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Persistent runtime log so capture problems stay inspectable after the fact. */
@Entity(tableName = "runtime_logs", indices = [Index(value = ["timestamp"])])
data class RuntimeLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "timestamp")
    val timestamp: Long,
    @ColumnInfo(name = "level")
    val level: String,
    @ColumnInfo(name = "tag")
    val tag: String,
    @ColumnInfo(name = "message")
    val message: String
)
