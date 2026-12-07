package com.hfad.atomgit.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.Tab
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hfad.atomgit.data.model.FeedEvent
import com.hfad.atomgit.data.model.FeedPullRef
import com.hfad.atomgit.data.model.FeedPullSummary
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.ui.components.AtomPullRefreshIndicator
import com.hfad.atomgit.ui.components.Avatar
import com.hfad.atomgit.ui.components.CenteredMessage
import com.hfad.atomgit.ui.components.AtomTopBar
import com.hfad.atomgit.ui.components.LoadMoreFooter
import com.hfad.atomgit.ui.components.SkeletonFeedRow
import com.hfad.atomgit.ui.components.SkeletonList
import com.hfad.atomgit.ui.issue.formatIssueDisplayTime
import com.hfad.atomgit.ui.profile.ProfileReposScreen
import com.hfad.atomgit.ui.theme.accentPalette
import com.hfad.atomgit.ui.theme.dangerPalette
import com.hfad.atomgit.ui.theme.mergedPalette
import com.hfad.atomgit.ui.theme.successPalette
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    listState: LazyListState,
    onOpenIssue: (owner: String, repo: String, number: Int, commentId: Long?) -> Unit,
    onOpenPull: (owner: String, repo: String, number: Int) -> Unit,
    onOpenRepo: (owner: String, repo: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FeedViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pullSummaries by viewModel.pullSummaries.collectAsStateWithLifecycle()
    var choosingProject by rememberSaveable { mutableStateOf(false) }
    val scrollStates = rememberSaveableStateHolder()
    val uriHandler = LocalUriHandler.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { viewModel.start() }

    if (choosingProject) {
        ModalBottomSheet(
            onDismissRequest = { choosingProject = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Box(Modifier.fillMaxHeight(0.9f)) {
                ProfileReposScreen(
                    onBack = { choosingProject = false },
                    onOpenRepo = { owner, repo ->
                        viewModel.selectProject(FeedProject(owner, repo))
                        choosingProject = false
                    },
                )
            }
        }
    }
    Box(modifier.fillMaxSize()) {
        val listKey = state.project?.key ?: state.source.name
        var lastListKey by remember { mutableStateOf(listKey) }
        var scrollResetToken by remember { mutableIntStateOf(0) }
        LaunchedEffect(listKey) {
            if (lastListKey == listKey) return@LaunchedEffect
            lastListKey = listKey
            scrollResetToken++
        }
        scrollStates.SaveableStateProvider(listKey) {
            FeedContent(
                state = state,
                listState = listState,
                scrollResetToken = scrollResetToken,
                onSelectSource = viewModel::selectSource,
                onChooseProject = { choosingProject = true },
                onClearProject = viewModel::clearProject,
                onRefresh = viewModel::refresh,
                onRetry = viewModel::retry,
                onLoadMore = viewModel::loadMore,
                pullSummaries = pullSummaries,
                onLoadPullSummary = viewModel::loadPullSummary,
                onOpenEvent = { event ->
                    when (val target = event.target(state.project)) {
                        is FeedTarget.Issue -> onOpenIssue(target.project.owner, target.project.repo, target.number, target.commentId)
                        is FeedTarget.Pull -> onOpenPull(target.project.owner, target.project.repo, target.number)
                        is FeedTarget.Repository -> onOpenRepo(target.project.owner, target.project.repo)
                        is FeedTarget.Web -> {
                            if (runCatching { uriHandler.openUri(target.url) }.isFailure) {
                                scope.launch { snackbar.showSnackbar("无法打开网页") }
                            }
                        }
                        null -> Unit
                    }
                },
            )
        }
        SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
fun FeedContent(
    state: FeedUiState,
    listState: LazyListState,
    scrollResetToken: Int = 0,
    onSelectSource: (FeedSource) -> Unit,
    onChooseProject: () -> Unit,
    onClearProject: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenEvent: (FeedEvent) -> Unit,
    modifier: Modifier = Modifier,
    pullSummaries: Map<FeedPullRef, FeedPullSummary?> = emptyMap(),
    onLoadPullSummary: (FeedPullRef) -> Unit = {},
) {
    val feed = state.feed
    val colors = MaterialTheme.colorScheme
    val pullState = rememberPullToRefreshState()
    val refreshing = feed.isLoading && feed.loaded
    val now = remember(feed.syncedAt) { System.currentTimeMillis() }
    var savedIndex by rememberSaveable { mutableIntStateOf(listState.firstVisibleItemIndex) }
    var savedOffset by rememberSaveable { mutableIntStateOf(listState.firstVisibleItemScrollOffset) }
    LaunchedEffect(scrollResetToken) {
        if (scrollResetToken == 0) return@LaunchedEffect
        savedIndex = 0
        savedOffset = 0
        listState.scrollToItem(0)
    }
    LaunchedEffect(listState, feed.loaded, feed.isRestoring) {
        if (!feed.loaded || feed.isRestoring) return@LaunchedEffect
        listState.scrollToItem(savedIndex, savedOffset)
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                savedIndex = index
                savedOffset = offset
            }
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .testTag("screen-feed"),
    ) {
        AtomTopBar(title = "动态")
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PrimaryTabRow(
                selectedTabIndex = state.source.ordinal,
                modifier = Modifier.weight(1f),
                containerColor = colors.surface,
                contentColor = colors.onSurface,
            ) {
                FeedSource.entries.forEach { source ->
                    Tab(
                        selected = state.source == source,
                        onClick = { onSelectSource(source) },
                        text = { Text(if (source == FeedSource.Mine) "本人" else "项目") },
                        selectedContentColor = colors.onSurface,
                        unselectedContentColor = colors.onSurfaceVariant,
                        modifier = Modifier.testTag(if (source == FeedSource.Mine) "feed-source-mine" else "feed-source-project"),
                    )
                }
            }
            if (state.project != null) {
                Row(
                    modifier = Modifier.widthIn(max = 160.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onChooseProject,
                        modifier = Modifier.weight(1f).testTag("feed-choose-project"),
                    ) {
                        Text(state.project.key, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = onClearProject, modifier = Modifier.testTag("feed-clear-project")) {
                        Icon(Icons.Outlined.Close, contentDescription = "清除项目筛选")
                    }
                }
            }
        }
        if (state.needsProject) {
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("选择项目查看动态", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                TextButton(onClick = onChooseProject, modifier = Modifier.testTag("feed-choose-project")) {
                    Text("选择项目")
                }
            }
            return@Column
        }
        if (feed.error != null && feed.items.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.errorContainer)
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(feed.error.message(), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onRetry) { Text("重试") }
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            state = pullState,
            modifier = Modifier.weight(1f),
            indicator = { AtomPullRefreshIndicator(pullState, refreshing) },
        ) {
            if ((!feed.loaded || feed.isRestoring) && feed.error == null) {
                SkeletonList(
                    modifier = Modifier.fillMaxSize().testTag("feed-skeleton"),
                    loadingLabel = "正在加载动态",
                ) { SkeletonFeedRow() }
                return@PullToRefreshBox
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                feed.syncedAt?.takeIf { feed.items.isNotEmpty() }?.let { time ->
                    item(key = "sync-time") {
                        val label = remember(time) {
                            SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(time))
                        }
                        Text(
                            "更新于 $label",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                when {
                    feed.items.isEmpty() && feed.error != null -> item {
                        CenteredMessage(feed.error.message(), Modifier.fillParentMaxSize(), onRetry)
                    }
                    feed.items.isEmpty() -> item {
                        CenteredMessage(
                            if (state.project == null) "暂无本人动态" else "这个项目暂无动态",
                            if (feed.endReached) Modifier.fillParentMaxSize() else Modifier.padding(vertical = 32.dp),
                        )
                    }
                    else -> items(feed.items, key = { it.dedupeKey }) { event ->
                        val target = when (event.actionName?.trim()?.lowercase(Locale.ROOT)) {
                            "opened", "created", "closed", "merged", "accepted", "reopened" ->
                                event.takeIf { it.noteId == null }?.target(state.project) as? FeedTarget.Pull
                            else -> null
                        }
                        val pull = target?.let { FeedPullRef(it.project.owner, it.project.repo, it.number) }
                        LaunchedEffect(pull, pullSummaries.containsKey(pull), feed.syncedAt) {
                            if (pull != null) onLoadPullSummary(pull)
                        }
                        FeedRow(event, state.project, now, pullSummaries[pull]) { onOpenEvent(event) }
                        HorizontalDivider(Modifier.padding(start = 68.dp), color = colors.outlineVariant)
                    }
                }
                if (feed.loaded && !feed.endReached && feed.error == null && !feed.isLoading && !feed.isRestoring) {
                    item(key = "load-more") {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            LoadMoreFooter(feed.items.size, listState, feed.isLoadingMore, onLoadMore)
                            if (!feed.isLoadingMore) {
                                TextButton(
                                    onClick = onLoadMore,
                                    modifier = Modifier.fillMaxWidth().testTag("feed-load-more"),
                                ) { Text("加载更多") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedRow(
    event: FeedEvent,
    project: FeedProject?,
    now: Long,
    pullSummary: FeedPullSummary?,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val target = event.target(project)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = target != null, onClick = onClick)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(event.actorLabel, event.authorAvatarUrl)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(event.actorLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            FeedActionLabel(event.actionLabel)
            val source = event.projectName?.takeIf { it.isNotBlank() } ?: project?.key
            source?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
            val content = event.contentLabel
            val commentAsContent = event.title.isNullOrBlank() && content != null && content == event.noteBody
            content?.takeUnless { commentAsContent }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            pullSummary?.let { FeedPullLabels(it, impliedState(event.actionLabel)) }
            if (commentAsContent) {
                FeedMarkdownPreview(content, onReadMore = onClick.takeIf { target != null })
            }
            event.noteBody?.takeIf { it.isNotBlank() && it != content }?.let {
                FeedMarkdownPreview(it, onReadMore = onClick.takeIf { target != null })
            }
            if (pullSummary == null) {
                event.ref?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
            }
            formatIssueDisplayTime(event.createdAt, now)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            if (target is FeedTarget.Web) {
                Text("在网页查看", style = MaterialTheme.typography.labelSmall, color = colors.primary)
            }
        }
    }
}

@Composable
private fun FeedPullLabels(summary: FeedPullSummary, impliedState: String?) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        summary.state?.takeUnless { it.equals(impliedState, ignoreCase = true) }?.let { FeedStateLabel(it) }
        if (summary.sourceBranch != null || summary.targetBranch != null) {
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.surfaceContainerLow)
                    .border(1.dp, colors.outlineVariant, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                summary.sourceBranch?.let { FeedBranchLabel(it, Modifier.weight(1f, fill = false)) }
                if (summary.sourceBranch != null && summary.targetBranch != null) {
                    Text("→", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
                summary.targetBranch?.let {
                    FeedBranchLabel(it, if (summary.sourceBranch != null) Modifier.widthIn(max = 88.dp) else Modifier)
                }
            }
        }
    }
}

/** 动作本身已经说明的状态，不再重复展示 */
private fun impliedState(action: String): String? = when (action.trim().lowercase(Locale.ROOT)) {
    "opened", "reopened", "created", "open" -> "open"
    "closed", "close" -> "closed"
    "merged", "merge" -> "merged"
    else -> null
}

/** 状态用中性描边样式，和彩色的动作标签区分开 */
@Composable
private fun FeedStateLabel(state: String) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = state,
        style = MaterialTheme.typography.labelSmall,
        color = colors.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
    )
}

@Composable
private fun FeedBranchLabel(branch: String, modifier: Modifier = Modifier) {
    Text(
        text = branch,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun FeedActionLabel(action: String) {
    val (background, foreground) = when (action.trim().lowercase(Locale.ROOT)) {
        "open", "opened", "reopened", "created" -> successPalette()
        "closed" -> dangerPalette()
        "merged" -> mergedPalette()
        else -> accentPalette()
    }
    Text(
        text = action,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = foreground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

private fun ApiError.message(): String = when (this) {
    ApiError.Unauthorized -> "登录状态已失效，请重新登录"
    ApiError.Forbidden -> "没有查看动态的权限"
    ApiError.NotFound -> "项目不存在或无法访问"
    ApiError.Network -> "网络连接失败"
    is ApiError.RateLimited -> "请求过于频繁，请稍后重试"
    else -> "动态加载失败"
}
