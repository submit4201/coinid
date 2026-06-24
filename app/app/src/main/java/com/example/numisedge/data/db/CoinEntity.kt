package com.example.numisedge.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "coin_catalog")
data class CoinEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val denomination: String,
    val year: Int,
    val mintMark: String,
    val normalValue: Double,
    val searchKey: String
)
