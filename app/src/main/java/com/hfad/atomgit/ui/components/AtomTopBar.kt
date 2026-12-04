package com.hfad.atomgit.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hfad.atomgit.R

/**
 * 全 App 共用的顶栏
 */
@Composable
fun AtomTopBar(
    title: String = "",
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    titleStyle: TextStyle = MaterialTheme.typography.titleLarge,
    fontWeight: FontWeight = FontWeight.Bold,
    backTestTag: String? = null,
    showBrandMark: Boolean = onBack == null && title.isNotEmpty(),
    // 标题换成自定义内容
    titleContent: (@Composable RowScope.() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(InboxLayout.titleBarHeight)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = backTestTag?.let { Modifier.testTag(it) } ?: Modifier,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "返回",
                    )
                }
            }
            // 有返回键时标题紧贴图标
            val titleStart = if (onBack == null) 12.dp else 4.dp
            if (titleContent != null) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = titleStart),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    titleContent()
                }
            } else {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = titleStart, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        modifier = Modifier.weight(1f, fill = false),
                        style = titleStyle,
                        fontWeight = fontWeight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (showBrandMark) {
                        Spacer(Modifier.width(8.dp))
                        AtomGitBrandMark()
                    }
                }
            }
            actions()
        }
    }
}

/**
 * 图标
 */
@Composable
private fun AtomGitBrandMark(size: Dp = 20.dp) {
    Image(
        painter = painterResource(R.drawable.ic_atomgit_logo),
        contentDescription = "AtomGit",
        modifier = Modifier.size(size),
    )
}