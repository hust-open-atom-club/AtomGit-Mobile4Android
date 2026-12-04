package com.hfad.atomgit.ui.todo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hfad.atomgit.data.model.TodoItem
import com.hfad.atomgit.data.model.TodoKind
import com.hfad.atomgit.ui.components.InboxLayout
import com.hfad.atomgit.ui.components.M3RaisedCard
import com.hfad.atomgit.ui.profile.Pressable
import com.hfad.atomgit.ui.theme.accentPalette
import com.hfad.atomgit.ui.theme.dangerPalette
import com.hfad.atomgit.ui.theme.mergedPalette
import com.hfad.atomgit.ui.theme.successPalette
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@Composable
fun TodoRow(
    item: TodoItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = item.title?.takeIf { it.isNotBlank() } ?: "无标题"
    val status = item.displayStatus()
    val time = formatUpdatedAt(item.updatedAt)
    val colors = MaterialTheme.colorScheme

    Pressable(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("todo-row"),
        showRipple = false,
    ) {
        M3RaisedCard(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = InboxLayout.rowMinHeight)
                    .padding(
                        horizontal = InboxLayout.rowHorizontal,
                        vertical = InboxLayout.rowVertical,
                    ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                KindBadge(kind = item.kind)

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "#${item.number}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = colors.primary,
                        )
                        if (!item.repoPath.isNullOrBlank()) {
                            Text(
                                text = "·",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                            Text(
                                text = item.repoPath,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                    if (status != null || time != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (status != null) {
                                StatusChip(text = status)
                            }
                            if (time != null) {
                                Text(
                                    text = time,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KindBadge(kind: TodoKind) {
    val (container, content) = when (kind) {
        TodoKind.Issue -> successPalette()
        TodoKind.PullRequest -> mergedPalette()
    }
    Box(
        modifier = Modifier
            .widthIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(container)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = kind.shortLabel(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = content,
        )
    }
}

@Composable
private fun StatusChip(text: String) {
    val (bg, fg) = statusColors(text)
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = fg,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun statusColors(raw: String): Pair<Color, Color> {
    val key = raw.trim().lowercase(Locale.US)
    return when {
        key.contains("merge") || key == "merged" -> mergedPalette()
        key.contains("close") || key == "closed" -> dangerPalette()
        key.contains("open") || key == "opened" || key == "reopened" -> successPalette()
        else -> accentPalette()
    }
}

private fun TodoKind.shortLabel(): String = when (this) {
    TodoKind.Issue -> "Issue"
    TodoKind.PullRequest -> "PR"
}

private fun TodoItem.displayStatus(): String? =
    issueState?.takeIf { it.isNotBlank() } ?: state?.takeIf { it.isNotBlank() }

/**
 * 将接口 ISO 时间收成本地可读短格式；解析失败则原样截断，避免把整串 Zulu 甩在列表里。
 */
internal fun formatUpdatedAt(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val normalized = raw.trim()
        .replace(Regex("\\.\\d+"), "")
        .let { if (it.endsWith("Z", ignoreCase = true)) it else "${it}Z" }
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = false
        }
        val date = parser.parse(normalized) ?: return raw.take(16)
        val formatter = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
        formatter.format(date)
    } catch (_: Exception) {
        raw.take(16)
    }
}
