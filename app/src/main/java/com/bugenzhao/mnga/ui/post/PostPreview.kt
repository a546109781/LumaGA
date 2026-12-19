package com.bugenzhao.mnga.ui.post

import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.bugenzhao.mnga.protos.datamodel.PostContent
import com.bugenzhao.mnga.protos.datamodel.Span
import com.bugenzhao.mnga.util.L
import com.bugenzhao.mnga.util.Stickers

/** Plain labels wrapping block-level tags in a compact post preview. */
internal data class PostPreviewLabels(
    val quoted: String = "引用内容",
    val image: String = "图片",
    val sticker: String = "表情",
    val video: String = "视频",
    val audio: String = "音频",
    val attachment: String = "附件",
    val collapsed: String = "折叠的内容",
    val encrypted: String = "加密内容",
    val dice: String = "骰子",
)

/**
 * Simplified one-text preview of a post's rich content: media/block tags
 * collapse to bold placeholders (`[引用内容]`, `[图片]`, ...), inline
 * formatting keeps its style, colors are applied as-is, and stickers render as
 * inline images. Font-size tags are ignored so the preview stays on the row's
 * typography.
 */
@Composable
fun PostPreview(
    content: PostContent,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Color.Unspecified,
    maxLines: Int = 3,
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    val context = LocalContext.current
    val linkColor = MaterialTheme.colorScheme.primary
    val labels = remember(context) {
        PostPreviewLabels(
            quoted = L.str(context, "Quoted Content"),
            image = L.str(context, "Image"),
            sticker = L.str(context, "Sticker"),
            video = L.str(context, "Video"),
            audio = L.str(context, "Audio"),
            attachment = L.str(context, "Attachment"),
            collapsed = L.str(context, "Collapsed Content"),
            encrypted = L.str(context, "Encrypted Content"),
            dice = L.str(context, "Dice"),
        )
    }
    val preview = remember(content, labels, linkColor) {
        buildPostPreview(content, labels, linkColor)
    }
    val baseFontSize = style.fontSize.takeIf { it != TextUnit.Unspecified } ?: 14.sp
    val stickerSize = baseFontSize * 1.5f
    val stickerSizeDp = with(LocalDensity.current) { stickerSize.toDp() }
    val inlineContent = remember(preview.stickers, stickerSize, stickerSizeDp) {
        preview.stickers.mapValues { (_, name) ->
            InlineTextContent(
                Placeholder(
                    width = stickerSize,
                    height = stickerSize,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                )
            ) {
                StickerImage(name = name, size = stickerSizeDp)
            }
        }
    }
    Text(
        text = preview.annotated,
        modifier = modifier,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = overflow,
        inlineContent = inlineContent,
    )
}

internal class PostPreviewResult(
    val annotated: AnnotatedString,
    /** Inline sticker content ids -> normalized sticker names (`ac|偷笑`). */
    val stickers: Map<String, String>,
)

internal fun buildPostPreview(
    content: PostContent,
    labels: PostPreviewLabels = PostPreviewLabels(),
    linkColor: Color = Color.Unspecified,
): PostPreviewResult = PreviewRenderer(labels, linkColor).render(content)

private data class PreviewStyle(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val color: Color = Color.Unspecified,
) {
    fun toSpanStyle(): SpanStyle = SpanStyle(
        color = color,
        fontWeight = if (bold) FontWeight.Bold else null,
        fontStyle = if (italic) FontStyle.Italic else null,
        textDecoration = when {
            underline && strikethrough ->
                TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
            underline -> TextDecoration.Underline
            strikethrough -> TextDecoration.LineThrough
            else -> null
        },
    )
}

