package org.lineageos.pcsmartpointer.assistant

import android.graphics.Bitmap

/** What was picked, as the assistant gets it: the texts and links, and the images when allowed. */
data class AssistantRequest(val texts: List<String>, val images: List<Bitmap>)

/**
 * An assistant the pointer can ask. Blocking calls: the caller runs them off the main thread.
 * A new backend is one class and one entry in [AssistantFactory].
 */
interface AssistantBackend {
    /** False for [NoAssistant]: the pointer then shows no Ask button and no suggestions. */
    val isAvailable: Boolean

    /** Up to three short things the person may want to do with the selection. */
    fun suggest(request: AssistantRequest): List<String>

    /** The answer to [prompt] about the selection. */
    fun ask(request: AssistantRequest, prompt: String): String
}

/** The default: no assistant. Every other action of the pointer works without one. */
object NoAssistant : AssistantBackend {
    override val isAvailable = false

    override fun suggest(request: AssistantRequest): List<String> = emptyList()

    override fun ask(request: AssistantRequest, prompt: String): String = ""
}
