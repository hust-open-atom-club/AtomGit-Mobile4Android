package com.hfad.atomgit.ui.issue

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hfad.atomgit.data.model.IssueSummary
import com.hfad.atomgit.data.remote.api.IssueState
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.ui.components.AtomPullRefreshIndicator
import com.hfad.atomgit.ui.components.AtomTopBar
import com.hfad.atomgit.ui.components.Avatar
import com.hfad.atomgit.ui.components.CenteredMessage
import com.hfad.atomgit.ui.components.LoadMoreFooter
import com.hfad.atomgit.ui.components.SkeletonIssueRow
import com.hfad.atomgit.ui.components.SkeletonList
import com.hfad.atomgit.ui.components.pageBackgroundColor

/** 仓库 Issue 列表，支持按状态筛选 */
@Composable
fun RepoIssuesScreen(
    owner: String,
    repo: String,
    onBack: () -> Unit,
    onOpenIssue: (number: Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RepoIssuesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val pullState = rememberPullToRefreshState()
    val now = remember { System.currentTimeMillis() }

    LaunchedEffect(owner, repo) { viewModel.start(owner, repo) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(pageBackgroundColor)
            .testTag("screen-repo-issues"),
    ) {
        AtomTopBar(title = "Issue", onBack = onBack, backTestTag = "repo-issues-back")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IssueState.entries.forEach { filter ->
                    FilterChip(
                        selected = state.filter == filter,
                        onClick = { viewModel.selectFilter(filter) },
                        label = { Text(filter.label()) },
                        modifier = Modifier.testTag("issues-filter-${filter.name}"),
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        PullToRefreshBox(
            isRefreshing = state.isLoading && state.items.isNotEmpty(),
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize(),
            state = pullState,
            indicator = {
                AtomPullRefreshIndicator(
                    state = pullState,
                    isRefreshing = state.isLoading && state.items.isNotEmpty(),
                )
            },
        ) {
            val error = state.error
            when {
                state.isLoading && state.items.isEmpty() -> SkeletonList(loadingLabel = "正在加载 Issue") { index ->
                    SkeletonIssueRow(withDivider = index > 0)
                }
                error != null && state.items.isEmpty() -> CenteredMessage(
                    message = error.label(),
                    onRetry = viewModel::retry,
                )
                state.items.isEmpty() -> CenteredMessage(message = state.filter.emptyLabel())
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("issues-list"),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    itemsIndexed(items = state.items, key = { _, item -> item.number }) { index, issue ->
                        if (index > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        IssueRow(issue = issue, now = now, onClick = { onOpenIssue(issue.number) })
                    }
                    if (!state.endReached && !state.isLoading) {
                        item(key = "issues-footer") {
                            LoadMoreFooter(
                                itemCount = state.items.size,
                                listState = listState,
                                isLoadingMore = state.isLoadingMore,
                                onLoadMore = viewModel::loadMore,
                            )
                        }
                    }
                    if (state.error != null) {
                        item(key = "issues-error") {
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
private fun IssueRow(issue: IssueSummary, now: Long, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "#${issue.number}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            IssueStateChip(issue.state)
        }
        Text(
            text = issue.title ?: "（无标题）",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Avatar(name = issue.authorLogin.orEmpty(), avatarUrl = issue.authorAvatarUrl, size = 18.dp)
            Text(
                text = issue.authorLogin ?: "未知用户",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
            formatIssueDisplayTime(issue.updatedAt, now)?.let { time ->
                Text(
                    text = time,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun IssueStateChip(state: String?) {
    val colors = MaterialTheme.colorScheme
    val open = state?.equals("open", ignoreCase = true) == true
    Text(
        text = if (open) "打开" else "已关闭",
        style = MaterialTheme.typography.labelSmall,
        color = if (open) colors.primary else colors.onSurfaceVariant,
        modifier = Modifier
            .background(
                color = if (open) colors.primary.copy(alpha = 0.12f) else colors.surfaceContainerHighest,
                shape = MaterialTheme.shapes.small,
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

private fun IssueState.label(): String = when (this) {
    IssueState.Open -> "打开"
    IssueState.Closed -> "已关闭"
    IssueState.All -> "全部"
}

private fun IssueState.emptyLabel(): String = when (this) {
    IssueState.Open -> "没有打开的 Issue"
    IssueState.Closed -> "没有已关闭的 Issue"
    IssueState.All -> "没有 Issue"
}

private fun ApiError.label(): String = when (this) {
    ApiError.Unauthorized -> "登录状态已失效"
    ApiError.Forbidden -> "没有查看该仓库 Issue 的权限"
    ApiError.Network -> "网络连接失败"
    else -> "加载失败"
}
