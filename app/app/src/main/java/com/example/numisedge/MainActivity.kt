package com.example.numisedge

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.example.numisedge.data.db.CoinDatabase
import com.example.numisedge.theme.NumisEdgeTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    enableEdgeToEdge()
    setContent {
      NumisEdgeTheme {
        val coroutineScope = rememberCoroutineScope()
        val database = CoinDatabase.getDatabase(applicationContext, coroutineScope)
        val coinDao = database.coinDao()
        
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          MainNavigation(coinDao)
        }
      }
    }
  }
}
