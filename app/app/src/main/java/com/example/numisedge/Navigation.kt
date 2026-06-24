package com.example.numisedge

import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.example.numisedge.data.db.CoinDao
import com.example.numisedge.data.db.ErrorManifestEntity
import com.example.numisedge.data.db.SavedCoinEntity
import com.example.numisedge.gemma.GemmaAgent
import com.example.numisedge.ui.main.MainScreen
import com.example.numisedge.ui.screens.ScannerScreen
import com.example.numisedge.ui.screens.RarityWarningScreen
import com.example.numisedge.ui.screens.InventoryScreen
import kotlinx.coroutines.launch

@Composable
fun MainNavigation(coinDao: CoinDao) {
  val context = LocalContext.current
  val backStack = rememberNavBackStack(Main)
  val scope = rememberCoroutineScope()

  var scannedObverseBitmap by remember { mutableStateOf<Bitmap?>(null) }
  var scannedReverseBitmap by remember { mutableStateOf<Bitmap?>(null) }
  var errorDetails by remember { mutableStateOf<ErrorManifestEntity?>(null) }

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider =
      entryProvider {
        entry<Main> {
          MainScreen(onItemClick = { navKey -> backStack.add(navKey) }, modifier = Modifier.safeDrawingPadding().padding(16.dp))
        }
        entry<Scanner> {
          // Mutable holder so the lambda captured by ScannerScreen can be updated
          var statusSink: ((String) -> Unit)? = null

          ScannerScreen(
            onCoinDetected = { obverse, reverse, anomalyScore ->
              scannedObverseBitmap = obverse
              scannedReverseBitmap = reverse
              scope.launch {
                val result = GemmaAgent.auditCoinFrame(
                  context = context,
                  obverse = obverse,
                  reverse = reverse,
                  coinDao = coinDao,
                  anomalyScore = anomalyScore,
                  onStatusUpdate = { msg -> statusSink?.invoke(msg) }
                )
                if (result.second.isNotEmpty()) {
                  errorDetails = result.second.first()
                  backStack.add(Warning)
                }
              }
            },
            onStatusUpdate = { sink -> statusSink = sink },
            modifier = Modifier.fillMaxSize()
          )
        }
        entry<Inventory> {
          InventoryScreen(
            coinDao = coinDao,
            onBack = { backStack.removeLastOrNull() }
          )
        }
        entry<Warning> {
          val details = errorDetails ?: ErrorManifestEntity(
            year = 1955,
            mintMark = "P",
            errorType = "Doubled Die Obverse",
            focusArea = "LIBERTY",
            rarityTier = 8,
            auctionRangeMin = 1200.0,
            auctionRangeMax = 12000.0,
            details = "Doubling detected."
          )
          RarityWarningScreen(
            obverseImage = scannedObverseBitmap,
            reverseImage = scannedReverseBitmap,
            errorDetails = details,
            onSaveToCollection = { folder ->
              scope.launch {
                coinDao.saveCoin(
                  SavedCoinEntity(
                    folderName = folder,
                    denomination = "1c",
                    year = details.year,
                    mintMark = details.mintMark,
                    flaggedErrorType = details.errorType,
                    scanImagePath = "",
                    rarityTier = details.rarityTier,
                    estimatedValue = details.auctionRangeMin,
                    dateSaved = System.currentTimeMillis()
                  )
                )
                backStack.removeLastOrNull()
              }
            },
            onBackToScan = { backStack.removeLastOrNull() }
          )
        }
      },
  )
}
