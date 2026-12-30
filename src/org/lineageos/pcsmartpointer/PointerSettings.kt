package org.lineageos.pcsmartpointer

import android.content.Context
import android.provider.Settings

/**
 * The switches, in the person's Settings.Secure, because SystemUI (frameworks/base `pc`,
 * `contextualcursor/`) reads them to decide whether to listen for the shake and whom to open:
 * - [ENABLED]: the whole feature, 0 (off) unless the person turns it on.
 * - [SHAKE]: opening by shaking the pointer, 0 (off) unless the person turns it on (#606).
 * - [SHAKE_SENSITIVITY]: an index in SystemUI's threshold table, 0 low, 1 medium (AOSP's values), 2 high.
 */
object PointerSettings {
    const val ENABLED = "pc_smart_pointer_enabled"
    const val SHAKE = "pc_smart_pointer_shake"
    const val SHAKE_SENSITIVITY = "pc_smart_pointer_shake_sensitivity"

    const val SENSITIVITY_MEDIUM = 1

    fun isEnabled(context: Context): Boolean = readInt(context, ENABLED, 0) == 1

    fun isShakeEnabled(context: Context): Boolean = readInt(context, SHAKE, 0) == 1

    fun getShakeSensitivity(context: Context): Int =
        readInt(context, SHAKE_SENSITIVITY, SENSITIVITY_MEDIUM)

    fun setEnabled(context: Context, value: Boolean) = writeInt(context, ENABLED, toInt(value))

    fun setShakeEnabled(context: Context, value: Boolean) = writeInt(context, SHAKE, toInt(value))

    fun setShakeSensitivity(context: Context, value: Int) =
        writeInt(context, SHAKE_SENSITIVITY, value)

    private fun toInt(value: Boolean): Int = if (value) 1 else 0

    private fun readInt(context: Context, name: String, defaultValue: Int): Int =
        Settings.Secure.getInt(context.contentResolver, name, defaultValue)

    private fun writeInt(context: Context, name: String, value: Int) {
        Settings.Secure.putInt(context.contentResolver, name, value)
    }
}
