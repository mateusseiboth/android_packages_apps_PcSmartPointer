package org.lineageos.pcsmartpointer.ui

import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.lineageos.pcsmartpointer.ActionHost
import org.lineageos.pcsmartpointer.PointerAction
import org.lineageos.pcsmartpointer.R

/**
 * The bar over the frozen screen: the hint (or how many things are picked), the actions as buttons, and,
 * once Ask is pressed, the assistant's suggestions, a prompt and the answer.
 */
class ActionPanel(private val host: ActionHost, private val hintRes: Int, onClose: () -> Unit) {
    private val context = host.activity
    private val density = context.resources.displayMetrics.density
    private val textColor = context.getColor(R.color.panel_text)

    private val header = buildLabel(context.getString(hintRes))
    private val actionsRow = buildRow()
    private val suggestionsRow = buildRow()
    private val prompt = EditText(context).apply {
        hint = context.getString(R.string.ask_hint)
        setTextColor(textColor)
        setHintTextColor(textColor and HINT_ALPHA_MASK)
        inputType = InputType.TYPE_CLASS_TEXT
        imeOptions = EditorInfo.IME_ACTION_SEND
        isSingleLine = true
        layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
    }
    private val answer = buildLabel("").apply { setTextIsSelectable(true) }
    private var onAsk: (String) -> Unit = {}

    private val assistantBox = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        visibility = View.GONE
        addView(wrapScroll(suggestionsRow))
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(prompt)
            addView(buildPill(context.getString(R.string.ask_send)) { sendPrompt() })
        })
        addView(ScrollView(context).apply {
            addView(answer)
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        })
    }

    val view: LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(context.getColor(R.color.panel))
            cornerRadius = 16 * density
        }
        val pad = (12 * density).toInt()
        setPadding(pad, pad, pad, pad)
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(header, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(buildPill(context.getString(R.string.close)) { onClose() })
        })
        addView(wrapScroll(actionsRow))
        addView(assistantBox)
    }

    val layoutParams = FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        .apply { bottomMargin = (48 * density).toInt() }

    init {
        prompt.setOnEditorActionListener { _, actionId, _ ->
            (actionId == EditorInfo.IME_ACTION_SEND).also { if (it) sendPrompt() }
        }
    }

    fun showActions(actions: List<PointerAction>, count: Int) {
        header.text = count.takeIf { it > 0 }
            ?.let { context.getString(R.string.selected_count, it) }
            ?: context.getString(hintRes)
        actionsRow.removeAllViews()
        actions.forEach { action -> actionsRow.addView(buildPill(action.label) { action.run(host) }) }
    }

    fun showAssistant(onAsk: (String) -> Unit) {
        this.onAsk = onAsk
        assistantBox.visibility = View.VISIBLE
        suggestionsRow.removeAllViews()
        answer.text = ""
        prompt.requestFocus()
    }

    fun showSuggestions(suggestions: List<String>) {
        suggestionsRow.removeAllViews()
        suggestions.forEach { text ->
            suggestionsRow.addView(buildPill(text) {
                prompt.setText(text)
                sendPrompt()
            })
        }
    }

    fun showWaiting() {
        answer.text = context.getString(R.string.ask_waiting)
    }

    fun showAnswer(text: String) {
        answer.text = text
    }

    fun showAnswerError() {
        answer.text = context.getString(R.string.ask_failed)
    }

    private fun sendPrompt() {
        val text = prompt.text.toString().trim()
        if (text.isEmpty()) return
        onAsk(text)
    }

    private fun buildLabel(text: CharSequence): TextView =
        TextView(context).apply {
            this.text = text
            setTextColor(textColor)
            textSize = 14f
        }

    private fun buildRow(): LinearLayout =
        LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }

    private fun wrapScroll(row: LinearLayout): HorizontalScrollView =
        HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }

    private fun buildPill(text: CharSequence, onClick: () -> Unit): TextView =
        buildLabel(text).apply {
            val padH = (14 * density).toInt()
            val padV = (8 * density).toInt()
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                cornerRadius = 20 * density
                setStroke((1 * density).toInt().coerceAtLeast(1), textColor and OUTLINE_ALPHA_MASK)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                val gap = (4 * density).toInt()
                setMargins(gap, gap, gap, gap)
            }
        }

    companion object {
        /** The panel's text color at lower opacity, for hints and outlines. */
        private val HINT_ALPHA_MASK = 0x99FFFFFF.toInt()
        private val OUTLINE_ALPHA_MASK = 0x66FFFFFF.toInt()
    }
}
