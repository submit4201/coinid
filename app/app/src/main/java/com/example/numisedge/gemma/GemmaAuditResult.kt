package com.example.numisedge.gemma

import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.doubleOrNull

@Serializable
data class GemmaAuditResult(
    val country: String = "USA",
    val denomination: String = "1c",
    val year: Int = 0,
    val mintMark: String = "P",
    val errorType: String = "Standard Specimen",
    val focusArea: String = "Whole Coin Verification",
    val rarityTier: Int = 1,
    val auctionRangeMin: Double = 0.05,
    val auctionRangeMax: Double = 0.05,
    val details: String = "",
    val relevantErrors: List<String> = emptyList(),
    val funFacts: List<String> = emptyList()
) {
    companion object {
        private const val TAG = "GemmaAuditResult"

        private val lenientJson = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            isLenient = true
        }

        /**
         * Extracts the first balanced JSON object from a potentially messy LLM response.
         * Handles markdown code fences, leading text, and nested braces.
         */
        private fun extractJsonBlock(raw: String): String? {
            // Strip markdown fences like ```json ... ```
            val stripped = raw
                .replace(Regex("```json\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("```\\s*"), "")
                .trim()

            // Find the first '{' and walk to match its closing '}'
            val start = stripped.indexOf('{')
            if (start == -1) return null

            var depth = 0
            for (i in start until stripped.length) {
                when (stripped[i]) {
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) return stripped.substring(start, i + 1)
                    }
                }
            }
            return null
        }

        /**
         * Regex-based field extraction fallback — used when full JSON parsing fails.
         * Pulls individual fields out of partially-formed or prose-mixed responses.
         */
        private fun extractViaRegex(raw: String): GemmaAuditResult? {
            fun str(field: String): String? =
                Regex("\"$field\"\\s*:\\s*\"([^\"]+)\"").find(raw)?.groupValues?.get(1)

            fun num(field: String): String? =
                Regex("\"$field\"\\s*:\\s*([\\d.]+)").find(raw)?.groupValues?.get(1)

            fun list(field: String): List<String> {
                val block = Regex("\"$field\"\\s*:\\s*\\[([^\\]]*)]", RegexOption.DOT_MATCHES_ALL)
                    .find(raw)?.groupValues?.get(1) ?: return emptyList()
                return Regex("\"([^\"]+)\"").findAll(block).map { it.groupValues[1] }.toList()
            }

            val year = num("year")?.toDoubleOrNull()?.toInt() ?: return null
            if (year < 1700 || year > 2100) return null // Sanity gate

            return GemmaAuditResult(
                country    = str("country") ?: "USA",
                denomination = str("denomination") ?: "1c",
                year       = year,
                mintMark   = str("mintMark") ?: "P",
                errorType  = str("errorType") ?: "Standard Specimen",
                focusArea  = str("focusArea") ?: "Whole Coin Verification",
                rarityTier = num("rarityTier")?.toDoubleOrNull()?.toInt() ?: 1,
                auctionRangeMin = num("auctionRangeMin")?.toDoubleOrNull() ?: 0.05,
                auctionRangeMax = num("auctionRangeMax")?.toDoubleOrNull() ?: 0.05,
                details    = str("details") ?: "",
                relevantErrors = list("relevantErrors"),
                funFacts   = list("funFacts")
            )
        }

        fun fromJson(raw: String): GemmaAuditResult? {
            Log.d(TAG, "Parsing raw response (${raw.length} chars): ${raw.take(300)}")

            // Strategy 1: Extract balanced JSON block and deserialize
            val block = extractJsonBlock(raw)
            if (block != null) {
                try {
                    val result = lenientJson.decodeFromString<GemmaAuditResult>(block)
                    if (result.year in 1700..2100) {
                        Log.i(TAG, "Strategy 1 (JSON block) succeeded: year=${result.year}")
                        return result
                    }
                    Log.w(TAG, "Strategy 1 parsed but year=${result.year} looks invalid, continuing...")
                } catch (e: Exception) {
                    Log.w(TAG, "Strategy 1 (JSON block) failed: ${e.message}")
                }
            }

            // Strategy 2: Field-by-field regex extraction
            val regexResult = extractViaRegex(raw)
            if (regexResult != null) {
                Log.i(TAG, "Strategy 2 (regex) succeeded: year=${regexResult.year}")
                return regexResult
            }

            Log.e(TAG, "All parsing strategies failed for response: ${raw.take(500)}")
            return null
        }
    }
}
