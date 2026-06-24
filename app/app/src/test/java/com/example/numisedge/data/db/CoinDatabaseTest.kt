package com.example.numisedge.data.db

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import kotlinx.coroutines.flow.flowOf

class CoinDatabaseTest {

    private lateinit var mockDao: CoinDao

    @Before
    fun setUp() {
        mockDao = mock(CoinDao::class.java)
    }

    @Test
    fun testQueryCoinCatalog() = runBlocking {
        val expectedCoin = CoinEntity(
            id = 1,
            denomination = "1c",
            year = 1955,
            mintMark = "P",
            normalValue = 0.05,
            searchKey = "1955-P-1c"
        )
        `when`(mockDao.getCoin(1955, "P")).thenReturn(expectedCoin)

        val result = mockDao.getCoin(1955, "P")
        assertNotNull(result)
        assertEquals("1c", result?.denomination)
        assertEquals(1955, result?.year)
    }

    @Test
    fun testQueryErrorManifest() = runBlocking {
        val expectedError = ErrorManifestEntity(
            id = 1,
            year = 1955,
            mintMark = "P",
            errorType = "Doubled Die Obverse",
            focusArea = "Date",
            rarityTier = 8,
            auctionRangeMin = 1200.0,
            auctionRangeMax = 15000.0,
            details = "Doubling detected"
        )
        `when`(mockDao.query_error_manifest(1955, "P")).thenReturn(listOf(expectedError))

        val results = mockDao.query_error_manifest(1955, "P")
        assertEquals(1, results.size)
        assertEquals("Doubled Die Obverse", results[0].errorType)
    }

    @Test
    fun testSavedCoinsInventory() = runBlocking {
        val savedCoin = SavedCoinEntity(
            id = 1,
            folderName = "Unverified Errors",
            denomination = "1c",
            year = 1955,
            mintMark = "P",
            flaggedErrorType = "DDO",
            scanImagePath = "/path",
            rarityTier = 8,
            estimatedValue = 1200.0,
            dateSaved = System.currentTimeMillis()
        )
        `when`(mockDao.getAllSavedCoins()).thenReturn(flowOf(listOf(savedCoin)))

        val list = mockDao.getAllSavedCoins().first()
        assertEquals(1, list.size)
        assertEquals("Unverified Errors", list[0].folderName)
    }
}
