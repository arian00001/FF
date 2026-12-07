package com.ffanalyzer.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "watchlist_items",
    indices = [
        Index(value = ["item_type", "value"], unique = true)
    ]
)
data class WatchlistEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "item_type")
    val itemType: String, // "DOMAIN" or "IP"
    @ColumnInfo(name = "value")
    val value: String,
    @ColumnInfo(name = "label")
    val label: String = "",
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
)
