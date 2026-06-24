package com.example.numisedge.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CoinDao {
    @Query("SELECT * FROM coin_catalog WHERE year = :year AND mintMark = :mintMark LIMIT 1")
    suspend fun getCoin(year: Int, mintMark: String): CoinEntity?

    @Query("SELECT * FROM error_manifest WHERE year = :year AND mintMark = :mintMark")
    suspend fun query_error_manifest(year: Int, mintMark: String): List<ErrorManifestEntity>

    @Query("SELECT * FROM coin_catalog WHERE year = :year")
    suspend fun getCoinsByYear(year: Int): List<CoinEntity>

    @Query("SELECT * FROM error_manifest WHERE year = :year")
    suspend fun getErrorsByYear(year: Int): List<ErrorManifestEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCoins(coins: List<CoinEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertErrors(errors: List<ErrorManifestEntity>)

    // Inventory operations
    @Query("SELECT * FROM saved_coins")
    fun getAllSavedCoins(): Flow<List<SavedCoinEntity>>

    @Query("SELECT * FROM saved_coins WHERE folderName = :folderName")
    fun getSavedCoinsFromFolder(folderName: String): Flow<List<SavedCoinEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCoin(coin: SavedCoinEntity): Long

    @Query("SELECT DISTINCT folderName FROM saved_coins")
    fun getFolders(): Flow<List<String>>
}
