package com.example.numisedge.gemma

import android.content.Context
import com.google.android.play.core.assetpacks.AssetPackManagerFactory
import com.google.android.play.core.assetpacks.AssetPackState
import com.google.android.play.core.assetpacks.AssetPackStateUpdateListener
import com.google.android.play.core.assetpacks.model.AssetPackStatus
import java.io.File

object GemmaModelLoader {
    private const val MODEL_FILENAME = "gemma-4-E2B-it.litertlm"
    private const val ASSET_PACK_NAME = "gemma_weights_pack"

    /**
     * Check if Gemma weights exist in app storage, external files directory, or Play Asset Pack.
     */
    fun isModelAvailable(context: Context): Boolean {
        val localFile = File(context.filesDir, MODEL_FILENAME)
        val externalFile = File(context.getExternalFilesDir(null), MODEL_FILENAME)
        if (localFile.exists() || externalFile.exists()) return true

        val assetPackManager = AssetPackManagerFactory.getInstance(context)
        val packLocation = assetPackManager.getPackLocation(ASSET_PACK_NAME)
        return packLocation != null && packLocation.assetsPath() != null
    }

    /**
     * Get reference to model weights path.
     */
    fun getModelFile(context: Context): File {
        val localFile = File(context.filesDir, MODEL_FILENAME)
        if (localFile.exists()) return localFile

        val externalFile = File(context.getExternalFilesDir(null), MODEL_FILENAME)
        if (externalFile.exists()) return externalFile

        val assetPackManager = AssetPackManagerFactory.getInstance(context)
        val packLocation = assetPackManager.getPackLocation(ASSET_PACK_NAME)
        if (packLocation != null && packLocation.assetsPath() != null) {
            return File(packLocation.assetsPath(), MODEL_FILENAME)
        }

        return localFile
    }

    /**
     * Connects to Google Play services to trigger the official system-level asset delivery download.
     */
    fun triggerModelDownload(context: Context, onProgress: (Float) -> Unit, onComplete: (Boolean) -> Unit) {
        val assetPackManager = AssetPackManagerFactory.getInstance(context)
        
        val listener = object : AssetPackStateUpdateListener {
            override fun onStateUpdate(state: AssetPackState) {
                if (state.name() == ASSET_PACK_NAME) {
                    when (state.status()) {
                        AssetPackStatus.DOWNLOADING -> {
                            val total = state.totalBytesToDownload()
                            val progress = if (total > 0) state.bytesDownloaded().toFloat() / total else 0f
                            onProgress(progress)
                        }
                        AssetPackStatus.COMPLETED -> {
                            assetPackManager.unregisterListener(this)
                            onComplete(true)
                        }
                        AssetPackStatus.FAILED -> {
                            assetPackManager.unregisterListener(this)
                            onComplete(false)
                        }
                        AssetPackStatus.CANCELED -> {
                            assetPackManager.unregisterListener(this)
                            onComplete(false)
                        }
                    }
                }
            }
        }

        assetPackManager.registerListener(listener)
        assetPackManager.fetch(listOf(ASSET_PACK_NAME))
    }
}
