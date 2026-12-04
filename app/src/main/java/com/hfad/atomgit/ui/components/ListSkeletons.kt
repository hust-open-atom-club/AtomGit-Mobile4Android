package com.hfad.atomgit.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 头像型列表行的骨架
 */
@Composable
fun SkeletonScope.SkeletonAvatarRow(withDivider: Boolean = false) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Placeholder(modifier = Modifier.size(40.dp), shape = CircleShape)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Placeholder(Modifier.fillMaxWidth(0.35f).height(12.dp))
                Placeholder(Modifier.fillMaxWidth(0.92f).height(14.dp))
                Placeholder(Modifier.fillMaxWidth(0.64f).height(12.dp))
            }
        }
        if (withDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        }
    }
}

/** 纯文字记录行的骨架 */
@Composable
fun SkeletonScope.SkeletonTextRow(
    withDivider: Boolean = false,
    onSurface: Boolean = false,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onSurface) Modifier.background(MaterialTheme.colorScheme.surface) else Modifier,
            ),
    ) {
        if (withDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Placeholder(Modifier.fillMaxWidth(0.42f).height(16.dp))
            Placeholder(Modifier.fillMaxWidth(0.9f).height(12.dp))
            Placeholder(Modifier.fillMaxWidth(0.3f).height(10.dp))
        }
    }
}

/**
 * 卡片型列表行的骨架
 */
@Composable
fun SkeletonScope.SkeletonCardRow() {
    M3RaisedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Placeholder(
                modifier = Modifier
                    .width(40.dp)
                    .height(28.dp),
                shape = RoundedCornerShape(10.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Placeholder(Modifier.fillMaxWidth(0.55f).height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Placeholder(Modifier.width(36.dp).height(12.dp))
                    Placeholder(Modifier.width(88.dp).height(12.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Placeholder(
                        modifier = Modifier
                            .width(52.dp)
                            .height(18.dp),
                        shape = RoundedCornerShape(6.dp),
                    )
                    Placeholder(Modifier.width(44.dp).height(10.dp))
                }
            }
        }
    }
}

/** 动态行的骨架 */
@Composable
fun SkeletonScope.SkeletonFeedRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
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
