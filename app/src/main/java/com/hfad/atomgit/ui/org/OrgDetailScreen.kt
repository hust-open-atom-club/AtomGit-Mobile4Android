package com.hfad.atomgit.ui.org

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.ui.components.AtomPullRefreshIndicator
import com.hfad.atomgit.ui.components.AtomTopBar
import com.hfad.atomgit.ui.components.Avatar
import com.hfad.atomgit.ui.components.CenteredMessage
import com.hfad.atomgit.ui.components.LoadMoreFooter
import com.hfad.atomgit.ui.components.SkeletonColumn
import com.hfad.atomgit.ui.components.SkeletonOrgHeader
import com.hfad.atomgit.ui.components.SkeletonRepoRow
import com.hfad.atomgit.ui.components.pageBackgroundColor
import com.hfad.atomgit.ui.profile.RepoRow

/** 组织详情：组织信息 + 当前用户在该组织下可访问的项目 */
@Composable
fun OrgDetailScreen(
    org: String,
    onBack: () -> Unit,
    onOpenRepo: (owner: String, repo: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OrgDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val pullState = rememberPullToRefreshState()

    LaunchedEffect(org) { viewModel.start(org) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(pageBackgroundColor)
            .testTag("screen-org-detail"),
    ) {
        AtomTopBar(
            title = state.detail?.login?.takeIf { it.isNotBlank() } ?: org,
            onBack = onBack,
            backTestTag = "org-detail-back",
        )
        PullToRefreshBox(
            isRefreshing = state.isLoading && state.repos.isNotEmpty(),
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize(),
            state = pullState,
            indicator = {
                AtomPullRefreshIndicator(
                    state = pullState,
                    isRefreshing = state.isLoading && state.repos.isNotEmpty(),
                )
            },
        ) {
            val error = state.error ?: state.reposError
            when {
                state.isLoading && state.repos.isEmpty() -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 12.dp, bottom = 24.dp),
                ) {
                    SkeletonColumn(rowCount = 1, loadingLabel = "正在加载组织") {
                        SkeletonOrgHeader()
                    }
                    Text(
                        text = "可访问项目",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SkeletonColumn(rowCount = 6, loadingLabel = "正在加载项目") { index ->
                        SkeletonRepoRow(withDivider = index > 0)
                    }
                }
                error != null && state.repos.isEmpty() -> CenteredMessage(
                    message = error.label(),
                    onRetry = viewModel::retry,
                )
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("org-repos-list"),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
                ) {
                    state.detail?.let { detail ->
                        item(key = "org-header") { OrgHeader(detail) }
                    }
                    if (state.error != null) {
                        item(key = "org-metadata-error") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "组织信息加载失败",
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                TextButton(onClick = viewModel::retryMetadata) { Text("重试") }
                            }
                        }
                    }
                    item(key = "org-repos-title") {
                        Text(
                            text = "可访问项目",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.repos.isEmpty()) {
                        item(key = "org-repos-empty") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "该组织下没有你可访问的项目",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    itemsIndexed(
                        items = state.repos,
                        key = { _, repo -> "${repo.ownerPath}/${repo.path}" },
                    ) { index, repo ->
                        if (index > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        RepoRow(repo = repo, onClick = { onOpenRepo(repo.ownerPath, repo.path) })
                    }
                    if (!state.endReached && !state.isLoading && state.repos.isNotEmpty()) {
                        item(key = "org-repos-footer") {
                            LoadMoreFooter(
                                itemCount = state.repos.size,
                                listState = listState,
                                isLoadingMore = state.isLoadingMore,
                                onLoadMore = viewModel::loadMore,
                            )
                        }
                    }
                    if (state.reposError != null && state.repos.isNotEmpty()) {
                        item(key = "org-repos-error") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                TextButton(onClick = viewModel::retry) { Text("加载失败，点击重试") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrgHeader(detail: com.hfad.atomgit.data.model.Org) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(
            name = detail.displayName,
            avatarUrl = detail.avatarUrl,
            size = 48.dp,
            workspaceKey = detail.login,
        )
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(
                text = detail.displayName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            // 显示名和登录名一致时只显示一行
            if (detail.displayName != detail.login) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = detail.login,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun ApiError.label(): String = when (this) {
    ApiError.Unauthorized -> "登录状态已失效"
    ApiError.Forbidden -> "没有查看该组织的权限"
    ApiError.Network -> "网络连接失败"
    else -> "加载失败"
}
