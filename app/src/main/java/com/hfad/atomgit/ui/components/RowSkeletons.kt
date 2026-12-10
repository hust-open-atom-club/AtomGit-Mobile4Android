package com.hfad.atomgit.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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

/** 组织详情头部的骨架，尺寸对齐 OrgHeader */
@Composable
fun SkeletonScope.SkeletonOrgHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Placeholder(modifier = Modifier.size(48.dp), shape = RoundedCornerShape(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Placeholder(Modifier.fillMaxWidth(0.35f).height(18.dp))
            Placeholder(Modifier.fillMaxWidth(0.24f).height(12.dp))
        }
    }
}

/** 组织行的骨架，尺寸对齐 OrgRow */
@Composable
fun SkeletonScope.SkeletonOrgRow(withDivider: Boolean = false) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        if (withDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Placeholder(modifier = Modifier.size(36.dp), shape = RoundedCornerShape(11.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Placeholder(Modifier.fillMaxWidth(0.35f).height(14.dp))
                Placeholder(Modifier.fillMaxWidth(0.22f).height(12.dp))
            }
        }
    }
}

/** 项目行的骨架，尺寸对齐 RepoRow */
@Composable
fun SkeletonScope.SkeletonRepoRow(withDivider: Boolean = false) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        if (withDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Placeholder(Modifier.fillMaxWidth(0.45f).height(16.dp))
            Placeholder(Modifier.fillMaxWidth(0.92f).height(14.dp))
            Placeholder(Modifier.fillMaxWidth(0.64f).height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Placeholder(Modifier.width(48.dp).height(12.dp))
                Placeholder(Modifier.width(36.dp).height(12.dp))
            }
        }
    }
}

/** Issue 列表行的骨架，尺寸对齐 RepoIssuesScreen 的行 */
@Composable
fun SkeletonScope.SkeletonIssueRow(withDivider: Boolean = false) = SkeletonMetaRow(withDivider)

/** PR 列表行的骨架 */
@Composable
fun SkeletonScope.SkeletonPullRow(withDivider: Boolean = false) = SkeletonMetaRow(withDivider)

/** 流水线列表行的骨架 */
@Composable
fun SkeletonScope.SkeletonCiRow(withDivider: Boolean = false) =
    SkeletonMetaRow(withDivider, avatar = false)

@Composable
private fun SkeletonScope.SkeletonMetaRow(withDivider: Boolean, avatar: Boolean = true) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        if (withDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Placeholder(Modifier.width(40.dp).height(12.dp))
                Placeholder(Modifier.width(44.dp).height(18.dp))
            }
            Placeholder(Modifier.fillMaxWidth(0.85f).height(16.dp))
            Row(
                modifier = Modifier.height(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (avatar) {
                    Placeholder(Modifier.size(18.dp), shape = CircleShape)
                }
                Placeholder(Modifier.width(if (avatar) 80.dp else 120.dp).height(12.dp))
            }
        }
    }
}
