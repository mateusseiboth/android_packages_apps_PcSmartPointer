package org.lineageos.pcsmartpointer.assistant

import android.content.Context

/** The backend for the person's choice; an unknown or half filled choice is no assistant. */
object AssistantFactory {
    private val BACKENDS: Map<String, (AssistantConfig) -> AssistantBackend> = mapOf(
        AssistantConfig.BACKEND_NONE to { _ -> NoAssistant },
        AssistantConfig.BACKEND_OPENAI to ::buildOpenAiCompatible,
    )

    fun create(context: Context): AssistantBackend {
        val config = AssistantConfig.read(context)
        return BACKENDS[config.backend]?.invoke(config) ?: NoAssistant
    }

    private fun buildOpenAiCompatible(config: AssistantConfig): AssistantBackend =
        config.takeIf { it.endpoint.isNotBlank() }?.let(::OpenAiCompatibleAssistant) ?: NoAssistant
}
