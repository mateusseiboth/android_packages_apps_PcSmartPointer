package org.lineageos.pcsmartpointer

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import java.util.Locale

/** One button of the action bar. */
class PointerAction(val label: CharSequence, val run: (ActionHost) -> Unit)

/**
 * The actions for what was picked: a table from kind to its actions, and the ones that hold for several
 * picks at once. Search and copy text (in an image) show only when an installed app takes them, so nothing
 * on the bar leads nowhere. Translate and define always show for text: with no app for ACTION_TRANSLATE or
 * ACTION_DEFINE (the microG edition has none) they open the same thing on the web in the browser. Search
 * image always shows for images and areas: Lens where an app has it, else the browser ([ImageSearch]).
 */
object ActionCatalog {
    private const val TAG = "PcSmartPointer"

    /**
     * PcViewer's "Select text" (TextSelection.ACTION_SELECT_TEXT): the picture in the data. The viewer asks
     * to download the language files the first time, so nothing more is needed here.
     */
    const val ACTION_SELECT_TEXT = "org.lineageos.pcviewer.action.SELECT_TEXT"

    /** Only to ask whether an app takes [ACTION_SELECT_TEXT]: its filter wants a content uri, not only a type. */
    private val PROBE_IMAGE_URI: Uri = Uri.parse("content://org.lineageos.pcsmartpointer.files/probe.png")

    private const val TRANSLATE_URL = "https://translate.google.com/"
    private const val DICTIONARY_URL = "https://%s.wiktionary.org/wiki/Special:Search"

    private const val TEXT_MIME = "text/plain"
    private const val IMAGE_MIME = "image/png"

    private val BY_KIND: Map<TargetKind, (ActionHost, Target) -> List<PointerAction>> = mapOf(
        TargetKind.TEXT to ::buildTextActions,
        TargetKind.LINK to ::buildLinkActions,
        TargetKind.IMAGE to ::buildImageActions,
        TargetKind.REGION to ::buildImageActions,
        TargetKind.FILE to ::buildFileActions,
    )

    fun buildActions(host: ActionHost, selection: List<Target>, hasAssistant: Boolean): List<PointerAction> {
        val actions = selection.singleOrNull()
            ?.let { BY_KIND.getValue(it.kind)(host, it) }
            ?: buildGroupActions(host, selection)
        return actions + listOfNotNull(buildAskAction(host, selection).takeIf { hasAssistant })
    }

