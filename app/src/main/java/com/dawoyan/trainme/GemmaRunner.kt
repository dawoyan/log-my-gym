package com.dawoyan.trainme

import com.google.ai.edge.litertlm.*

object GemmaRunner {
    @JvmStatic fun run(path: String, cache: String, prompt: String): String {
        val engine = Engine(EngineConfig(modelPath = path, backend = Backend.CPU(), maxNumTokens = 1024, cacheDir = cache))
        try {
            engine.initialize()
            engine.createConversation().use { conversation ->
                return conversation.sendMessage(prompt).contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }.ifBlank { error("No response from Gemma") }
            }
        } finally { engine.close() }
    }
}
