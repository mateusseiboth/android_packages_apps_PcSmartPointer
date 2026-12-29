package org.lineageos.pcsmartpointer

import android.app.assist.AssistContent
import android.app.assist.AssistStructure
import android.app.assist.AssistStructure.ViewNode
import android.app.contextualsearch.ContextualSearchState
import android.graphics.Matrix
import android.graphics.RectF
import android.net.Uri
import android.util.Patterns
import android.view.View

/**
 * Turns what the contextual search service collected from the windows on screen (their view trees, as
 * autofill and assistants see them) into [Target]s with screen bounds.
 *
 * A node's left/top are relative to its parent's content, which its parent scrolls; the window's
 * left/top are on the screen. Translations (animations, scrolling containers that move children) come in
 * the node's matrix; only its translation part is applied, scaled or rotated views are rare on a desktop.
 */
object TargetFinder {

    /** The first rule that matches a node gives its kind; nodes no rule matches are skipped. */
    private val KIND_RULES: List<Pair<TargetKind, (ViewNode) -> Boolean>> = listOf(
        TargetKind.LINK to ::isLink,
        TargetKind.IMAGE to ::isImage,
        TargetKind.TEXT to ::hasText,
    )

    private val IMAGE_CLASSES = setOf(
        "android.widget.ImageView",
        "android.widget.ImageButton",
        "androidx.appcompat.widget.AppCompatImageView",
        "com.google.android.material.imageview.ShapeableImageView",
    )

    private val FILE_SCHEMES = setOf("content", "file")

    fun findTargets(state: ContextualSearchState): List<Target> {
        val placed = state.structure?.let(::findPlacedTargets).orEmpty()
        val described = state.content?.let(::findDescribedTargets).orEmpty()
        return placed + described
    }

    private fun findPlacedTargets(structure: AssistStructure): List<Target> {
        val targets = mutableListOf<Target>()
        for (i in 0 until structure.windowNodeCount) {
            val window = structure.getWindowNodeAt(i)
            val root = window.rootViewNode ?: continue
            collect(root, window.left.toFloat(), window.top.toFloat(), targets)
        }
        return targets
    }

    private fun collect(node: ViewNode, parentX: Float, parentY: Float, out: MutableList<Target>) {
        if (node.visibility != View.VISIBLE || node.isAssistBlocked) return
        val left = parentX + node.left + translationOf(node.transformation, Matrix.MTRANS_X)
        val top = parentY + node.top + translationOf(node.transformation, Matrix.MTRANS_Y)
        val bounds = RectF(left, top, left + node.width, top + node.height)
        buildTarget(node, bounds)?.let(out::add)
        val childX = left - node.scrollX
        val childY = top - node.scrollY
        for (i in 0 until node.childCount) {
            collect(node.getChildAt(i), childX, childY, out)
        }
    }

    private fun translationOf(matrix: Matrix?, index: Int): Float {
        val values = FloatArray(9)
        matrix?.getValues(values) ?: return 0f
        return values[index]
    }

    private fun buildTarget(node: ViewNode, bounds: RectF): Target? {
        if (bounds.isEmpty) return null
        val kind = KIND_RULES.firstOrNull { (_, matches) -> matches(node) }?.first ?: return null
        return Target(kind = kind, bounds = bounds, text = readText(node), url = readUrl(node))
    }

    /** The page the app shows and the files it has open, which it may say without a place on screen. */
    private fun findDescribedTargets(content: AssistContent): List<Target> {
        val page = content.webUri?.let { Target(TargetKind.LINK, RectF(), url = it.toString()) }
        val clip = content.clipData ?: return listOfNotNull(page)
        val files = (0 until clip.itemCount)
            .mapNotNull { clip.getItemAt(it).uri }
            .filter { it.scheme in FILE_SCHEMES }
            .map { Target(TargetKind.FILE, RectF(), uri = it, mimeType = clip.description.getMimeType(0)) }
        return listOfNotNull(page) + files
    }

    private fun readText(node: ViewNode): String? =
        node.text?.toString()?.takeIf { it.isNotBlank() }
            ?: node.contentDescription?.toString()?.takeIf { it.isNotBlank() }

    private fun readUrl(node: ViewNode): String? =
        readHref(node) ?: readText(node)?.trim()?.takeIf(::isUrl)

    private fun readHref(node: ViewNode): String? =
        node.htmlInfo?.attributes?.firstOrNull { it.first == "href" }?.second

    private fun isUrl(text: String): Boolean = Patterns.WEB_URL.matcher(text).matches()

    private fun isLink(node: ViewNode): Boolean =
        node.htmlInfo?.tag == "a" || readText(node)?.trim()?.let(::isUrl) == true

    private fun isImage(node: ViewNode): Boolean =
        node.htmlInfo?.tag == "img" || node.className in IMAGE_CLASSES

    private fun hasText(node: ViewNode): Boolean = readText(node) != null

    /** A link without a scheme ("example.com") opens as https. */
    fun parseLink(url: String): Uri =
        Uri.parse(url).takeIf { it.scheme != null } ?: Uri.parse("https://$url")
}
