package com.appautomation.domain.agent

import com.google.gson.JsonArray
import com.google.gson.JsonObject

/** Builds the OpenAI-compatible chat body for deepseek-flash. Pure: no network, no Android. */
object AgentRequestBuilder {

    const val MODEL = "deepseek-flash"
    const val MAX_TOKENS = 200

    fun build(ctx: AgentContext, imageJpegBase64: String?): JsonObject {
        val system = JsonObject().apply {
            addProperty("role", "system")
            addProperty("content", AgentPrompt.system(ctx))
        }
        val userText = AgentPrompt.user(ctx, hasImage = imageJpegBase64 != null)
        val user = JsonObject().apply {
            addProperty("role", "user")
            if (imageJpegBase64 == null) {
                addProperty("content", userText)
            } else {
                add("content", JsonArray().apply {
                    add(JsonObject().apply { addProperty("type", "text"); addProperty("text", userText) })
                    add(JsonObject().apply {
                        addProperty("type", "image_url")
                        add("image_url", JsonObject().apply { addProperty("url", "data:image/jpeg;base64,$imageJpegBase64") })
                    })
                })
            }
        }
        return JsonObject().apply {
            addProperty("model", MODEL)
            add("messages", JsonArray().apply { add(system); add(user) })
            addProperty("temperature", 0)
            addProperty("max_tokens", MAX_TOKENS)
            addProperty("stream", false)
            // Without this deepseek-flash spends 2–3k tokens "thinking" and returns an empty answer (spec §2).
            add("thinking", JsonObject().apply { addProperty("type", "disabled") })
            add("response_format", JsonObject().apply { addProperty("type", "json_object") })
        }
    }
}
