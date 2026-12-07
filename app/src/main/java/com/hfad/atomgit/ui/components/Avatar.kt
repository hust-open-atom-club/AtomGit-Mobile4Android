package com.hfad.atomgit.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import java.util.Locale

/**
 * 头像；没有地址时兜底：
 * 传 [workspaceKey]用圆角方块的字母头像，否则用用户的首字圆形头像
 */
@Composable
fun Avatar(
    name: String,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    workspaceKey: String? = null,
) {
    val fallback = MaterialTheme.colorScheme.surfaceVariant
    if (avatarUrl.isNullOrBlank()) {
        if (workspaceKey != null) {
            WorkspaceAvatar(key = workspaceKey, size = size, modifier = modifier)
        } else {
            LetterAvatar(name = name, size = size, modifier = modifier)
        }
        return
    }
    AsyncImage(
        model = avatarUrl,
        contentDescription = name,
        modifier = modifier
            .size(size)
            .clip(CircleShape),
        contentScale = ContentScale.Crop,
        placeholder = ColorPainter(fallback),
        error = ColorPainter(fallback),
    )
}

/** 组织兜底头像：圆角方块 + 首字母，颜色按名称取，同一组织每次一致 */
@Composable
private fun WorkspaceAvatar(
    key: String,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val letter = key.trim().take(1).uppercase(Locale.getDefault()).ifBlank { "?" }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(workspaceColor(key)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = letter,
            style = if (size >= 44.dp) {
                MaterialTheme.typography.titleLarge
            } else {
                MaterialTheme.typography.titleMedium
            },
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
    }
}

private val WorkspaceColors = listOf(
    Color(0xFF1A73E8),
    Color(0xFF7B1FA2),
    Color(0xFF00897B),
    Color(0xFFEF6C00),
    Color(0xFF5E35B1),
    Color(0xFF00838F),
    Color(0xFFAD1457),
    Color(0xFF2E7D32),
)

private fun workspaceColor(key: String): Color =
    WorkspaceColors[Math.floorMod(key.hashCode(), WorkspaceColors.size)]

@Composable
private fun LetterAvatar(
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.take(1).ifBlank { "?" },
            style = if (size >= 64.dp) {
                MaterialTheme.typography.headlineSmall
            } else {
                MaterialTheme.typography.titleMedium
            },
            color = MaterialTheme.colorScheme.surface,
        )
    }
}
