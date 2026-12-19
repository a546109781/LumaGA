package com.bugenzhao.mnga.ui.post

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import com.bugenzhao.mnga.protos.datamodel.PostContent
import com.bugenzhao.mnga.protos.datamodel.Span
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PostPreviewTest {

    private val labels = PostPreviewLabels()

    private fun plain(text: String): Span =
        Span.newBuilder().setPlain(Span.Plain.newBuilder().setText(text)).build()

    private fun br(): Span =
        Span.newBuilder().setBreakLine(Span.BreakLine.getDefaultInstance()).build()

    private fun sticker(name: String): Span =
        Span.newBuilder().setSticker(Span.Sticker.newBuilder().setName(name)).build()

    private fun tagged(
        tag: String,
        spans: List<Span> = emptyList(),
        attributes: List<String> = emptyList(),
        complexAttributes: List<String> = emptyList(),
    ): Span = Span.newBuilder().setTagged(
        Span.Tagged.newBuilder()
            .setTag(tag)
            .addAllAttributes(attributes)
            .addAllComplexAttributes(complexAttributes)
            .addAllSpans(spans)
    ).build()

    private fun content(vararg spans: Span): PostContent =
        PostContent.newBuilder().addAllSpans(spans.toList()).build()

    @Test
    fun replacesReplyReferenceAndQuoteWithBoldQuotedContent() {
        val replyHeader = tagged(
            "b",
            spans = listOf(
                plain("Reply to "),
                tagged(
                    "pid",
                    spans = listOf(plain("Reply")),
                    attributes = listOf("814700855", "43588201", "1"),
                ),
                plain(" Post by "),
                tagged(
                    "uid",
                    spans = listOf(plain("TopazCrusader")),
                    attributes = listOf("60497535"),
                ),
                plain(" (2025-03-20 15:57)"),
            ),
        )
        val quote = tagged("quote", spans = listOf(plain("quoted text")))

        val result = buildPostPreview(
            content(replyHeader, plain("、"), br(), plain("正文 "), quote, br(), plain("结束")),
            labels,
        )
        val preview = result.annotated

        assertEquals("[引用内容]、\n正文 [引用内容]\n结束", preview.text)
        val quotedStyles = preview.spanStyles.filter {
            preview.text.substring(it.start, it.end) == "[引用内容]"
        }
        assertEquals(2, quotedStyles.size)
        assertTrue(quotedStyles.all { it.item.fontWeight == FontWeight.Bold })
    }

    @Test
    fun collapsesMediaAndBlockTagsToBoldPlaceholders() {
        val result = buildPostPreview(
            content(
                plain("看"),
                tagged("img", spans = listOf(plain("https://img.nga.cn/a.png"))),
                tagged("album", spans = listOf(tagged("img", spans = listOf(plain("x.png"))))),
                sticker("ac:偷笑"),
                tagged("flash", attributes = listOf("audio"), spans = listOf(plain("a.mp3"))),
                tagged("flash", attributes = listOf("video"), spans = listOf(plain("a.mp4"))),
                tagged("attach", spans = listOf(plain("f.zip"))),
                tagged("collapse", spans = listOf(plain("hidden")), attributes = listOf("标题")),
                tagged("crypt", spans = listOf(plain("ciphertext"))),
                tagged("dice", spans = listOf(plain("d100"))),
            ),
            labels,
        )
        val preview = result.annotated

        assertEquals(
            "看[图片][图片][表情][音频][视频][附件][折叠的内容][加密内容][骰子]",
            preview.text,
        )
        // The sticker renders as inline content instead of a text placeholder.
        assertEquals(mapOf("stk-0" to "ac|偷笑"), result.stickers)

        val placeholders = preview.spanStyles.filter {
            preview.text.substring(it.start, it.end) != "[表情]" &&
                preview.text.substring(it.start, it.end).startsWith("[")
        }
        assertEquals(8, placeholders.size)
        assertTrue(placeholders.all { it.item.fontWeight == FontWeight.Bold })
    }

    @Test
    fun rendersUnknownStickersAsFallbackText() {
        val result = buildPostPreview(content(sticker("legacy:smile")), labels)

        assertEquals("[🐶legacy:smile]", result.annotated.text)
        assertTrue(result.stickers.isEmpty())
    }

    @Test
    fun rendersInlineFormattingWithoutFontSizeChanges() {
        val preview = buildPostPreview(
            content(
                plain("a"),
                tagged("b", spans = listOf(plain("粗体"))),
                tagged("color", attributes = listOf("red"), spans = listOf(plain("红字"))),
                tagged("i", spans = listOf(plain("斜体"))),
                tagged("u", spans = listOf(plain("下划线"))),
                tagged("del", spans = listOf(plain("删除线"))),
                tagged(
                    "size",
                    attributes = listOf("150%"),
                    spans = listOf(
                        tagged("color", attributes = listOf("blue"), spans = listOf(plain("大号"))),
                    ),
                ),
            ),
            labels,
        ).annotated

        assertEquals("a粗体红字斜体下划线删除线大号", preview.text)
        val styles = preview.spanStyles
        fun styleOf(text: String) = styles.first {
            preview.text.substring(it.start, it.end) == text
        }.item
        assertEquals(FontWeight.Bold, styleOf("粗体").fontWeight)
        assertEquals(Color(0xFFDD0000), styleOf("红字").color)
        assertEquals(FontStyle.Italic, styleOf("斜体").fontStyle)
        assertEquals(TextDecoration.Underline, styleOf("下划线").textDecoration)
        assertEquals(TextDecoration.LineThrough, styleOf("删除线").textDecoration)
        assertEquals(Color(0xFF0066BB), styleOf("大号").color)
        assertTrue(styles.all { it.item.fontSize == TextUnit.Unspecified })
    }

    @Test
    fun mergesNestedInlineStylesOnLeafText() {
        val preview = buildPostPreview(
            content(
                tagged(
                    "color",
                    attributes = listOf("red"),
                    spans = listOf(tagged("b", spans = listOf(plain("重点")))),
                ),
            ),
            labels,
        ).annotated

        assertEquals("重点", preview.text)
        val style = preview.spanStyles.single().item
        assertEquals(FontWeight.Bold, style.fontWeight)
        assertEquals(Color(0xFFDD0000), style.color)
    }

    @Test
    fun appliesNamedColorsIncludingNeutralAndCssNames() {
        val preview = buildPostPreview(
            content(
                tagged("color", attributes = listOf("silver"), spans = listOf(plain("银"))),
                tagged("color", attributes = listOf("gold"), spans = listOf(plain("金"))),
                tagged("color", attributes = listOf("#444444"), spans = listOf(plain("深灰"))),
                tagged(
                    "style",
                    complexAttributes = listOf("color", "#ff0000"),
                    spans = listOf(plain("样式红")),
                ),
            ),
            labels,
        ).annotated

        assertEquals("银金深灰样式红", preview.text)
        val styles = preview.spanStyles
        fun styleOf(text: String) = styles.first {
            preview.text.substring(it.start, it.end) == text
        }.item
        assertEquals(Color(0xFF888888), styleOf("银").color)
        assertEquals(Color(0xFFFFD700), styleOf("金").color)
        assertEquals(Color(0xFF444444), styleOf("深灰").color)
        assertEquals(Color(0xFFFF0000), styleOf("样式红").color)
    }

    @Test
    fun trimsLeadingAndCollapsesBreakLines() {
        val preview = buildPostPreview(
            content(br(), br(), plain("  开头"), br(), br(), plain("第二行"), br(), br()),
            labels,
        ).annotated

        assertEquals("开头\n第二行", preview.text)
    }

    @Test
    fun rendersListMarkersAndInlineLinkLabels() {
        val preview = buildPostPreview(
            content(
                tagged("list", spans = listOf(plain("[*]甲"), br(), plain("[*]乙"))),
                plain(" "),
                tagged(
                    "url",
                    attributes = listOf("https://example.com"),
                    spans = listOf(plain("链接")),
                ),
                tagged("at", attributes = listOf("某人")),
                tagged("uid", attributes = listOf("42"), spans = listOf(plain("用户"))),
            ),
            labels,
        ).annotated

        assertEquals("• 甲\n• 乙 链接@某人用户", preview.text)
    }
}
