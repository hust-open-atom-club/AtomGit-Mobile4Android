package com.hfad.atomgit.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.unit.dp

/** 列表首次加载时的骨架屏 */
@Composable
fun SkeletonList(
    modifier: Modifier = Modifier,
    rowCount: Int = 6,
    loadingLabel: String = "正在加载",
    rowContent: @Composable SkeletonScope.(index: Int) -> Unit,
) {
    val scope = rememberSkeletonScope()
    LazyColumn(
        modifier = modifier.fillMaxSize().clearAndSetSemantics {
            contentDescription = loadingLabel
            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
        },
        userScrollEnabled = false,
    ) {
        items(rowCount) { index -> scope.rowContent(index) }
    }
}

/** 嵌在已有列表里的骨架屏，不能再用 LazyColumn，所以走普通 Column。 */
@Composable
fun SkeletonColumn(
    modifier: Modifier = Modifier,
    rowCount: Int = 4,
    loadingLabel: String = "正在加载",
    rowContent: @Composable SkeletonScope.(index: Int) -> Unit,
) {
    val scope = rememberSkeletonScope()
    Column(
        modifier = modifier.fillMaxWidth().clearAndSetSemantics {
            contentDescription = loadingLabel
            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
        },
    ) {
        repeat(rowCount) { index -> scope.rowContent(index) }
    }
}

@Composable
private fun rememberSkeletonScope(): SkeletonScope {
    val colors = MaterialTheme.colorScheme
    val base = lerp(colors.surface, colors.onSurface, 0.12f)
    val highlight = lerp(colors.surface, colors.onSurface, if (colors.surface.luminance() < 0.5f) 0.24f else 0.04f)
    val transition = rememberInfiniteTransition(label = "skeleton")
    val progress = transition.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "skeleton-sweep",
    )
    return remember(progress, base, highlight) { SkeletonScope(progress, base, highlight) }
}

class SkeletonScope internal constructor(
    private val progress: State<Float>,
    private val base: Color,
    private val highlight: Color,
) {
    @Composable
    fun Placeholder(
        modifier: Modifier,
        shape: Shape = RoundedCornerShape(4.dp),
    ) {
        Box(
            modifier = modifier.clip(shape).drawWithCache {
                val stops = listOf(base, highlight, base)
                val bandWidth = size.width.coerceAtLeast(80.dp.toPx()) * 0.6f
                onDrawBehind {
                    val offset = progress.value * (size.width + bandWidth)
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = stops,
                            start = Offset(offset - bandWidth, 0f),
                            end = Offset(offset + bandWidth, size.height),
                        ),
                    )
                }
            },
        )
    }
}
