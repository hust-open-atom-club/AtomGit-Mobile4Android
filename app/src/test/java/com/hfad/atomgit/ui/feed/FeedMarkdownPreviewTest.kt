package com.hfad.atomgit.ui.feed

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedMarkdownPreviewTest {
    @Test
    fun commentEmphasisBecomesStyledTextWithoutMarkdownMarkers() {
        val preview = feedMarkdownPreview("评论 **Markdown** 检查：")

        assertEquals("评论 Markdown 检查：", preview.text)
        assertTrue(preview.spanStyles.any {
            it.item.fontWeight == FontWeight.Bold && preview.text.substring(it.start, it.end) == "Markdown"
        })
    }

    @Test
    fun inlineCodePreservesLiteralMarkdownWhileOtherStylesAreRendered() {
        val preview = feedMarkdownPreview("*重点* ~~旧内容~~ `**literal**`")

        assertTrue(preview.text.contains("重点"))
        assertTrue(preview.text.contains("旧内容"))
        assertTrue(preview.text.contains("**literal**"))
        assertFalse(preview.text.contains('`'))
        assertTrue(preview.spanStyles.any { it.item.fontStyle == FontStyle.Italic })
        assertTrue(preview.spanStyles.any { it.item.textDecoration == TextDecoration.LineThrough })
        assertTrue(preview.spanStyles.any { it.item.fontFamily == FontFamily.Monospace })
    }

    @Test
    fun paragraphsAndListsKeepLineBreaksWithoutDroppingLaterContent() {
        val preview = feedMarkdownPreview("第一段\n\n1. 列表一\n2. **列表二**\n\n后续段落")

        assertEquals("第一段\n1. 列表一\n2. 列表二\n后续段落", preview.text)
    }

    @Test
    fun linksAndImagesUseLabelsAndDoNotInterceptTheFeedRowClick() {
        val preview = feedMarkdownPreview("[**链接**](https://example.com) ![示意图](https://example.com/image.png)")

        assertEquals("链接 示意图", preview.text)
        assertTrue(preview.getLinkAnnotations(0, preview.length).isEmpty())
        assertFalse(preview.text.contains("https://"))
    }

    @Test
    fun headingsAndFencedCodeKeepReadableContent() {
        val preview = feedMarkdownPreview("# **标题**\n\n```kotlin\nval value = 1\n```\n\n末段")

        assertEquals("标题\nval value = 1\n末段", preview.text)
        assertTrue(preview.spanStyles.any { it.item.fontFamily == FontFamily.Monospace })
    }

    @Test
    fun escapedAndUnclosedMarkersRemainLiteralText() {
        assertEquals("**不是加粗**", feedMarkdownPreview("\\*\\*不是加粗\\*\\*").text)
        assertEquals("**未闭合", feedMarkdownPreview("**未闭合").text)
        assertEquals("", feedMarkdownPreview("  \n ").text)
    }

    @Test
    fun markdownCommentKeepsFourContentLinesForPreviewOverflowDetection() {
        val preview = feedMarkdownPreview(
            "评论 **Markdown** 检查：\n\n1. 列表项一\n2. 列表项二\n\n`inline code` 与 [链接](https://atomgit.com)",
        )

        val lines = preview.text.lines()
        assertEquals(4, lines.size)
        assertEquals("评论 Markdown 检查：", lines[0])
        assertEquals("1. 列表项一", lines[1])
        assertEquals("2. 列表项二", lines[2])
        assertTrue(lines[3].contains("inline code"))
        assertTrue(lines[3].contains("链接"))
    }

    @Test
    fun explicitMarkdownLineBreakRemainsVisible() {
        assertEquals("第一行\n第二行", feedMarkdownPreview("第一行  \n第二行").text)
    }
}
