package com.example.numisedge.cv

import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

object OcrHelper {
    private const val TAG = "OcrHelper"

    data class OcrResult(
        val year: Int?,
        val mintMark: String,
        val detectedText: String
    )

    /**
     * Runs ML Kit Text Recognition on the enhanced coin image.
     * Extracts potential year (e.g. 1955, 1972) and mintmark.
     */
    suspend fun extractCoinDetails(bitmap: Bitmap): OcrResult = suspendCoroutine { continuation ->
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val text = visionText.text
                    Log.i(TAG, "OCR Detected text: $text")

                    // Extract 4-digit year (between 1850 and 2026)
                    val yearRegex = Regex("\\b(18|19|20)\\d{2}\\b")
                    var detectedYear: Int? = null
                    
                    // First try regex match on whole text
                    val match = yearRegex.find(text)
                    if (match != null) {
                        detectedYear = match.value.toIntOrNull()
                    } else {
                        // Fallback: search for any 4 digits in case boundary matching is tricky
                        val digitsRegex = Regex("\\d{4}")
                        val digitMatch = digitsRegex.find(text)
                        if (digitMatch != null) {
                            val candidate = digitMatch.value.toIntOrNull()
                            if (candidate in 1850..2026) {
                                detectedYear = candidate
                            }
                        }
                    }

                    // Extract mintmark: Look for standalone 'D' or 'S' (case insensitive)
                    // In US cents, it's typically D, S, or empty (Philly).
                    var detectedMintMark = "P" // Default to P (Philly)
                    val words = text.uppercase().split(Regex("[^A-Z]")).filter { it.isNotBlank() }
                    if (words.contains("D")) {
                        detectedMintMark = "D"
                    } else if (words.contains("S")) {
                        detectedMintMark = "S"
                    }

                    continuation.resume(OcrResult(detectedYear, detectedMintMark, text))
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "OCR process failed", e)
                    continuation.resume(OcrResult(null, "P", ""))
                }
        } catch (e: Exception) {
            Log.e(TAG, "OCR exception", e)
            continuation.resume(OcrResult(null, "P", ""))
        }
    }
}
