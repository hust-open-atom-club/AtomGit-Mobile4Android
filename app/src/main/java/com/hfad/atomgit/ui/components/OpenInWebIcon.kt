package com.hfad.atomgit.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast

/** 斜向箭头，表示离开当前页、到网页打开。 */
val OpenInWebArrow: ImageVector = ImageVector.Builder(
    name = "OpenInWeb",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(6.4f, 18f)
        lineTo(5f, 16.6f)
        lineTo(14.6f, 7f)
        horizontalLineTo(6f)
        verticalLineTo(5f)
        horizontalLineToRelative(12f)
        verticalLineToRelative(12f)
        horizontalLineToRelative(-2f)
        verticalLineTo(8.4f)
        lineTo(6.4f, 18f)
        close()
    }
}.build()

/** 两张叠在一起的纸，表示复制链接。 */
val CopyLinkIcon: ImageVector = ImageVector.Builder(
    name = "CopyLink",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(
        fill = SolidColor(Color.Black),
        pathFillType = PathFillType.EvenOdd,
    ) {
        moveTo(16f, 1f)
        horizontalLineTo(4f)
        curveTo(2.9f, 1f, 2f, 1.9f, 2f, 3f)
        verticalLineToRelative(14f)
        horizontalLineToRelative(2f)
        verticalLineTo(3f)
        horizontalLineToRelative(12f)
        verticalLineTo(1f)
        close()
        moveTo(19f, 5f)
        horizontalLineTo(8f)
        curveTo(6.9f, 5f, 6f, 5.9f, 6f, 7f)
        verticalLineToRelative(14f)
        curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
        horizontalLineToRelative(11f)
        curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
        verticalLineTo(7f)
        curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
        close()
        moveTo(19f, 21f)
        horizontalLineTo(8f)
        verticalLineTo(7f)
        horizontalLineToRelative(11f)
        verticalLineToRelative(14f)
        close()
    }
}.build()

fun copyShareLink(context: Context, url: String) {
    val link = url.trim()
    if (!link.startsWith("https://") && !link.startsWith("http://")) {
        Toast.makeText(context, "链接不可用", Toast.LENGTH_SHORT).show()
        return
    }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("链接", link))
    Toast.makeText(context, "已复制链接", Toast.LENGTH_SHORT).show()
}
