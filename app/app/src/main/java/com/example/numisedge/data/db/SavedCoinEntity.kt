package com.example.numisedge.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "saved_coins")
data class SavedCoinEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val folderName: String,
    val denomination: String,
    val year: Int,
    val mintMark: String,
    val flaggedErrorType: String?,
    val scanImagePath: String,
    val rarityTier: Int,
    val estimatedValue: Double,
    val dateSaved: Long
)
