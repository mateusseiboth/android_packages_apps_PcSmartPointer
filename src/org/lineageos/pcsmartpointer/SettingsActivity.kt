package org.lineageos.pcsmartpointer

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import org.lineageos.pcsmartpointer.assistant.AssistantConfig

/**
 * The pointer's preferences: the main switch (also in the Mouse and the Touchpad settings), the shake
 * and its sensitivity, and the optional assistant. Plain views: one screen, nothing to keep in sync.
 */
class SettingsActivity : Activity() {

    private val sensitivities = listOf(R.string.sensitivity_low, R.string.sensitivity_medium, R.string.sensitivity_high)
    private val backends = listOf(
        AssistantConfig.BACKEND_NONE to R.string.assistant_none,
        AssistantConfig.BACKEND_OPENAI to R.string.assistant_openai,
    )

    private lateinit var endpoint: EditText
    private lateinit var model: EditText
    private lateinit var sendImages: Switch
    private lateinit var backendGroup: RadioGroup
    private lateinit var assistantFields: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        buildPointerSection(content)
        buildAssistantSection(content)
        setContentView(ScrollView(this).apply {
            addView(content)
            setOnApplyWindowInsetsListener { view, insets -> applyBarsPadding(view, insets) }
        })
    }

    /**
     * Edge to edge is enforced: without this the first row sits under the window caption (desktop) or the
     * status bar. systemBars() includes the caption bar; ime() keeps the assistant fields above the keyboard.
     */
    private fun applyBarsPadding(view: View, insets: WindowInsets): WindowInsets {
        val bars = insets.getInsets(
            WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime(),
        )
        view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
        return WindowInsets.CONSUMED
    }

    private fun buildPointerSection(content: LinearLayout) {
        content.addView(buildSwitch(R.string.settings_enabled, PointerSettings.isEnabled(this)) { _, on ->
            PointerSettings.setEnabled(this, on)
        })
        content.addView(buildText(getString(R.string.settings_enabled_summary)))
        content.addView(buildSwitch(R.string.settings_shake, PointerSettings.isShakeEnabled(this)) { _, on ->
            PointerSettings.setShakeEnabled(this, on)
        })
        content.addView(buildTitle(R.string.settings_sensitivity))
        content.addView(buildRadioGroup(sensitivities, PointerSettings.getShakeSensitivity(this)) { index ->
            PointerSettings.setShakeSensitivity(this, index)
        })
    }

    private fun buildAssistantSection(content: LinearLayout) {
        val config = AssistantConfig.read(this)
        content.addView(buildTitle(R.string.settings_assistant))
        content.addView(buildText(getString(R.string.settings_assistant_summary)))
        val selected = backends.indexOfFirst { it.first == config.backend }.coerceAtLeast(0)
        backendGroup = buildRadioGroup(backends.map { it.second }, selected) { index ->
            showAssistantFields(backends[index].first)
        }
        content.addView(backendGroup)

        endpoint = buildField(R.string.settings_endpoint_hint, config.endpoint, InputType.TYPE_TEXT_VARIATION_URI)
        model = buildField(R.string.settings_model, config.model, InputType.TYPE_TEXT_VARIATION_NORMAL)
        sendImages = buildSwitch(R.string.settings_send_images, config.canSendImages) { _, _ -> }
        assistantFields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(buildText(getString(R.string.settings_endpoint)))
            addView(endpoint)
            addView(buildText(getString(R.string.settings_model)))
            addView(model)
            addView(sendImages)
        }
        content.addView(assistantFields)
        content.addView(Button(this).apply {
            setText(R.string.settings_save)
            setOnClickListener { saveAssistant() }
        })
        showAssistantFields(config.backend)
    }

    private fun showAssistantFields(backend: String) {
        assistantFields.visibility = FIELD_VISIBILITY.getValue(backend == AssistantConfig.BACKEND_OPENAI)
    }

    private fun saveAssistant() {
        val index = backendGroup.indexOfChild(backendGroup.findViewById(backendGroup.checkedRadioButtonId))
        AssistantConfig(
            backend = backends.getOrNull(index)?.first ?: AssistantConfig.BACKEND_NONE,
            endpoint = endpoint.text.toString().trim(),
            model = model.text.toString().trim(),
            canSendImages = sendImages.isChecked,
        ).save(this)
        Toast.makeText(this, R.string.settings_saved, Toast.LENGTH_SHORT).show()
    }

    private fun buildSwitch(
        labelRes: Int,
        isOn: Boolean,
        onChange: (CompoundButton, Boolean) -> Unit,
    ): Switch =
        Switch(this).apply {
            setText(labelRes)
            isChecked = isOn
            setOnCheckedChangeListener(onChange)
        }

    private fun buildRadioGroup(labels: List<Int>, checked: Int, onPick: (Int) -> Unit): RadioGroup =
        RadioGroup(this).apply {
            labels.forEachIndexed { index, labelRes ->
                addView(RadioButton(this@SettingsActivity).apply {
                    id = View.generateViewId()
                    setText(labelRes)
                    isChecked = index == checked
                    setOnClickListener { onPick(index) }
                })
            }
        }

    private fun buildField(hintRes: Int, value: String, variation: Int): EditText =
        EditText(this).apply {
            setHint(hintRes)
            setText(value)
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or variation
        }

    private fun buildTitle(resId: Int): TextView =
        TextView(this).apply {
            setText(resId)
            textSize = 16f
            val top = (16 * resources.displayMetrics.density).toInt()
            setPadding(0, top, 0, 0)
        }

    private fun buildText(text: String): TextView = TextView(this).apply { this.text = text }

    companion object {
        private val FIELD_VISIBILITY = mapOf(true to View.VISIBLE, false to View.GONE)
    }
}
