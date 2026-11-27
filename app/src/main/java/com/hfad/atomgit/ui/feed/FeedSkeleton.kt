package com.hfad.atomgit.ui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hfad.atomgit.ui.components.SkeletonScope

/** 动态行的占位布局，头像和文字位置与真实条目对应。 */
@Composable
internal fun SkeletonScope.FeedSkeletonRow() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Placeholder(modifier = Modifier.size(40.dp), shape = CircleShape)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Placeholder(Modifier.fillMaxWidth(0.42f).height(16.dp))
            Placeholder(Modifier.fillMaxWidth(0.26f).height(14.dp))
            Placeholder(Modifier.fillMaxWidth(0.78f).height(12.dp))
            Placeholder(Modifier.fillMaxWidth(0.92f).height(14.dp))
            Placeholder(Modifier.fillMaxWidth(0.65f).height(14.dp))
            Placeholder(Modifier.fillMaxWidth(0.46f).height(10.dp))
        }
    }
    HorizontalDivider(
        modifier = Modifier.padding(start = 68.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}
