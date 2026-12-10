package com.hfad.atomgit.ui.ci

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hfad.atomgit.data.model.WorkflowRun
import com.hfad.atomgit.data.model.WorkflowStatus
import com.hfad.atomgit.data.remote.api.CiStatusFilter
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.ui.components.AtomPullRefreshIndicator
import com.hfad.atomgit.ui.components.AtomTopBar
import com.hfad.atomgit.ui.components.CenteredMessage
import com.hfad.atomgit.ui.components.LoadMoreFooter
import com.hfad.atomgit.ui.components.OpenInWebArrow
import com.hfad.atomgit.ui.components.SkeletonCiRow
import com.hfad.atomgit.ui.components.SkeletonList
import com.hfad.atomgit.ui.components.openExternalLink
import com.hfad.atomgit.ui.components.pageBackgroundColor
import com.hfad.atomgit.ui.theme.accentPalette
import com.hfad.atomgit.ui.theme.dangerPalette
import com.hfad.atomgit.ui.theme.successPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 仓库流水线运行列表 */
@Composable
fun RepoCiScreen(
    owner: String,
    repo: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RepoCiViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val pullState = rememberPullToRefreshState()
    val context = LocalContext.current
    val webUrl = remember(owner, repo) { repoActionsUrl(owner, repo) }

    LaunchedEffect(owner, repo) { viewModel.start(owner, repo) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(pageBackgroundColor)
            .testTag("screen-repo-ci"),
    ) {
        AtomTopBar(title = "CI", onBack = onBack, backTestTag = "repo-ci-back") {
            IconButton(
                onClick = { openExternalLink(context, webUrl) },
                modifier = Modifier.testTag("repo-ci-open-web"),
            ) {
                Icon(OpenInWebArrow, contentDescription = "在网页查看流水线")
            }
        }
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
                CiStatusFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = state.filter == filter,
                        onClick = { viewModel.selectFilter(filter) },
                        label = { Text(filter.label()) },
                        modifier = Modifier.testTag("ci-filter-${filter.name}"),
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
                state.isLoading && state.items.isEmpty() -> SkeletonList(loadingLabel = "正在加载流水线") { index ->
                    SkeletonCiRow(withDivider = index > 0)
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
                        .testTag("ci-list"),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    itemsIndexed(items = state.items, key = { _, run -> run.runId }) { index, run ->
                        if (index > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        RunRow(
                            run = run,
                            onClick = { openExternalLink(context, runUrl(owner, repo, run.runId)) },
                        )
                    }
                    if (!state.endReached && !state.isLoading) {
                        item(key = "ci-footer") {
                            LoadMoreFooter(
                                itemCount = state.items.size,
                                listState = listState,
                                isLoadingMore = state.isLoadingMore,
                                onLoadMore = viewModel::loadMore,
                            )
                        }
                    }
                    if (state.error != null) {
                        item(key = "ci-error") {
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
private fun RunRow(run: WorkflowRun, onClick: () -> Unit) {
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
            run.runNumber?.let { number ->
                Text(
                    text = "#$number",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
            }
            StatusChip(run)
        }
        Text(
            text = run.name ?: run.title ?: "（未命名流水线）",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            run.headBranch?.let { branch ->
                Text(
                    text = branch,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            run.headSha?.take(7)?.let { sha ->
                Text(
                    text = sha,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            run.durationMillis?.let { millis ->
                Text(
                    text = formatDuration(millis),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            run.startTime?.let { start ->
                Text(
                    text = formatTime(start),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun StatusChip(run: WorkflowRun) {
    val raw = run.status?.trim()?.takeIf { it.isNotEmpty() }
    val label = when (run.state) {
        WorkflowStatus.Completed -> "已完成"
        WorkflowStatus.Running -> "运行中"
        WorkflowStatus.Failed -> "失败"
        WorkflowStatus.Canceled -> "已取消"
        WorkflowStatus.Ignored -> "已忽略"
        WorkflowStatus.Paused -> "已暂停"
        WorkflowStatus.Suspended -> "已挂起"
        WorkflowStatus.Unknown -> raw ?: "未知"
    }
    val (background, foreground) = when (run.state) {
        WorkflowStatus.Completed -> successPalette()
        WorkflowStatus.Running -> accentPalette()
        WorkflowStatus.Failed -> dangerPalette()
        else -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = foreground,
        modifier = Modifier
            .background(color = background, shape = MaterialTheme.shapes.small)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** 仓库流水线列表页 */
private fun repoActionsUrl(owner: String, repo: String): String =
    "https://atomgit.com/$owner/$repo/actions"

/** 单条运行的网页地址，对应站点路由 actions/runs/:runId */
private fun runUrl(owner: String, repo: String, runId: String): String =
    "https://atomgit.com/$owner/$repo/actions/runs/$runId"

private fun formatTime(millis: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(millis))

private fun formatDuration(millis: Long): String {
    val seconds = millis / 1000
    return when {
        seconds < 60 -> "${seconds}秒"
        seconds < 3600 -> "${seconds / 60}分${seconds % 60}秒"
        else -> "${seconds / 3600}小时${seconds % 3600 / 60}分"
    }
}

private fun CiStatusFilter.label(): String = when (this) {
    CiStatusFilter.All -> "全部"
    CiStatusFilter.Running -> "运行中"
    CiStatusFilter.Failed -> "失败"
    CiStatusFilter.Completed -> "已完成"
}

private fun CiStatusFilter.emptyLabel(): String = when (this) {
    CiStatusFilter.All -> "没有运行记录"
    CiStatusFilter.Running -> "没有正在运行的流水线"
    CiStatusFilter.Failed -> "没有失败的运行"
    CiStatusFilter.Completed -> "没有已完成的运行"
}

private fun ApiError.label(): String = when (this) {
    ApiError.Unauthorized -> "登录状态已失效"
    ApiError.Forbidden -> "没有查看该仓库流水线的权限"
    ApiError.Network -> "网络连接失败"
    ApiError.NotFound -> "仓库不存在或无权访问"
    else -> "加载失败"
}
