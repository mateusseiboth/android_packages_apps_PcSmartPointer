package org.lineageos.pcsmartpointer.assistant

import android.content.Context
import android.content.SharedPreferences

/**
 * The assistant the person chose, in this app's own preferences (per person, never shared with SystemUI):
 * which backend, its address and model, and whether pictures may be sent to it.
 */
data class AssistantConfig(
    val backend: String,
    val endpoint: String,
    val model: String,
    val canSendImages: Boolean,
) {
    fun save(context: Context) {
        openPreferences(context).edit()
            .putString(KEY_BACKEND, backend)
            .putString(KEY_ENDPOINT, endpoint)
            .putString(KEY_MODEL, model)
            .putBoolean(KEY_SEND_IMAGES, canSendImages)
            .apply()
    }

    companion object {
        const val BACKEND_NONE = "none"
        const val BACKEND_OPENAI = "openai"

        private const val PREFERENCES = "assistant"
        private const val KEY_BACKEND = "backend"
        private const val KEY_ENDPOINT = "endpoint"
        private const val KEY_MODEL = "model"
        private const val KEY_SEND_IMAGES = "send_images"

        fun read(context: Context): AssistantConfig {
            val prefs = openPreferences(context)
            return AssistantConfig(
                backend = prefs.getString(KEY_BACKEND, null) ?: BACKEND_NONE,
                endpoint = prefs.getString(KEY_ENDPOINT, null).orEmpty(),
                model = prefs.getString(KEY_MODEL, null).orEmpty(),
                canSendImages = prefs.getBoolean(KEY_SEND_IMAGES, false),
            )
        }

        private fun openPreferences(context: Context): SharedPreferences =
            context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    }
}
