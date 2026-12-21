package com.hfad.atomgit.ui.todo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hfad.atomgit.data.model.TodoItem
import com.hfad.atomgit.data.model.TodoKind
import com.hfad.atomgit.data.remote.api.IssueState
import com.hfad.atomgit.data.remote.api.PullState
import com.hfad.atomgit.data.repository.mapping.ownerRepoFromPageUrl
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.ui.components.InboxLayout
import com.hfad.atomgit.ui.components.AtomTopBar
import com.hfad.atomgit.ui.components.SkeletonCardRow
import com.hfad.atomgit.ui.components.SkeletonList
import com.hfad.atomgit.ui.components.pageBackgroundColor

@Composable
fun TodoScreen(
    listState: LazyListState,
    onOpenIssue: (owner: String, repo: String, number: Int) -> Unit,
    onOpenPull: (owner: String, repo: String, number: Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TodoViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    LaunchedEffect(Unit) { viewModel.start() }
    // 用户切换来源或筛选时回到顶部；从详情页返回不动位置
    val filterKey = listOf(state.source, state.issueState, state.pullState, state.projectKey)
    var lastFilterKey by remember { mutableStateOf(filterKey) }
    LaunchedEffect(filterKey) {
        if (lastFilterKey == filterKey) return@LaunchedEffect
        lastFilterKey = filterKey
        listState.scrollToItem(0)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(pageBackgroundColor)
            .testTag("screen-todo"),
    ) {
        Surface(
            color = colors.surface,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AtomTopBar(title = "待办") {
                    CountPill(label = state.countLabel())
                }

                PrimaryTabRow(
                    selectedTabIndex = state.group.ordinal,
                    containerColor = colors.surface,
                    contentColor = colors.onSurface,
                ) {
                    TodoGroup.entries.forEach { group ->
                        Tab(
                            selected = group == state.group,
                            onClick = { viewModel.selectGroup(group) },
                            selectedContentColor = colors.primary,
                            unselectedContentColor = colors.onSurfaceVariant,
                            text = {
                                Text(
                                    text = group.label(),
                                    fontWeight = if (group == state.group) {
                                        FontWeight.SemiBold
                                    } else {
                                        FontWeight.Medium
                                    },
                                )
                            },
                            modifier = Modifier.testTag("todo-group-${group.name}"),
                        )
                    }
                }

                SourceChipRow(
                    sources = TodoSource.sourcesFor(state.group),
                    selected = state.source,
                    onSelect = viewModel::selectSource,
                )
                FilterChipRow(
                    state = state,
                    onSelectIssueState = viewModel::selectIssueState,
                    onSelectPullState = viewModel::selectPullState,
                    onSelectProject = viewModel::selectProject,
                )
            }
        }

        PullToRefreshBox(
            isRefreshing = state.isLoading && state.items.isNotEmpty(),
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            val error = state.error
            when {
                state.isLoading && state.items.isEmpty() -> SkeletonList(loadingLabel = "正在加载待办") { SkeletonCardRow() }
                error != null && state.items.isEmpty() -> EmptyOrError(
                    message = error.toMessage(),
                    onRetry = viewModel::retry,
                )
                state.items.isEmpty() -> EmptyOrError(message = state.emptyMessage())
                else -> TodoList(
                    state = state,
                    listState = listState,
                    onOpenIssue = onOpenIssue,
                    onOpenPull = onOpenPull,
                    onLoadMore = viewModel::loadMore,
                    onRetry = viewModel::retry,
                )
            }
        }
    }
}

