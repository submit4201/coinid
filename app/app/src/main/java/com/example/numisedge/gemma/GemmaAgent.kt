package com.example.numisedge.gemma

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.numisedge.data.db.CoinDao
import com.example.numisedge.data.db.ErrorManifestEntity
import com.example.numisedge.llm.LiteRtHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object GemmaAgent {

    private const val TAG = "GemmaAgent"

    data class NumismaticScanResponse(
        val country: String,
        val year: Int,
        val mintmark: String,
        val anomaly_score: Float
    )

    // ─────────────────────────────────────────────────────────────
    // Data class for the second (enrichment) call response
    // ─────────────────────────────────────────────────────────────
    @kotlinx.serialization.Serializable
    private data class EnrichmentResult(
        val details: String = "",
        val relevantErrors: List<String> = emptyList(),
        val funFacts: List<String> = emptyList()
    ) {
        companion object {
            private val json = kotlinx.serialization.json.Json {
                ignoreUnknownKeys = true
                coerceInputValues = true
                isLenient = true
            }

            fun fromJson(raw: String): EnrichmentResult? {
                // Strip markdown, find balanced braces
                val stripped = raw.replace(Regex("```json\\s*", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("```\\s*"), "").trim()
                val start = stripped.indexOf('{')
                if (start == -1) return null
                var depth = 0
                for (i in start until stripped.length) {
                    when (stripped[i]) {
                        '{' -> depth++
                        '}' -> { depth--; if (depth == 0) {
                            return try { json.decodeFromString(stripped.substring(start, i + 1)) }
                            catch (e: Exception) { null }
                        }}
                    }
                }
                return null
            }
        }
    }

    private fun saveBitmapToCache(context: Context, bitmap: Bitmap, filename: String): java.io.File {
        val file = java.io.File(context.cacheDir, filename)
        try {
            java.io.FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save temp bitmap: $filename", e)
        }
        return file
    }

    // ─────────────────────────────────────────────────────────────
    // Public entry point
    // ─────────────────────────────────────────────────────────────
    suspend fun auditCoinFrame(
        context: Context,
        obverse: Bitmap,
        reverse: Bitmap,
        coinDao: CoinDao,
        anomalyScore: Float,
        onStatusUpdate: (String) -> Unit
    ): Pair<NumismaticScanResponse, List<ErrorManifestEntity>> = withContext(Dispatchers.IO) {
        Log.i(TAG, "auditCoinFrame started — LLM will auto-identify coin, Anomaly: $anomalyScore")
        onStatusUpdate("Locating LiteRT-LM model weights...")

        val modelFile = GemmaModelLoader.getModelFile(context)
        if (!modelFile.exists() || modelFile.length() < 1000000L) {
            Log.w(TAG, "Weights not found or placeholder. Running simulation...")
            onStatusUpdate("Weights not found or placeholder. Running simulation...")
            val scanResult = NumismaticScanResponse("USA", 0, "P", anomalyScore)
            val entity = ErrorManifestEntity(
                year = 0, mintMark = "P",
                errorType = "Standard Specimen", focusArea = "Whole Coin Verification",
                rarityTier = 1, auctionRangeMin = 0.05, auctionRangeMax = 0.05,
                details = "Model weights not found. Install the .litertlm model file to enable on-device AI.",
                relevantErrors = "No relevant errors cataloged",
                funFacts = "Model weights required for full analysis."
            )
            return@withContext Pair(scanResult, listOf(entity))
        }

        Log.i(TAG, "Loading model weights from: ${modelFile.absolutePath}")
        onStatusUpdate("Initializing LiteRT-LM engine (Forced GPU)...")
        try {
            LiteRtHelper.initialize(context, modelFile.absolutePath, useGpu = true)
        } catch (e: Exception) {
            Log.e(TAG, "Forced GPU initialization failed", e)
            onStatusUpdate("GPU initialization failed: ${e.localizedMessage}")
            val scanResult = NumismaticScanResponse("USA", 0, "?", anomalyScore)
            val entity = ErrorManifestEntity(
                year = 0, mintMark = "?",
                errorType = "GPU Init Failure", focusArea = "N/A",
                rarityTier = 1, auctionRangeMin = 0.0, auctionRangeMax = 0.0,
                details = "LiteRT-LM engine failed to initialize on the GPU: ${e.localizedMessage}. GPU acceleration is required for on-device inference.",
                relevantErrors = "N/A", funFacts = "N/A"
            )
            return@withContext Pair(scanResult, listOf(entity))
        }

        // ─────────────────────────────────────────────────────────
        // CALL 1 — Identification
        // Focused short prompt: CV tools + coin identity fields only
        // ─────────────────────────────────────────────────────────
        onStatusUpdate("Step 1 of 2 — Identifying coin...")

        val identifyPrompt = """
Inspect the attached images of the coin (Image 1 is the front/obverse showing the year and mintmark, Image 2 is the back/reverse).
Identify the coin's:
1. Calendar year it was minted (4-digit number)
2. Mintmark (e.g. "D", "S", or "P" if there is no mintmark letter).
3. Denomination (e.g. "1c", "5c", "10c", "25c").

Output ONLY a single JSON object in this format:
{"year": 2021, "mintMark": "P", "denomination": "1c"}
        """.trimIndent()

        val imagePaths = mutableListOf<String>()
        var obverseFile: java.io.File? = null
        var reverseFile: java.io.File? = null

        val identifyRaw = try {
            obverseFile = saveBitmapToCache(context, obverse, "obverse_temp.jpg")
            reverseFile = saveBitmapToCache(context, reverse, "reverse_temp.jpg")
            if (obverseFile.exists()) imagePaths.add(obverseFile.absolutePath)
            if (reverseFile.exists()) imagePaths.add(reverseFile.absolutePath)

            LiteRtHelper.query(
                context = context,
                prompt = identifyPrompt,
                tools = emptyList(),
                imagePaths = imagePaths
            )
        } finally {
            try {
                obverseFile?.delete()
                reverseFile?.delete()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete temporary files", e)
            }
        }

        Log.i(TAG, "Call 1 (identify) raw: $identifyRaw")

        // Parse identification — use a lenient partial parse (only needs core fields)
        val identified = GemmaAuditResult.fromJson(identifyRaw) ?: run {
            Log.e(TAG, "Call 1 parse failed. Raw: $identifyRaw")
            GemmaAuditResult(year = 0, mintMark = "?", errorType = "Parse Error",
                details = "Identification failed. Raw: $identifyRaw")
        }

        val coinYear     = identified.year.takeIf { it in 1700..2100 } ?: 1955
        val coinMint     = identified.mintMark.ifBlank { "P" }
        val coinDenom    = identified.denomination.ifBlank { "1c" }

        // Query catalog and manifest info directly from the database in Kotlin
        val catalogInfo = coinDao.getCoin(coinYear, coinMint)
        val errorManifest = coinDao.query_error_manifest(coinYear, coinMint)

        val coinError = if (errorManifest.isNotEmpty()) errorManifest.first().errorType else "Standard Specimen"
        val coinFocus = if (errorManifest.isNotEmpty()) errorManifest.first().focusArea else "Whole Coin Verification"
        val coinRarity = if (errorManifest.isNotEmpty()) errorManifest.first().rarityTier else 1
        val coinMin = if (errorManifest.isNotEmpty()) errorManifest.first().auctionRangeMin else (catalogInfo?.normalValue ?: 0.05)
        val coinMax = if (errorManifest.isNotEmpty()) errorManifest.first().auctionRangeMax else (catalogInfo?.normalValue ?: 0.05)

        Log.i(TAG, "Identified via database lookup: $coinYear-$coinMint $coinDenom — $coinError")

        // ─────────────────────────────────────────────────────────
        // CALL 2 — Enrichment
        // Given the confirmed identity, generate rich narrative content.
        // No image tools needed — pure numismatic knowledge generation.
        // ─────────────────────────────────────────────────────────
        onStatusUpdate("Step 2 of 2 — Generating variety analysis & historical facts...")

        val enrichPrompt = """
You are a numismatist. The scanned coin has been identified as:
  Year: $coinYear | Mintmark: $coinMint | Denomination: $coinDenom
  Classification: $coinError | Rarity tier: $coinRarity/10

Generate rich collector content for this exact coin. Output ONLY this JSON:
{"details":"2-3 sentence expert description of this specific coin, its condition indicators, and what makes it interesting or common","relevantErrors":["name a real error variety collectors check for $coinYear-$coinMint $coinDenom","second real variety","third variety if applicable"],"funFacts":["one genuine historical or numismatic fact about $coinYear $coinDenom","second interesting fact"]}
        """.trimIndent()

        // No tools needed for enrichment — it's pure knowledge generation
        val enrichRaw = LiteRtHelper.query(context, enrichPrompt, emptyList())
        Log.i(TAG, "Call 2 (enrich) raw: $enrichRaw")

        val enriched = EnrichmentResult.fromJson(enrichRaw)
        if (enriched != null) {
            Log.i(TAG, "Enrichment succeeded: ${enriched.funFacts.size} facts, ${enriched.relevantErrors.size} errors")
        } else {
            Log.w(TAG, "Enrichment parse failed, using identification data only")
        }

        // ─────────────────────────────────────────────────────────
        // Merge both call results into the final entity
        // ─────────────────────────────────────────────────────────
        val finalDetails       = enriched?.details?.takeIf { it.isNotBlank() }
            ?: identified.details.takeIf { it.isNotBlank() }
            ?: "Standard $coinYear-$coinMint $coinDenom verified by Gemma Edge AI."
        val finalRelevantErrors = enriched?.relevantErrors?.takeIf { it.isNotEmpty() }
            ?: identified.relevantErrors.takeIf { it.isNotEmpty() }
            ?: listOf("No variety data available")
        val finalFunFacts       = enriched?.funFacts?.takeIf { it.isNotEmpty() }
            ?: identified.funFacts.takeIf { it.isNotEmpty() }
            ?: listOf("No historical facts generated")

        val scanResult = NumismaticScanResponse(
            country = identified.country.ifBlank { "USA" },
            year    = coinYear,
            mintmark = coinMint,
            anomaly_score = anomalyScore
        )

        val entity = ErrorManifestEntity(
            year            = coinYear,
            mintMark        = coinMint,
            errorType       = coinError,
            focusArea       = coinFocus,
            rarityTier      = coinRarity,
            auctionRangeMin = coinMin,
            auctionRangeMax = coinMax,
            details         = finalDetails,
            relevantErrors  = finalRelevantErrors.joinToString("\n"),
            funFacts        = finalFunFacts.joinToString("\n")
        )

        Pair(scanResult, listOf(entity))
    }
}