private class PreviewRenderer(
    private val labels: PostPreviewLabels,
    private val linkColor: Color,
) {
    private val out = AnnotatedString.Builder()
    private val stickers = linkedMapOf<String, String>()
    private var hasOutput = false
    private var pendingNewline = false

    fun render(content: PostContent): PostPreviewResult {
        content.spansList.forEach { renderSpan(it, PreviewStyle()) }
        return PostPreviewResult(out.toAnnotatedString(), stickers.toMap())
    }

    private fun renderSpan(span: Span, style: PreviewStyle) {
        when {
            span.hasPlain() -> renderPlain(span.plain.text, style)
            span.hasBreakLine() -> newline()
            span.hasSticker() -> renderSticker(span.sticker, style)
            span.hasTagged() -> renderTagged(span.tagged, style)
        }
    }

    private fun renderSticker(sticker: Span.Sticker, style: PreviewStyle) {
        val name = sticker.name.replace(':', '|')
        if (name in Stickers.all) {
            emitPendingNewline()
            val id = "stk-${stickers.size}"
            stickers[id] = name
            out.appendInlineContent(id, "[${labels.sticker}]")
            hasOutput = true
        } else {
            appendText("[🐶" + sticker.name + "]", style.copy(bold = true))
        }
    }

    private fun renderChildren(tagged: Span.Tagged, style: PreviewStyle) {
        tagged.spansList.forEach { renderSpan(it, style) }
    }

    private fun renderPlain(text: String, style: PreviewStyle) {
        // `[*]` list markers are plain text in the parsed span tree.
        val segments = text.split("[*]")
        segments.forEachIndexed { index, segment ->
            if (index > 0) {
                newline()
                appendText("• ", style)
            }
            appendText(segment, style)
        }
    }

    private fun appendText(text: String, style: PreviewStyle) {
        if (text.isEmpty()) return
        val lines = text.split('\n')
        lines.forEachIndexed { index, line ->
            if (index > 0) newline()
            appendPart(line, style)
        }
    }

    private fun appendPart(part: String, style: PreviewStyle) {
        if (part.isEmpty()) return
        val chunk = if (hasOutput) part else part.trimStart()
        if (chunk.isEmpty()) return
        emitPendingNewline()
        out.withStyle(style.toSpanStyle()) { append(chunk) }
        hasOutput = true
    }

    private fun emitPendingNewline() {
        if (pendingNewline) {
            out.append('\n')
            pendingNewline = false
        }
    }

    private fun placeholder(label: String, style: PreviewStyle) {
        appendText("[$label]", style.copy(bold = true))
    }

    private fun newline() {
        if (hasOutput) pendingNewline = true
    }

    private fun linkStyle(style: PreviewStyle): PreviewStyle =
        if (linkColor == Color.Unspecified) style else style.copy(color = linkColor)

    private fun renderTagged(tagged: Span.Tagged, style: PreviewStyle) {
        when (tagged.tag) {
            "quote" -> placeholder(labels.quoted, style)
            "img", "album", "noimg" -> placeholder(labels.image, style)
            "attach" -> placeholder(labels.attachment, style)
            "collapse" -> placeholder(labels.collapsed, style)
            "crypt" -> placeholder(labels.encrypted, style)
            "dice" -> placeholder(labels.dice, style)
            "flash" -> {
                val isAudio = tagged.attributesList.firstOrNull().equals("audio", ignoreCase = true)
                placeholder(if (isAudio) labels.audio else labels.video, style)
            }
            "bili", "bilibili" -> placeholder(labels.video, style)
            "b", "title" -> {
                if (isReplyToHeader(tagged)) {
                    placeholder(labels.quoted, style)
                } else {
                    renderChildren(tagged, style.copy(bold = true))
                }
            }
            "color" -> renderChildren(
                tagged,
                style.copy(color = previewColor(tagged.attributesList.firstOrNull()) ?: style.color),
            )
            "style" -> {
                val parsed = parseNgaStyle(tagged.complexAttributesList)
                renderChildren(tagged, style.copy(color = parsed.color ?: style.color))
            }
            "i" -> renderChildren(tagged, style.copy(italic = true))
            "u" -> renderChildren(tagged, style.copy(underline = true))
            "del" -> renderChildren(tagged, style.copy(strikethrough = true))
            "url", "tid" -> renderChildren(tagged, linkStyle(style))
            "uid" -> if (tagged.spansCount > 0) {
                renderChildren(tagged, linkStyle(style))
            } else {
                tagged.attributesList.firstOrNull()?.let { appendText(it, linkStyle(style)) }
            }
            "at" -> tagged.attributesList.firstOrNull()?.let {
                appendText("@$it", linkStyle(style))
            }
            "pid" -> placeholder(labels.quoted, style)
            "h", "headline" -> {
                renderChildren(tagged, style.copy(bold = true))
                newline()
            }
            "_divider" -> {
                renderChildren(tagged, style.copy(bold = true))
                newline()
            }
            "_mnga" -> {}
            else -> renderChildren(tagged, style)
        }
    }

    private fun isReplyToHeader(tagged: Span.Tagged): Boolean {
        val first = tagged.spansList.firstOrNull()
            ?.takeIf { it.hasPlain() }
            ?.plain
            ?.text
            ?.trimStart()
            ?: return false
        return first.startsWith("Reply to")
    }

    private fun previewColor(raw: String?): Color? = raw?.let(::parseNgaColor)
}
