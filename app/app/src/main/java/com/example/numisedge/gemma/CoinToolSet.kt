package com.example.numisedge.gemma

import android.graphics.Bitmap
import android.util.Log
import com.example.numisedge.cv.OpenCvBridge
import com.example.numisedge.data.db.CoinDao
import com.google.ai.edge.litertlm.Tool
import com.google.ai.edge.litertlm.ToolParam
import com.google.ai.edge.litertlm.ToolSet
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc

/**
 * Exposes database lookups and computer-vision image analysis tools to the on-device LLM.
 *
 * Image tools allow Gemma to inspect raw image quality metrics and optionally
 * request enhancement before drawing conclusions about the coin's identity.
 */
class CoinToolSet(
    private val coinDao: CoinDao,
    private val obverse: Bitmap? = null,
    private val reverse: Bitmap? = null
) : ToolSet {

    companion object {
        private const val TAG = "CoinToolSet"
    }

    // Holds the (possibly enhanced) working copies that Gemma can reason about
    private var workingObverse: Bitmap? = obverse
    private var workingReverse: Bitmap? = reverse

    // ──────────────────────────────────────────────
    // CV IMAGE TOOLS
    // ──────────────────────────────────────────────

    @Tool(description = "Analyze the raw image quality of the captured coin photo. Returns sharpness (Laplacian variance), mean brightness (0-255), and contrast (std deviation) for the obverse (front) and reverse (back) sides. Call this first to decide whether the images need enhancement.")
    fun analyzeImageQuality(): String {
        fun metrics(bmp: Bitmap?): String {
            if (bmp == null) return "{\"error\":\"image not available\"}"
            val soft = if (bmp.config == Bitmap.Config.HARDWARE)
                bmp.copy(Bitmap.Config.ARGB_8888, false) else bmp
            val mat = Mat()
            Utils.bitmapToMat(soft, mat)
            val gray = Mat()
            Imgproc.cvtColor(mat, gray, Imgproc.COLOR_RGBA2GRAY)

            // Sharpness via Laplacian variance
            val lap = Mat()
            Imgproc.Laplacian(gray, lap, org.opencv.core.CvType.CV_64F)
            val lapMean   = org.opencv.core.MatOfDouble()
            val lapStdDev = org.opencv.core.MatOfDouble()
            Core.meanStdDev(lap, lapMean, lapStdDev)
            val lapVar = lapStdDev.get(0, 0)[0].let { it * it }

            // Brightness & contrast from gray channel
            val grayMean   = org.opencv.core.MatOfDouble()
            val grayStdDev = org.opencv.core.MatOfDouble()
            Core.meanStdDev(gray, grayMean, grayStdDev)
            val brightness = grayMean.get(0, 0)[0]
            val contrast   = grayStdDev.get(0, 0)[0]

            mat.release(); gray.release(); lap.release()
            lapMean.release(); lapStdDev.release()
            grayMean.release(); grayStdDev.release()

            val sharpnessLabel = when {
                lapVar > 500  -> "sharp"
                lapVar > 100  -> "acceptable"
                else          -> "blurry"
            }
            val brightnessLabel = when {
                brightness > 180 -> "overexposed"
                brightness < 50  -> "underexposed"
                else             -> "good"
            }
            return """{
  "sharpnessScore": ${String.format("%.1f", lapVar)},
  "sharpnessLabel": "$sharpnessLabel",
  "brightness": ${String.format("%.1f", brightness)},
  "brightnessLabel": "$brightnessLabel",
  "contrast": ${String.format("%.1f", contrast)}
}"""
        }
        return """{
  "obverse": ${metrics(workingObverse)},
  "reverse": ${metrics(workingReverse)}
}"""
    }

    @Tool(description = "Apply CLAHE contrast enhancement and unsharp-mask sharpening to the coin images. Call this if analyzeImageQuality reports blurry or low-contrast images. Returns updated quality metrics after enhancement so you can confirm improvement.")
    fun enhanceAndAnalyze(): String {
        workingObverse = workingObverse?.let { OpenCvBridge.enhanceCoinDetails(it) }
        workingReverse = workingReverse?.let { OpenCvBridge.enhanceCoinDetails(it) }
        return """{"enhanced": true, "message": "CLAHE + Unsharp Mask applied. Call analyzeImageQuality again to see updated metrics."}"""
    }

    @Tool(description = "Get a text description of visible coin details from the current (possibly enhanced) images using computer vision edge detection. Returns detected region descriptions — useful for confirming date area legibility.")
    fun describeVisibleDetails(): String {
        fun describe(bmp: Bitmap?, side: String): String {
            if (bmp == null) return "{\"side\":\"$side\",\"error\":\"image not available\"}"
            val soft = if (bmp.config == Bitmap.Config.HARDWARE)
                bmp.copy(Bitmap.Config.ARGB_8888, false) else bmp
            val mat = Mat()
            Utils.bitmapToMat(soft, mat)
            val gray = Mat()
            Imgproc.cvtColor(mat, gray, Imgproc.COLOR_RGBA2GRAY)
            val edges = Mat()
            Imgproc.Canny(gray, edges, 50.0, 150.0)

            // Count active edge pixels as a proxy for detail richness
            val edgeDensity = Core.countNonZero(edges).toDouble() / (mat.cols() * mat.rows())

            mat.release(); gray.release(); edges.release()

            val detailLabel = when {
                edgeDensity > 0.15 -> "high detail — date and lettering likely readable"
                edgeDensity > 0.06 -> "moderate detail — date may be readable"
                else               -> "low detail — coin surface unclear, consider enhancement"
            }
            return """{
  "side": "$side",
  "edgeDensity": ${String.format("%.3f", edgeDensity)},
  "detailAssessment": "$detailLabel"
}"""
        }
        return "[${describe(workingObverse, "obverse")},${describe(workingReverse, "reverse")}]"
    }

    // ──────────────────────────────────────────────
    // DATABASE TOOLS
    // ──────────────────────────────────────────────

    @Tool(description = "Retrieve standard catalog information for a coin based on its year and mintmark.")
    fun getCoinCatalogInfo(
        @ToolParam(description = "The 4-digit calendar year the coin was minted, e.g., 1955") year: Int,
        @ToolParam(description = "The mintmark letter, typically 'P', 'D', or 'S'") mintMark: String
    ): String {
        Log.i(TAG, "getCoinCatalogInfo called: year=$year, mintMark=$mintMark")
        return kotlinx.coroutines.runBlocking {
            val coin = coinDao.getCoin(year, mintMark)
            val res = if (coin != null) {
                """{"denomination": "${coin.denomination}", "normalValue": ${coin.normalValue}}"""
            } else {
                """{"error": "Coin not found in local catalog"}"""
            }
            Log.i(TAG, "getCoinCatalogInfo result: $res")
            res
        }
    }

    @Tool(description = "Query the error variety manifest for a specific coin year and mintmark to find potential mint errors.")
    fun getErrorManifest(
        @ToolParam(description = "The 4-digit calendar year of the coin, e.g., 1955") year: Int,
        @ToolParam(description = "The mintmark letter, e.g., 'P', 'D', or 'S'") mintMark: String
    ): String {
        Log.i(TAG, "getErrorManifest called: year=$year, mintMark=$mintMark")
        return kotlinx.coroutines.runBlocking {
            val errors = coinDao.query_error_manifest(year, mintMark)
            val res = if (errors.isNotEmpty()) {
                val listJson = errors.joinToString(",") { e ->
                    """{"errorType":"${e.errorType.replace("\"","\\\"")}","focusArea":"${e.focusArea.replace("\"","\\\"")}","rarityTier":${e.rarityTier},"auctionRangeMin":${e.auctionRangeMin},"auctionRangeMax":${e.auctionRangeMax}}"""
                }
                "[$listJson]"
            } else { "[]" }
            Log.i(TAG, "getErrorManifest result: $res")
            res
        }
    }

    @Tool(description = "Retrieve catalog info for all coins of a specific year, without needing a mintmark.")
    fun getCoinCatalogInfoByYear(
        @ToolParam(description = "The 4-digit calendar year the coin was minted, e.g., 1955") year: Int
    ): String {
        return kotlinx.coroutines.runBlocking {
            val coins = coinDao.getCoinsByYear(year)
            if (coins.isNotEmpty()) {
                val listJson = coins.joinToString(",") { c ->
                    """{\"denomination\":\"${c.denomination}\",\"year\":${c.year},\"mintMark\":\"${c.mintMark}\",\"normalValue\":${c.normalValue}}"""
                }
                "[$listJson]"
            } else { "[]" }
        }
    }

    @Tool(description = "Query all error varieties for a given year across all mintmarks.")
    fun getErrorManifestByYear(
        @ToolParam(description = "The 4-digit calendar year of the coin, e.g., 1955") year: Int
    ): String {
        return kotlinx.coroutines.runBlocking {
            val errors = coinDao.getErrorsByYear(year)
            if (errors.isNotEmpty()) {
                val listJson = errors.joinToString(",") { e ->
                    """{\"errorType\":\"${e.errorType.replace("\"","\\\"")}\",\"focusArea\":\"${e.focusArea.replace("\"","\\\"")}\",\"rarityTier\":${e.rarityTier},\"auctionRangeMin\":${e.auctionRangeMin},\"auctionRangeMax\":${e.auctionRangeMax}}"""
                }
                "[$listJson]"
            } else { "[]" }
        }
    }
}
