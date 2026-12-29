package com.intentlauncher.app.voice

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.OpenApiTool
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.google.ai.edge.litertlm.tool
import java.io.File

/** Experimental Qwen3 0.6B model. A model suggestion can never execute a tool directly. */
object LocalAgent {
    private const val MODEL_BYTES = 343490560L
    private fun file(context: Context) = File(context.noBackupFilesDir, "qwen3-0.6b.litertlm")
    fun installed(context: Context) = file(context).length() == MODEL_BYTES &&
        android.os.Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()

    private fun action(name: String, purpose: String, argument: String? = null, type: String = "string") =
        tool(object : OpenApiTool {
            override fun getToolDescriptionJsonString(): String {
                val params = if (argument == null) """{"type":"object","properties":{}}"""
                    else """{"type":"object","properties":{"$argument":{"type":"$type"}},"required":["$argument"]}"""
                return """{"name":"$name","description":"$purpose","parameters":$params}"""
            }
            override fun execute(paramsJsonString: String): String = error("Preview only")
        })

    private val config by lazy {
        ConversationConfig(
            systemInstruction = Contents.of("You are a model that can do function calling with the following functions"),
            tools = listOf(
                action("open_wifi_settings", "Opens the WiFi settings."),
                action("open_bluetooth_settings", "Opens Bluetooth settings."),
                action("show_location_on_map", "Shows a location on the map.", "location"),
                action("open_app", "Opens an installed application.", "app"),
                action("set_brightness", "Sets screen brightness as a percentage.", "percent", "integer"),
                action("set_volume", "Sets media volume as a percentage.", "percent", "integer"),
            ),
            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0),
            automaticToolCalling = false,
            // Single-turn command routing does not benefit from reasoning tokens.
            thinkingConfig = ThinkingConfig(enableThinking = false),
        )
    }

    // Close the engine after each request to avoid holding model memory on the Home screen.
    @Synchronized
    fun suggest(context: Context, input: String): AgentCommand? {
        if (!installed(context) || input.length !in 1..240) return null
        val engine = Engine(EngineConfig(
            modelPath = file(context).path,
            cacheDir = context.cacheDir.path,
            backend = Backend.CPU(numOfThreads = 4),
            maxNumTokens = 1024,
        ))
        engine.initialize()
        return engine.use {
            it.createConversation(config).use { conversation ->
                val call = conversation.sendMessage(input).toolCalls.singleOrNull() ?: return null
                LocalSuggestion.validate(input, call.name, call.arguments)
            }
        }
    }
}
