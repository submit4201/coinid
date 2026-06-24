package com.example.numisedge.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "error_manifest")
data class ErrorManifestEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val year: Int,
    val mintMark: String,
    val errorType: String,
    val focusArea: String,
    val rarityTier: Int,
    val auctionRangeMin: Double,
    val auctionRangeMax: Double,
    val details: String,
    val relevantErrors: String = "",
    val funFacts: String = ""
)