@Composable
private fun CountPill(label: String) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = colors.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(colors.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterChipRow(
    state: TodoUiState,
    onSelectIssueState: (IssueState) -> Unit,
    onSelectPullState: (PullState) -> Unit,
    onSelectProject: (String?) -> Unit,
) {
    var pickingProject by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(
                    horizontal = InboxLayout.screenHorizontal,
                    vertical = InboxLayout.filterBarVertical,
                ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.source.supportsIssueState) {
                IssueState.entries.forEach { filter ->
                    TodoFilterChip(
                        selected = state.issueState == filter,
                        onClick = { onSelectIssueState(filter) },
                        label = filter.todoLabel(),
                        testTag = "todo-issue-state-${filter.name}",
                    )
                }
            }
            if (state.source.supportsPullState) {
                PullFilterOptions.forEach { filter ->
                    TodoFilterChip(
                        selected = state.pullState == filter,
                        onClick = { onSelectPullState(filter) },
                        label = filter.todoLabel(),
                        testTag = "todo-pull-state-${filter.name}",
                    )
                }
            }
            TodoFilterChip(
                selected = state.projectKey != null,
                onClick = { pickingProject = true },
                label = state.projectKey ?: "项目",
                showChevron = true,
                testTag = "todo-project",
            )
        }
        if (state.projectKey != null) {
            Text(
                text = "项目筛选仅作用于当前已加载结果",
                modifier = Modifier.padding(
                    start = InboxLayout.screenHorizontal,
                    end = InboxLayout.screenHorizontal,
                    bottom = 8.dp,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
    if (pickingProject) {
        ProjectSheet(
            projects = state.loadedProjects,
            selectedKey = state.projectKey,
            onSelect = { key ->
                onSelectProject(key)
                pickingProject = false
            },
            onDismiss = { pickingProject = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProjectSheet(
    projects: List<String>,
    selectedKey: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
    ) {
        Text(
            text = "项目",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "当前已加载结果",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            ProjectOption(
                label = "全部项目",
                selected = selectedKey == null,
                onClick = { onSelect(null) },
            )
            projects.forEach { project ->
                ProjectOption(
                    label = project,
                    selected = project == selectedKey,
                    onClick = { onSelect(project) },
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ProjectOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        RadioButton(selected = selected, onClick = null)
    }
}

@Composable
private fun TodoFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    testTag: String,
    showChevron: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingIcon = if (showChevron) {
            {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            null
        },
        shape = RoundedCornerShape(999.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = colors.primary,
            selectedLabelColor = colors.onPrimary,
            selectedTrailingIconColor = colors.onPrimary,
            containerColor = colors.surfaceVariant,
            labelColor = colors.onSurfaceVariant,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = colors.outline,
            selectedBorderColor = colors.primary,
        ),
        modifier = Modifier.testTag(testTag),
    )
}

@Composable
private fun SourceChipRow(
    sources: List<TodoSource>,
    selected: TodoSource,
    onSelect: (TodoSource) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(
                horizontal = InboxLayout.screenHorizontal,
                vertical = InboxLayout.filterBarVertical,
            ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        sources.forEach { source ->
            TodoFilterChip(
                selected = source == selected,
                onClick = { onSelect(source) },
                label = source.chipLabel(),
                testTag = "todo-source-${source.name}",
            )
        }
    }
}

@Composable
private fun TodoList(
    state: TodoUiState,
    listState: LazyListState,
    onOpenIssue: (owner: String, repo: String, number: Int) -> Unit,
    onOpenPull: (owner: String, repo: String, number: Int) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("todo-list"),
        contentPadding = PaddingValues(
            start = InboxLayout.listHorizontal,
            end = InboxLayout.listHorizontal,
            top = InboxLayout.listTop,
            bottom = InboxLayout.listBottom,
        ),
        verticalArrangement = Arrangement.spacedBy(InboxLayout.listItemGap),
    ) {
        itemsIndexed(
            items = state.items,
            key = { _, item -> item.dedupeKey },
        ) { _, item ->
            TodoRow(
                item = item,
                onClick = { openTodo(item, onOpenIssue, onOpenPull) },
            )
        }
        if (!state.endReached && !state.isLoading) {
            item(key = "todo-footer") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LaunchedEffect(state.items.size, state.source, state.issueState, state.pullState, state.projectKey) {
                        if (listState.firstVisibleItemIndex > 0 || listState.canScrollForward) {
                            onLoadMore()
                        }
                    }
                    if (state.isLoadingMore) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(8.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
        if (state.error != null) {
            item(key = "todo-error") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    TextButton(onClick = onRetry) {
                        Text(text = "加载失败，点击重试")
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyOrError(
    message: String,
    onRetry: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.surface)
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = colors.primary,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            if (onRetry != null) {
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = onRetry) {
                    Text(text = "重试")
                }
            }
        }
    }
}

private fun openTodo(
    item: TodoItem,
    onOpenIssue: (owner: String, repo: String, number: Int) -> Unit,
    onOpenPull: (owner: String, repo: String, number: Int) -> Unit,
) {
    val (owner, repo) = item.ownerAndRepo() ?: return
    when (item.kind) {
        TodoKind.Issue -> onOpenIssue(owner, repo, item.number)
        TodoKind.PullRequest -> onOpenPull(owner, repo, item.number)
    }
}

/** 列表项上的仓库路径；没有时再从网页地址里取 owner/repo。 */
internal fun TodoItem.ownerAndRepo(): Pair<String, String>? =
    repoPath.splitOwnerRepo() ?: htmlUrl.ownerRepoFromPageUrl().splitOwnerRepo()

/** `owner/repo`；路径非法时返回 null。 */
internal fun String?.splitOwnerRepo(): Pair<String, String>? {
    if (this.isNullOrBlank()) return null
    val slash = indexOf('/')
    if (slash <= 0 || slash == lastIndex) return null
    val owner = substring(0, slash)
    val repo = substring(slash + 1)
    if (owner.isBlank() || repo.isBlank() || repo.contains('/')) return null
    return owner to repo
}

private fun TodoGroup.label(): String = when (this) {
    TodoGroup.Pending -> "待处理"
    TodoGroup.Following -> "跟进"
}

private fun TodoSource.chipLabel(): String = when (this) {
    TodoSource.AssignedIssues -> "指派给我"
    TodoSource.NeedMyApprove -> "待批准"
    TodoSource.NeedMyReview -> "待评审"
    TodoSource.CreatedIssues -> "我的 Issue"
    TodoSource.CreatedPulls -> "我的 PR"
}

private fun TodoUiState.emptyMessage(): String = when {
    projectKey != null -> "当前已加载结果中没有这个项目的待办"
    else -> source.emptyMessage()
}

private fun TodoSource.emptyMessage(): String = when (this) {
    TodoSource.AssignedIssues -> "没有指派给你的 Issue"
    TodoSource.NeedMyApprove -> "没有待你批准的 PR"
    TodoSource.NeedMyReview -> "没有待你评审的 PR"
    TodoSource.CreatedIssues -> "你还没有创建过 Issue"
    TodoSource.CreatedPulls -> "你还没有发起过 PR"
}

private fun IssueState.todoLabel(): String = when (this) {
    IssueState.Open -> "打开"
    IssueState.Closed -> "已关闭"
    IssueState.All -> "全部"
}

private val PullFilterOptions = listOf(
    PullState.Open,
    PullState.Merged,
    PullState.Closed,
    PullState.All,
)

private fun PullState.todoLabel(): String = when (this) {
    PullState.Open -> "打开"
    PullState.Merged -> "已合并"
    PullState.Closed -> "已关闭"
    PullState.All -> "全部"
}

private fun ApiError.toMessage(): String = when (this) {
    ApiError.Unauthorized -> "登录状态已失效"
    ApiError.Forbidden -> "没有查看权限"
    ApiError.Network -> "网络连接失败"
    else -> "加载失败"
}
