package com.example.numisedge.llm

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object LiteRtHelper {
    private const val TAG = "LiteRtHelper"
    private var engine: Engine? = null

    /**
     * Initialize the LiteRT engine. Call this once (e.g., from Application.onCreate()).
     * Uses CPU backend by default; can be changed to GPU/NPU via parameter.
     */
    @OptIn(ExperimentalApi::class)
    suspend fun initialize(context: Context, modelPath: String, useGpu: Boolean = false) {
        withContext(Dispatchers.IO) {
            if (engine != null) return@withContext
            
            // Enable speculative decoding (MTP) for GPU speedup
            ExperimentalFlags.enableSpeculativeDecoding = useGpu
            
            val backend = if (useGpu) Backend.GPU() else Backend.CPU()
            val visionBackend = if (useGpu) Backend.GPU() else Backend.CPU()
            val config = EngineConfig(
                modelPath = modelPath,
                backend = backend,
                visionBackend = visionBackend,
                maxNumTokens = 2048,
                // cacheDir can improve second‑load time; using app cache dir
                cacheDir = context.cacheDir.absolutePath
            )
            engine = Engine(config).apply { initialize() }
            Log.i(TAG, "LiteRT engine initialized with backend=${backend::class.simpleName} (MTP enabled=$useGpu)")
        }
    }

    /**
     * Perform a one‑off query. Creates a temporary conversation, registers the tool set,
     * sends the prompt (with optional image files), and returns the raw model response as a string.
     */
    suspend fun query(
        context: Context,
        prompt: String,
        tools: List<ToolSet> = emptyList(),
        imagePaths: List<String> = emptyList()
    ): String = withContext(Dispatchers.IO) {
        val e = engine ?: throw IllegalStateException("LiteRT engine not initialized")
        // Build conversation with optional tools
        val convConfig = ConversationConfig(
            systemInstruction = Contents.of("You are a numismatic expert AI. You ONLY output valid JSON objects. Never output prose, explanations, or markdown. Output JSON and nothing else."),
            tools = tools.map { tool(it) },
            automaticToolCalling = true
        )
        e.createConversation(convConfig).use { conversation ->
            val responseMsg = if (imagePaths.isEmpty()) {
                conversation.sendMessage(prompt)
            } else {
                val contentsList = mutableListOf<Content>()
                for (path in imagePaths) {
                    contentsList.add(Content.ImageFile(path))
                }
                contentsList.add(Content.Text(prompt))
                conversation.sendMessage(Contents.of(*contentsList.toTypedArray()))
            }
            Log.i(TAG, "Model raw response: $responseMsg")
            responseMsg.toString()
        }
    }

    /** Close engine when app terminates */
    fun close() {
        engine?.close()
        engine = null
    }
}