    private fun buildTextActions(host: ActionHost, target: Target): List<PointerAction> {
        val text = target.text.orEmpty()
        val fixed = listOfNotNull(
            action(host, R.string.action_copy) { copyText(it, text) },
            startIfAny(host, R.string.action_search, Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, text)),
            startOrWeb(host, R.string.action_translate, Intent(Intent.ACTION_TRANSLATE).putExtra(Intent.EXTRA_TEXT, text), buildTranslateUri(text)),
            startOrWeb(host, R.string.action_define, Intent(Intent.ACTION_DEFINE).putExtra(Intent.EXTRA_TEXT, text), buildDictionaryUri(text)),
            action(host, R.string.action_share) { share(it, buildTextShare(text)) },
        )
        return fixed + buildProcessTextActions(host, text)
    }

    private fun buildLinkActions(host: ActionHost, target: Target): List<PointerAction> {
        val url = target.url ?: target.text.orEmpty()
        val view = Intent(Intent.ACTION_VIEW, TargetFinder.parseLink(url))
        return listOfNotNull(
            startIfAny(host, R.string.action_open, view),
            action(host, R.string.action_copy_link) { copyText(it, url) },
            action(host, R.string.action_share) { share(it, buildTextShare(url)) },
        ) + listOfNotNull(target.text?.takeIf { it != url }?.let { text ->
            action(host, R.string.action_copy) { copyText(it, text) }
        })
    }

    private fun buildImageActions(host: ActionHost, target: Target): List<PointerAction> {
        val recognize = Intent(ACTION_SELECT_TEXT).setDataAndType(PROBE_IMAGE_URI, IMAGE_MIME)
        return listOfNotNull(
            action(host, R.string.action_copy) { withImage(it, target, it::clipImage) { uri -> copyImage(it, uri) } },
            recognize.takeIf { isResolvable(host, it) }?.let {
                action(host, R.string.action_find_text) { h ->
                    withImage(h, target) { uri -> start(h, buildSelectTextIntent(uri)) }
                }
            },
            buildSearchImageAction(host, target),
            action(host, R.string.action_save) { saveImage(it, target) },
            action(host, R.string.action_share) {
                withImage(it, target) { uri -> share(it, buildImageShare(uri)) }
            },
        )
    }

    /** Lens when an app has it, else the browser with the picture on the clipboard ([ImageSearch]). */
    private fun buildSearchImageAction(host: ActionHost, target: Target): PointerAction {
        val lens = ImageSearch.findLens(host.activity.packageManager)
        return action(host, R.string.action_search_image) { h ->
            lens?.let { component ->
                withImage(h, target) { uri -> start(h, buildImageShare(uri).setComponent(component)) }
            } ?: withImage(h, target, h::clipImage) { uri -> searchImageOnWeb(h, uri) }
        }
    }

    /** The clip is set once the browser has the focus, so the page can read it. */
    private fun searchImageOnWeb(host: ActionHost, uri: Uri) {
        host.showMessage(R.string.search_image_paste)
        start(host, Intent(Intent.ACTION_VIEW, ImageSearch.webUri))
        ClipboardWriter.setAfterClose(host.activity, buildImageClip(host, uri))
    }

    private fun buildFileActions(host: ActionHost, target: Target): List<PointerAction> {
        val uri = target.uri ?: return emptyList()
        val type = target.mimeType ?: host.activity.contentResolver.getType(uri)
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return listOf(
            action(host, R.string.action_open_with) { start(it, Intent.createChooser(view, null)) },
            action(host, R.string.action_share) { share(it, send) },
            action(host, R.string.action_copy) { copyUri(it, uri) },
        )
    }

    /** Several picks: their texts together, and sharing them. */
    private fun buildGroupActions(host: ActionHost, selection: List<Target>): List<PointerAction> {
        val text = selection.mapNotNull { it.text ?: it.url }.joinToString("\n")
        if (text.isEmpty()) return emptyList()
        return listOf(
            action(host, R.string.action_copy_all) { copyText(it, text) },
            action(host, R.string.action_share) { share(it, buildTextShare(text)) },
        )
    }

    private fun buildAskAction(host: ActionHost, selection: List<Target>): PointerAction =
        action(host, R.string.action_ask) { it.openAssistant(selection) }

    /** Every app that offers to work on selected text (dictionaries, translators), as in a text menu. */
    private fun buildProcessTextActions(host: ActionHost, text: String): List<PointerAction> {
        val pm = host.activity.packageManager
        val query = Intent(Intent.ACTION_PROCESS_TEXT).setType(TEXT_MIME)
        return pm.queryIntentActivities(query, PackageManager.ResolveInfoFlags.of(0)).map { info ->
            val component = ComponentName(info.activityInfo.packageName, info.activityInfo.name)
            val intent = Intent(query).setComponent(component)
                .putExtra(Intent.EXTRA_PROCESS_TEXT, text)
                .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
            PointerAction(info.loadLabel(pm)) { start(it, intent) }
        }
    }

    private fun action(host: ActionHost, resId: Int, run: (ActionHost) -> Unit): PointerAction =
        PointerAction(host.activity.getText(resId), run)

    private fun startIfAny(host: ActionHost, resId: Int, intent: Intent): PointerAction? =
        intent.takeIf { isResolvable(host, it) }?.let { action(host, resId) { h -> start(h, it) } }

    /** The app for [intent] when there is one, else [webUri] in the browser: the action is always on the bar. */
    private fun startOrWeb(host: ActionHost, resId: Int, intent: Intent, webUri: Uri): PointerAction {
        val chosen = intent.takeIf { isResolvable(host, it) } ?: Intent(Intent.ACTION_VIEW, webUri)
        return action(host, resId) { h -> start(h, chosen) }
    }

    /** Into the language of the device, from whatever the text is in. */
    private fun buildTranslateUri(text: String): Uri =
        Uri.parse(TRANSLATE_URL).buildUpon()
            .appendQueryParameter("sl", "auto")
            .appendQueryParameter("tl", findDeviceLanguage())
            .appendQueryParameter("text", text)
            .appendQueryParameter("op", "translate")
            .build()

    /** Wiktionary in the language of the device; its search opens the entry when the word has one. */
    private fun buildDictionaryUri(text: String): Uri =
        Uri.parse(DICTIONARY_URL.format(Locale.ROOT, findDeviceLanguage())).buildUpon()
            .appendQueryParameter("search", text.trim())
            .build()

    /** "pt" for pt-BR; the tag, not Locale.language, which still says "in" for Indonesian. */
    private fun findDeviceLanguage(): String = Locale.getDefault().toLanguageTag().substringBefore('-')

    private fun isResolvable(host: ActionHost, intent: Intent): Boolean =
        host.activity.packageManager
            .queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            .isNotEmpty()

    private fun start(host: ActionHost, intent: Intent) {
        try {
            host.activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            host.close()
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No app took $intent", e)
            host.showMessage(R.string.failed)
        }
    }

    private fun share(host: ActionHost, intent: Intent) = start(host, Intent.createChooser(intent, null))

    private fun buildTextShare(text: String): Intent =
        Intent(Intent.ACTION_SEND).setType(TEXT_MIME).putExtra(Intent.EXTRA_TEXT, text)

    private fun buildSelectTextIntent(uri: Uri): Intent =
        Intent(ACTION_SELECT_TEXT).setDataAndType(uri, IMAGE_MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .apply { clipData = ClipData.newRawUri(null, uri) }

    private fun buildImageShare(uri: Uri): Intent = buildImageIntent(Intent(Intent.ACTION_SEND), uri)

    private fun buildImageIntent(base: Intent, uri: Uri): Intent =
        Intent(base).setType(IMAGE_MIME)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .apply { clipData = ClipData.newRawUri(null, uri) }

    private fun copyText(host: ActionHost, text: String) =
        copyClip(host, ClipData.newPlainText(host.activity.getText(R.string.app_name), text))

    private fun copyUri(host: ActionHost, uri: Uri) =
        copyClip(
            host,
            ClipData.newUri(host.activity.contentResolver, host.activity.getText(R.string.app_name), uri),
            ClipboardWriter::setNow,
        )

    private fun copyImage(host: ActionHost, uri: Uri) = copyClip(host, buildImageClip(host, uri))

    /** The type said outright: the uri carries another user, so the resolver is not asked for it. */
    private fun buildImageClip(host: ActionHost, uri: Uri): ClipData =
        ClipData(ClipDescription(host.activity.getText(R.string.image_label), arrayOf(IMAGE_MIME)), ClipData.Item(uri))

    /** Set after the window closes by default ([ClipboardWriter]), so the app below may read it. */
    private fun copyClip(
        host: ActionHost,
        clip: ClipData,
        set: (Context, ClipData) -> Unit = ClipboardWriter::setAfterClose,
    ) {
        set(host.activity, clip)
        host.showMessage(R.string.copied)
        host.close()
    }

    private fun saveImage(host: ActionHost, target: Target) {
        val bitmap = host.cropImage(target)
        val isSaved = bitmap != null && ImageStore.saveToPictures(host.activity, bitmap)
        if (!isSaved) return host.showMessage(R.string.failed)
        host.showMessage(R.string.saved)
        host.close()
    }

    /**
     * Runs [then] with a readable uri of the target's image, written by [store] (the cache for apps, MediaStore
     * for the clipboard), or says it failed.
     */
    private fun withImage(
        host: ActionHost,
        target: Target,
        store: (Bitmap) -> Uri? = host::shareImage,
        then: (Uri) -> Unit,
    ) {
        val uri = host.cropImage(target)?.let(store)
        uri?.let(then) ?: host.showMessage(R.string.failed)
    }
}
