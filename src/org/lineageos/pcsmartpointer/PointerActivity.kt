package org.lineageos.pcsmartpointer

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.Toast
import java.lang.ref.WeakReference
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import org.lineageos.pcsmartpointer.assistant.AssistantBackend
import org.lineageos.pcsmartpointer.assistant.AssistantFactory
import org.lineageos.pcsmartpointer.assistant.AssistantRequest
import org.lineageos.pcsmartpointer.ui.ActionPanel
import org.lineageos.pcsmartpointer.ui.SelectionView

/**
 * The pointer itself, opened by the contextual search service (ACTION_LAUNCH_CONTEXTUAL_SEARCH) with the
 * screenshot, the token for the windows' text and the pointer's place (source bounds); and the area tool,
 * opened by this app ([org.lineageos.pcsmartpointer.region.RegionCapture]) with its own screenshot.
 * [ScreenSource] tells the two apart.
 *
 * Shows the frozen screen ([SelectionView]) and, over it, the hint and the actions for what is picked
 * ([ActionPanel]). Esc, the same trigger again (TriggerReceiver, RegionCaptureReceiver) or a click on
 * nothing closes it.
 */
class PointerActivity : Activity(), ActionHost, SelectionView.Listener {

    override val activity: Activity
        get() = this

    private lateinit var selectionView: SelectionView
    private lateinit var panel: ActionPanel
    private lateinit var assistant: AssistantBackend
    private val worker: ExecutorService = Executors.newSingleThreadExecutor()

    private var screenshot: Bitmap? = null
    private val softwareScreenshot: Bitmap? by lazy { screenshot?.copy(Bitmap.Config.ARGB_8888, false) }
    private val targets = mutableListOf<Target>()
    private var selection: List<Target> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        current = WeakReference(this)
        assistant = AssistantFactory.create(this)
        val source = ScreenSources.create(intent)
        screenshot = source.screenshot

        selectionView = SelectionView(this, screenshot, this, source.isSingleRegion)
        panel = ActionPanel(this, source.hintRes, ::close)
        setContentView(FrameLayout(this).apply {
            addView(selectionView)
            addView(panel.view, panel.layoutParams)
        })
        hideSystemBars()
        source.requestTargets(this, ::onTargets)
    }

    override fun onDestroy() {
        worker.shutdownNow()
        current?.get()?.takeIf { it === this }?.let { current = null }
        super.onDestroy()
    }

    /**
     * The service opens this with the display frozen on its own snapshot until the launch transition ends;
     * frames drawn before that (the dim, the first pick) were left behind it until the next input. Draw again
     * once the window is really on screen.
     */
    override fun onEnterAnimationComplete() {
        super.onEnterAnimationComplete()
        selectionView.postInvalidateOnAnimation()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) selectionView.postInvalidateOnAnimation()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode != KeyEvent.KEYCODE_ESCAPE) return super.onKeyDown(keyCode, event)
        finish()
        return true
    }

    /** Edge to edge, so the screenshot covers the screen where it was taken. */
    private fun hideSystemBars() {
        window.setDecorFitsSystemWindows(false)
        window.insetsController?.let {
            it.hide(WindowInsets.Type.systemBars())
            it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    /** The things on screen; the windows' text may come once per window, so it adds up. */
    private fun onTargets(found: List<Target>) {
        if (isDestroyed) return
        targets += found
        selectionView.setTargets(targets)
        intent.sourceBounds?.let { selectionView.preselectAt(it.left.toFloat(), it.top.toFloat()) }
        if (selection.isEmpty()) showActions(emptyList())
    }

    override fun onSelectionChanged(selection: List<Target>) {
        this.selection = selection
        showActions(selection)
    }

    /** With nothing picked, the file the app in front has open, if it said so. */
    private fun showActions(picked: List<Target>) {
        val shown = picked.ifEmpty { listOfNotNull(targets.firstOrNull { it.kind == TargetKind.FILE }) }
        val actions = shown.takeIf { it.isNotEmpty() }
            ?.let { ActionCatalog.buildActions(this, it, assistant.isAvailable) }
            .orEmpty()
        panel.showActions(actions, picked.size)
    }

    override fun onEmptyClick() = finish()

    override fun onTooMany() = showMessage(R.string.too_many)

    override fun cropImage(target: Target): Bitmap? {
        val source = softwareScreenshot ?: return null
        val box = Rect()
        target.bounds.roundOut(box)
        if (!box.intersect(0, 0, source.width, source.height)) return null
        return Bitmap.createBitmap(source, box.left, box.top, box.width(), box.height())
    }

    override fun shareImage(bitmap: Bitmap): Uri? = ImageStore.writeShared(this, bitmap)

    override fun clipImage(bitmap: Bitmap): Uri? = ImageStore.writeClipboard(this, bitmap)

    override fun showMessage(resId: Int) {
        Toast.makeText(applicationContext, resId, Toast.LENGTH_SHORT).show()
    }

    override fun openAssistant(selection: List<Target>) {
        val request = AssistantRequest(
            texts = selection.mapNotNull { it.text ?: it.url },
            images = selection.filter { it.kind in IMAGE_KINDS }.mapNotNull(::cropImage),
        )
        panel.showAssistant { prompt -> ask(request, prompt) }
        runInBackground({ assistant.suggest(request) }) { panel.showSuggestions(it) }
    }

    private fun ask(request: AssistantRequest, prompt: String) {
        panel.showWaiting()
        runInBackground({ assistant.ask(request, prompt) }) { panel.showAnswer(it) }
    }

    /** Runs [work] off the main thread and hands its result to [then]; a failure shows the panel's error. */
    private fun <T> runInBackground(work: () -> T, then: (T) -> Unit) {
        worker.execute {
            val result = runCatching(work)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                result.onSuccess(then).onFailure {
                    Log.w(TAG, "The assistant failed", it)
                    panel.showAnswerError()
                }
            }
        }
    }

    override fun close() = finish()

    companion object {
        private const val TAG = "PcSmartPointer"
        private val IMAGE_KINDS = setOf(TargetKind.IMAGE, TargetKind.REGION)

        private var current: WeakReference<PointerActivity>? = null

        /** Closes the pointer if it is open; true when it was. Called on the main thread. */
        fun closeShowing(): Boolean {
            val shown = current?.get()?.takeIf { !it.isFinishing } ?: return false
            shown.finish()
            return true
        }
    }
}
