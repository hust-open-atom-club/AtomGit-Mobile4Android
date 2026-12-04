package com.hfad.atomgit.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * 语义状态色：容器色 to 前景色
 */

/** 打开 / 新增 / 通过 */
@Composable
@ReadOnlyComposable
fun successPalette(): Pair<Color, Color> = if (isDarkPalette()) {
    Color(0xFF0D2818) to Color(0xFF3FB950)
} else {
    Color(0xFFDCFFE4) to Color(0xFF1A7F37)
}

/** 已合并 */
@Composable
@ReadOnlyComposable
fun mergedPalette(): Pair<Color, Color> = if (isDarkPalette()) {
    Color(0xFF2A1A4A) to Color(0xFFD2A8FF)
} else {
    Color(0xFFF0E7FF) to Color(0xFF8250DF)
}

/** 关闭 / 删除 / 失败 */
@Composable
@ReadOnlyComposable
fun dangerPalette(): Pair<Color, Color> = if (isDarkPalette()) {
    Color(0xFF3D1215) to Color(0xFFFF7B72)
} else {
    Color(0xFFFFEBE9) to Color(0xFFCF222E)
}

/** 重命名 / 链接类 */
@Composable
@ReadOnlyComposable
fun accentPalette(): Pair<Color, Color> = if (isDarkPalette()) {
    Color(0xFF0A2A4A) to Color(0xFF8AB4F8)
} else {
    Color(0xFFD2E3FC) to Color(0xFF1A73E8)
}

@Composable
@ReadOnlyComposable
private fun isDarkPalette(): Boolean =
    MaterialTheme.colorScheme.background.luminance() < 0.5f
