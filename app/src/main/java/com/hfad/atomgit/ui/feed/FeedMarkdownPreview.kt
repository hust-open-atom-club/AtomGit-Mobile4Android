package com.hfad.atomgit.ui.feed

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.hfad.atomgit.ui.theme.AccentBlueBright
import com.mikepenz.markdown.annotator.DefaultAnnotatorSettings
import com.mikepenz.markdown.annotator.buildMarkdownAnnotatedString
import com.mikepenz.markdown.model.markdownAnnotator
import org.intellij.markdown.MarkdownElementTypes as Elements
import org.intellij.markdown.MarkdownTokenTypes as Tokens
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.MarkdownParser

@Composable
internal fun FeedMarkdownPreview(content: String, onReadMore: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    val codeStyle = SpanStyle(
        fontFamily = FontFamily.Monospace,
        background = MaterialTheme.colorScheme.surfaceVariant,
    )
    val preview = remember(content, codeStyle) { feedMarkdownPreview(content, codeStyle) }
    var overflowing by remember(preview) { mutableStateOf(false) }
    val fading = overflowing && onReadMore != null
    if (preview.isNotBlank()) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = preview,
                modifier = Modifier.fillMaxWidth().drawWithCache {
                    val fade = Brush.verticalGradient(
                        0f to colors.surface.copy(alpha = 0f),
                        0.35f to colors.surface.copy(alpha = 0f),
                        0.75f to colors.surface.copy(alpha = 0.8f),
                        1f to colors.surface,
                    )
                    onDrawWithContent {
                        drawContent()
                        if (fading) drawRect(fade)
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = if (onReadMore != null) TextOverflow.Clip else TextOverflow.Ellipsis,
                onTextLayout = { overflowing = it.hasVisualOverflow },
            )
            if (fading) {
                TextButton(
                    onClick = onReadMore,
                    modifier = Modifier.height(32.dp),
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = if (colors.surface.luminance() < 0.5f) AccentBlueBright else colors.primary,
                    ),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text("阅读更多 ›", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

internal fun feedMarkdownPreview(
    raw: String,
    codeStyle: SpanStyle = SpanStyle(fontFamily = FontFamily.Monospace),
): AnnotatedString {
    val content = raw.trim()
    val root = MarkdownParser(GFMFlavourDescriptor()).buildMarkdownTreeFromString(content)
    val settings = DefaultAnnotatorSettings(
        linkTextSpanStyle = TextLinkStyles(),
        codeSpanStyle = codeStyle,
        annotator = markdownAnnotator { text, node ->
            if (node.type == Elements.IMAGE) {
                val alt = imageText(node)
                    ?.getTextInNode(text)?.toString()?.removeSurrounding("[", "]")
                append(alt?.takeIf { it.isNotBlank() } ?: "图片")
                true
            } else false
        },
    )
    val styled = buildAnnotatedString {
        var lastSeparator = -1
        fun separate(character: Char) {
            if (length > 0 && length != lastSeparator) {
                append(character)
                lastSeparator = length
            }
        }
        fun appendNode(node: ASTNode) {
            when (node.type) {
                Elements.MARKDOWN_FILE, Elements.ORDERED_LIST, Elements.UNORDERED_LIST,
                Elements.LIST_ITEM, Elements.BLOCK_QUOTE,
                Elements.ATX_1, Elements.ATX_2, Elements.ATX_3,
                Elements.ATX_4, Elements.ATX_5, Elements.ATX_6,
                Elements.SETEXT_1, Elements.SETEXT_2 -> {
                    separate('\n')
                    node.children.forEach(::appendNode)
                    separate('\n')
                }
                Elements.PARAGRAPH, Tokens.ATX_CONTENT, Tokens.SETEXT_CONTENT -> {
                    buildMarkdownAnnotatedString(content, node, settings)
                    separate('\n')
                }
                Elements.CODE_FENCE, Elements.CODE_BLOCK -> {
                    separate('\n')
                    withStyle(codeStyle) {
                        node.children.filter { it.type == Tokens.CODE_FENCE_CONTENT || it.type == Tokens.CODE_LINE }
                            .forEach {
                                append(it.getTextInNode(content))
                                separate('\n')
                            }
                    }
                }
                Tokens.LIST_BULLET -> {
                    append("• ")
                    lastSeparator = length
                }
                Tokens.LIST_NUMBER -> {
                    append(node.getTextInNode(content).toString().trimEnd())
                    append(' ')
                    lastSeparator = length
                }
                Tokens.EOL -> separate('\n')
                Tokens.WHITE_SPACE -> separate(' ')
                else -> buildMarkdownAnnotatedString(content, listOf(node), settings)
            }
        }
        appendNode(root)
    }
    val preview = styled.subSequence(0, styled.text.trimEnd().length)
    // 摘要保留文字样式，点击仍进入动态关联事项
    return AnnotatedString(preview.text, spanStyles = preview.spanStyles)
}

private fun imageText(node: ASTNode): ASTNode? = when (node.type) {
    Elements.LINK_TEXT, Elements.LINK_LABEL -> node
    else -> node.children.firstNotNullOfOrNull(::imageText)
}
