package com.example.numisedge.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [CoinEntity::class, ErrorManifestEntity::class, SavedCoinEntity::class],
    version = 2,
    exportSchema = false
)
abstract class CoinDatabase : RoomDatabase() {
    abstract fun coinDao(): CoinDao

    companion object {
        @Volatile
        private var INSTANCE: CoinDatabase? = null

        fun getDatabase(context: Context, scope: CoroutineScope): CoinDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    CoinDatabase::class.java,
                    "coin_database"
                )
                .createFromAsset("database/coin_database.db")
                .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                .fallbackToDestructiveMigration()
                .addCallback(CoinDatabaseCallback(scope))
                .build()
                INSTANCE = instance
                instance
            }
        }
    }

    private class CoinDatabaseCallback(
        private val scope: CoroutineScope
    ) : RoomDatabase.Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            INSTANCE?.let { database ->
                scope.launch(Dispatchers.IO) {
                    populateDatabase(database.coinDao())
                }
            }
        }

        suspend fun populateDatabase(coinDao: CoinDao) {
            // Seed standard catalog
            coinDao.insertCoins(
                listOf(
                    CoinEntity(denomination = "1c", year = 1955, mintMark = "P", normalValue = 0.05, searchKey = "1955-P-1c"),
                    CoinEntity(denomination = "1c", year = 1972, mintMark = "P", normalValue = 0.02, searchKey = "1972-P-1c"),
                    CoinEntity(denomination = "1c", year = 1909, mintMark = "S", normalValue = 100.0, searchKey = "1909-S-1c")
                )
            )

            // Seed famous mint errors
            coinDao.insertErrors(
                listOf(
                    ErrorManifestEntity(
                        year = 1955,
                        mintMark = "P",
                        errorType = "Doubled Die Obverse (DDO)",
                        focusArea = "Date & LIBERTY",
                        rarityTier = 8,
                        auctionRangeMin = 1200.0,
                        auctionRangeMax = 15000.0,
                        details = "Major doubling visible to the naked eye on the date and letters 'LIBERTY' and 'IN GOD WE TRUST'.",
                        relevantErrors = "Doubled Die Obverse (DDO)\nBIE Die Break Error\n1955 Horizontally Misaligned Die",
                        funFacts = "In 1955, a mint employee failed to notice a misaligned hub die, resulting in roughly 20,000 double-struck pennies entering circulation.\nThese coins were mixed into cigarette vending machine penny tubes, distributing them rapidly before the mint could recall them."
                    ),
                    ErrorManifestEntity(
                        year = 1972,
                        mintMark = "P",
                        errorType = "Doubled Die Obverse (DDO)",
                        focusArea = "LIBERTY, Date, TRUST",
                        rarityTier = 5,
                        auctionRangeMin = 150.0,
                        auctionRangeMax = 1200.0,
                        details = "Strong doubling on obverse lettering, particularly visible on LIBERTY and the date.",
                        relevantErrors = "Doubled Die Obverse (DDO) - Die 1 through 9\nDouble Denomination 1972 Penny struck on Dime",
                        funFacts = "There are at least 9 different doubled die obverse dies known for 1972, but 'Die 1' is the rarest and most prominent.\nMany collectors inspect 1972 cents due to the widespread publicity of these varieties."
                    )
                )
            )
        }
    }
}
