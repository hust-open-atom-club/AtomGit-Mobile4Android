package com.hfad.atomgit.ui.notification

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hfad.atomgit.data.model.NotificationTarget
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.ui.components.AtomPullRefreshIndicator
import com.hfad.atomgit.ui.components.InboxLayout
import com.hfad.atomgit.ui.components.AtomTopBar
import com.hfad.atomgit.ui.components.SkeletonAvatarRow
import com.hfad.atomgit.ui.components.SkeletonList
import com.hfad.atomgit.ui.components.pageBackgroundColor
import kotlin.math.absoluteValue
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun NotificationScreen(
    listState: LazyListState,
    onOpenIssue: (owner: String, repo: String, number: Int) -> Unit,
    onOpenPull: (owner: String, repo: String, number: Int) -> Unit,
    onOpenRepo: (owner: String, repo: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NotificationViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    LaunchedEffect(Unit) { viewModel.start() }
    // 用户改筛选条件才回到顶部；从详情页返回时保持原位置
    val filterKey = listOf(
        state.importantOnly,
        state.kindFilter,
        state.selectedProjects.map { it.key },
    )
    var lastFilterKey by remember { mutableStateOf(filterKey) }
    LaunchedEffect(filterKey) {
        if (lastFilterKey == filterKey) return@LaunchedEffect
        lastFilterKey = filterKey
        listState.scrollToItem(0)
    }
    NotificationInbox(
        state = state,
        listState = listState,
        onToggleImportant = viewModel::toggleImportant,
        onClearFilters = viewModel::clearFilters,
        onSelectKind = viewModel::selectKind,
        onChooseProjects = viewModel::openProjectPicker,
        onClosePicker = viewModel::closeProjectPicker,
        onPickerQuery = viewModel::onPickerQuery,
        onTogglePickerProject = viewModel::togglePickerProject,
        onLoadMorePicker = viewModel::loadMorePicker,
        onRetryPicker = viewModel::retryPicker,
        onConfirmPicker = viewModel::confirmPicker,
        onRefresh = viewModel::refresh,
        onRetry = viewModel::retry,
        onLoadMore = viewModel::loadMore,
        onToggleRead = viewModel::toggleRead,
        onStartSelection = viewModel::startSelection,
        onToggleSelected = viewModel::toggleSelected,
        onExitSelection = viewModel::exitSelection,
        onToggleSelectAll = viewModel::toggleSelectAll,
        onMarkSelectedRead = viewModel::markSelectedRead,
        onMarkSelectedUnread = viewModel::markSelectedUnread,
        onMarkAllRead = viewModel::markAllRead,
        onOpen = { thread ->
            viewModel.markRead(thread)
            when (val target = thread.target) {
                is NotificationTarget.Issue -> onOpenIssue(target.owner, target.repo, target.number)
                is NotificationTarget.PullRequest -> onOpenPull(target.owner, target.repo, target.number)
                is NotificationTarget.Web -> {
                    val opened = runCatching { uriHandler.openUri(target.url) }.isSuccess
                    if (!opened) viewModel.showNotice("无法打开网页")
                }
                is NotificationTarget.Repository -> onOpenRepo(target.owner, target.repo)
            }
        },
        modifier = modifier,
    )
}

@Composable
fun NotificationInbox(
    state: NotificationUiState,
    listState: LazyListState,
    onToggleImportant: () -> Unit,
    onClearFilters: () -> Unit,
    onSelectKind: (NotificationKindFilter) -> Unit,
    onChooseProjects: () -> Unit,
    onClosePicker: () -> Unit,
    onPickerQuery: (String) -> Unit,
    onTogglePickerProject: (String) -> Unit,
    onLoadMorePicker: () -> Unit,
    onRetryPicker: () -> Unit,
    onConfirmPicker: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onToggleRead: (NotificationThread) -> Unit,
    onOpen: (NotificationThread) -> Unit,
    onStartSelection: (String) -> Unit,
    onToggleSelected: (String) -> Unit,
    onExitSelection: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onMarkSelectedRead: () -> Unit,
    onMarkSelectedUnread: () -> Unit,
    onMarkAllRead: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmMarkAll by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val selecting = state.selectedThreadKeys != null
    BackHandler(enabled = selecting, onBack = onExitSelection)
    val refreshing = state.isLoading && state.threads.isNotEmpty()
    val pullState = rememberPullToRefreshState()
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(pageBackgroundColor)
            .testTag("screen-notification"),
    ) {
        Surface(color = colors.surface) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (selecting) {
                    val selectedKeys = state.selectedThreadKeys.orEmpty()
                    SelectionTopBar(
                        count = selectedKeys.size,
                        allSelected = state.threads.isNotEmpty() && selectedKeys.size == state.threads.size,
                        canMarkRead = state.threads.any { it.key in selectedKeys && it.unreadIds.isNotEmpty() },
                        canMarkUnread = state.threads.any { thread ->
                            thread.key in selectedKeys && thread.ids.any { it !in thread.unreadIds }
                        },
                        busy = state.selectionBusy,
                        onClose = onExitSelection,
                        onToggleAll = onToggleSelectAll,
                        onMarkRead = onMarkSelectedRead,
                        onMarkUnread = onMarkSelectedUnread,
                    )
                } else {
                    AtomTopBar(
                        title = "通知",
                        actions = {
                            TextButton(
                                onClick = { confirmMarkAll = true },
                                enabled = state.canMarkAllRead,
                                modifier = Modifier.testTag("notification-mark-all-read"),
                            ) {
                                Text(text = "全部已读")
                            }
                        },
                    )
                    FilterRow(
                        state = state,
                        onToggleImportant = onToggleImportant,
                        onClearFilters = onClearFilters,
                        onSelectKind = onSelectKind,
                        onChooseProjects = onChooseProjects,
                    )
                }
                val notice = state.notice
                if (state.partialFailures.isNotEmpty() || notice != null) {
                    Column(
                        modifier = Modifier.padding(
                            horizontal = InboxLayout.screenHorizontal,
                            vertical = 4.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (state.partialFailures.isNotEmpty()) {
                            Text(
                                text = "有 ${state.partialFailures.size} 个仓库没有同步",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        if (notice != null) {
                            Text(
                                text = notice,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.error,
                            )
                        }
                    }
                }
            }
        }

        if (confirmMarkAll) {
            AlertDialog(
                onDismissRequest = { confirmMarkAll = false },
                title = { Text(text = "全部标为已读") },
                text = { Text(text = "当前范围内的未读都会标为已读，还没加载出来的也会一起处理。") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmMarkAll = false
                            onMarkAllRead()
                        },
                    ) {
                        Text(text = "全部已读")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmMarkAll = false }) {
                        Text(text = "取消")
                    }
                },
            )
        }

        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            state = pullState,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                AtomPullRefreshIndicator(
                    state = pullState,
                    isRefreshing = refreshing,
                )
            },
        ) {
            val error = state.error
            when {
                state.isLoading && state.threads.isEmpty() -> SkeletonList(loadingLabel = "正在加载通知") { SkeletonAvatarRow(withDivider = true) }
                error != null && state.threads.isEmpty() -> MessageState(
                    message = error.toMessage(),
                    onRetry = onRetry,
                )
                state.needsProjectSelection -> MessageState(
                    message = "选择项目查看通知",
                    actionLabel = "选择项目",
                    onAction = onChooseProjects,
                )
                state.threads.isEmpty() -> MessageState(message = state.emptyMessage())
                else -> NotificationList(
                    state = state,
                    listState = listState,
                    onOpen = onOpen,
                    onToggleRead = onToggleRead,
                    onStartSelection = onStartSelection,
                    onToggleSelected = onToggleSelected,
                    onLoadMore = onLoadMore,
                    onRetry = onRetry,
                )
            }
        }
    }
    state.picker?.let { picker ->
        ProjectPickerSheet(
            picker = picker,
            onQuery = onPickerQuery,
            onToggle = onTogglePickerProject,
            onLoadMore = onLoadMorePicker,
            onRetry = onRetryPicker,
            onConfirm = onConfirmPicker,
            onDismiss = onClosePicker,
        )
    }
}

@Composable
private fun FilterRow(
    state: NotificationUiState,
    onToggleImportant: () -> Unit,
    onClearFilters: () -> Unit,
    onSelectKind: (NotificationKindFilter) -> Unit,
    onChooseProjects: () -> Unit,
) {
    var sheet by remember { mutableStateOf<FilterSheet?>(null) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(
                horizontal = InboxLayout.screenHorizontal,
                vertical = InboxLayout.filterBarVertical,
            ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.hasActiveFilter) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ClearFiltersButton(onClick = onClearFilters)
                InboxChip(
                    label = state.kindFilter.chipLabel(),
                    selected = state.kindFilter != NotificationKindFilter.All,
                    showChevron = true,
                    onClick = { sheet = FilterSheet.Inbox },
                    testTag = "notification-inbox",
                )
            }
        } else {
            InboxChip(
                label = state.kindFilter.chipLabel(),
                selected = false,
                showChevron = true,
                onClick = { sheet = FilterSheet.Inbox },
                testTag = "notification-inbox",
            )
        }
        InboxChip(
            label = "重点",
            selected = state.importantOnly,
            showChevron = false,
            onClick = onToggleImportant,
            testTag = "notification-important",
        )
        InboxChip(
            label = state.coverageLabel,
            selected = !state.needsProjectSelection,
            showChevron = true,
            onClick = onChooseProjects,
            testTag = "notification-projects",
        )
    }
    when (sheet) {
        FilterSheet.Inbox -> ChoiceSheet(
            title = "收件箱",
            options = NotificationKindFilter.entries
                .filter { it != NotificationKindFilter.All }
                .map { Choice(it.name, it.chipLabel()) },
            selectedKey = state.kindFilter.name,
            onSelect = { key ->
                onSelectKind(NotificationKindFilter.valueOf(key))
                sheet = null
            },
            onDismiss = { sheet = null },
        )
        null -> Unit
    }
}

private enum class FilterSheet { Inbox }

private data class Choice(val key: String, val label: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceSheet(
    title: String,
    options: List<Choice>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.onSurface,
        tonalElevation = 0.dp,
    ) {
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            options.forEach { option ->
                val selected = option.key == selectedKey
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onSelect(option.key) }
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = option.label,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    RadioButton(
                        selected = selected,
                        onClick = null,
                        colors = RadioButtonDefaults.colors(
                            selectedColor = colors.primary,
                            unselectedColor = colors.onSurfaceVariant,
                        ),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ClearFiltersButton(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(32.dp)
            .border(width = 1.dp, color = colors.outlineVariant, shape = CircleShape)
            .background(colors.surfaceContainerHigh, CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .testTag("notification-clear-filters"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = "清除筛选",
            tint = colors.onSurface,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun InboxChip(
    label: String,
    selected: Boolean,
    showChevron: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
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
        shape = MaterialTheme.shapes.extraLarge,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = colors.primary,
            selectedLabelColor = colors.onPrimary,
            selectedTrailingIconColor = colors.onPrimary,
            containerColor = colors.surfaceContainerHigh,
            labelColor = colors.onSurface,
            iconColor = colors.onSurface,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = colors.outlineVariant,
            selectedBorderColor = colors.primary,
        ),
        modifier = Modifier.testTag(testTag),
    )
}

@Composable
private fun NotificationList(
    state: NotificationUiState,
    listState: LazyListState,
    onOpen: (NotificationThread) -> Unit,
    onToggleRead: (NotificationThread) -> Unit,
    onStartSelection: (String) -> Unit,
    onToggleSelected: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("notification-list"),
        contentPadding = PaddingValues(
            top = InboxLayout.listTop,
            bottom = InboxLayout.listBottom,
        ),
    ) {
        items(
            items = state.threads,
            key = { it.key },
        ) { thread ->
            val selecting = state.selectedThreadKeys != null
            SwipeableNotificationRow(
                thread = thread,
                selecting = selecting,
                selected = thread.key in state.selectedThreadKeys.orEmpty(),
                onOpen = {
                    if (selecting) onToggleSelected(thread.key) else onOpen(thread)
                },
                onLongPress = { onStartSelection(thread.key) },
                onToggleRead = { onToggleRead(thread) },
            )
        }
        if (!state.endReached && !state.isLoading) {
            item(key = "notification-footer") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LaunchedEffect(state.threads.size, state.kindFilter, state.importantOnly) {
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
            item(key = "notification-error") {
                Box(
                    modifier = Modifier.fillMaxWidth(),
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

private val SwipeCheckStart = Color(0xFFC8E6C9)
private val SwipeCheckEnd = Color(0xFF2E7D32)
private val SwipeUnreadStart = Color(0xFFC5CAE9)
private val SwipeUnreadEnd = Color(0xFF3949AB)

@Composable
private fun SwipeableNotificationRow(
    thread: NotificationThread,
    selecting: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onToggleRead: () -> Unit,
) {
    val density = LocalDensity.current
    val latestToggle = rememberUpdatedState(onToggleRead)
    // 约拖出行宽 28% 松手即结算。
    val dismissState = rememberSwipeToDismissBoxState(
        positionalThreshold = { distance -> distance * 0.28f },
    )
    // 背景图标锁定本次滑动意图；onDismiss 必须稳定，否则 settled 在 EndToStart 时会反复回调导致闪烁。
    var showCheck by remember(thread.key) { mutableStateOf(thread.unread) }
    val dismissConsumed = remember(thread.key) { AtomicBoolean(false) }
    val onDismiss = remember(thread.key) {
        { direction: SwipeToDismissBoxValue ->
            if (direction == SwipeToDismissBoxValue.EndToStart &&
                dismissConsumed.compareAndSet(false, true)
            ) {
                latestToggle.value()
            }
        }
    }
    LaunchedEffect(dismissState.settledValue) {
        when (dismissState.settledValue) {
            SwipeToDismissBoxValue.Settled -> {
                showCheck = thread.unread
                dismissConsumed.set(false)
            }
            SwipeToDismissBoxValue.EndToStart -> {
                // 收件箱标已读后条目会从列表移除；若仍留在树上（事件/@我），再弹回。
                kotlinx.coroutines.yield()
                if (dismissState.settledValue == SwipeToDismissBoxValue.EndToStart) {
                    dismissState.reset()
                }
            }
            else -> Unit
        }
    }
    if (selecting) {
        NotificationRow(
            thread = thread,
            onClick = onOpen,
            selected = selected,
            selecting = true,
        )
        return
    }
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        onDismiss = onDismiss,
        backgroundContent = {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.CenterEnd,
            ) {
                val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                val progress = (dismissState.requireOffset().absoluteValue / (widthPx * 0.36f))
                    .coerceIn(0f, 1f)
                val scale = 0.55f + progress * 0.85f
                val alpha = 0.35f + progress * 0.65f
                Icon(
                    imageVector = if (showCheck) Icons.Outlined.Check else Icons.Outlined.Notifications,
                    contentDescription = if (showCheck) "标为已读" else "标为未读",
                    tint = if (showCheck) {
                        lerp(SwipeCheckStart, SwipeCheckEnd, progress)
                    } else {
                        lerp(SwipeUnreadStart, SwipeUnreadEnd, progress)
                    },
                    modifier = Modifier
                        .padding(end = 22.dp)
                        .size(28.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        },
                )
            }
        },
    ) {
        NotificationRow(
            thread = thread,
            onClick = onOpen,
            onLongClick = onLongPress,
        )
    }
}

@Composable
private fun SelectionTopBar(
    count: Int,
    allSelected: Boolean,
    canMarkRead: Boolean,
    canMarkUnread: Boolean,
    busy: Boolean,
    onClose: () -> Unit,
    onToggleAll: () -> Unit,
    onMarkRead: () -> Unit,
    onMarkUnread: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("notification-selection-bar"),
        color = colors.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(InboxLayout.titleBarHeight)
                .padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("notification-selection-close"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "退出多选",
                )
            }
            Text(
                text = "已选 $count",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(
                onClick = onToggleAll,
                enabled = !busy,
                modifier = Modifier.testTag("notification-selection-all"),
            ) {
                Text(text = if (allSelected) "取消" else "全选")
            }
            TextButton(
                onClick = onMarkRead,
                enabled = !busy && canMarkRead,
                modifier = Modifier.testTag("notification-selection-read"),
            ) {
                Text(text = "已读")
            }
            TextButton(
                onClick = onMarkUnread,
                enabled = !busy && canMarkUnread,
                modifier = Modifier.testTag("notification-selection-unread"),
            ) {
                Text(text = "未读")
            }
        }
    }
}

@Composable
private fun MessageState(
    message: String,
    onRetry: (() -> Unit)? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (onRetry != null) {
                TextButton(onClick = onRetry) {
                    Text(text = "重试")
                }
            }
            if (actionLabel != null && onAction != null) {
                TextButton(
                    onClick = onAction,
                    modifier = Modifier.testTag("notification-choose-projects"),
                ) {
                    Text(text = actionLabel)
                }
            }
        }
    }
}

private fun NotificationKindFilter.chipLabel(): String = when (this) {
    NotificationKindFilter.All -> "收件箱"
    NotificationKindFilter.Event -> "事件"
    NotificationKindFilter.Mention -> "@我"
    NotificationKindFilter.Read -> "已读"
}

private fun NotificationUiState.emptyMessage(): String = when {
    needsProjectSelection -> "选择项目查看通知"
    importantOnly -> "没有重点通知"
    kindFilter == NotificationKindFilter.Read -> "没有已读通知"
    kindFilter == NotificationKindFilter.All -> "没有未读通知"
    kindFilter != NotificationKindFilter.All -> "没有这类通知"
    else -> "没有通知"
}

private fun ApiError.toMessage(): String = when (this) {
    ApiError.Unauthorized -> "登录状态已失效"
    ApiError.Forbidden -> "没有查看权限"
    ApiError.Network -> "网络连接失败"
    else -> "加载失败"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProjectPickerSheet(
    picker: NotificationProjectPickerState,
    onQuery: (String) -> Unit,
    onToggle: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.onSurface,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .testTag("notification-project-picker"),
        ) {
            Text(
                text = "选择项目",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "最多选择 $NotificationProjectCap 个，当前覆盖 ${picker.draftKeys.size} 个",
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            OutlinedTextField(
                value = picker.query,
                onValueChange = onQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("notification-project-search"),
                singleLine = true,
                placeholder = { Text(text = "搜索我的项目") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            )
            when {
                picker.isLoading && picker.items.isEmpty() -> Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
                picker.error != null && picker.items.isEmpty() -> Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = picker.error.toMessage(),
                            color = colors.onSurfaceVariant,
                        )
                        TextButton(onClick = onRetry) { Text(text = "重试") }
                    }
                }
                picker.items.isEmpty() -> Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "没有可选择的项目",
                        color = colors.onSurfaceVariant,
                    )
                }
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                ) {
                    items(picker.items, key = { it.key }) { project ->
                        val checked = project.key in picker.draftKeys
                        val enabled = checked || picker.draftKeys.size < NotificationProjectCap
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(enabled = enabled) { onToggle(project.key) }
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .testTag("notification-project-${project.key}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = project.label,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Checkbox(
                                checked = checked,
                                onCheckedChange = null,
                                enabled = enabled,
                                colors = CheckboxDefaults.colors(checkedColor = colors.primary),
                            )
                        }
                    }
                    if (!picker.endReached || picker.error != null) {
                        item(key = "picker-footer") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (picker.error != null) {
                                    TextButton(
                                        onClick = onRetry,
                                        modifier = Modifier.testTag("notification-project-retry"),
                                    ) {
                                        Text(text = "加载失败，点击重试")
                                    }
                                } else {
                                    LaunchedEffect(picker.items.size) {
                                        if (listState.canScrollForward || picker.items.isNotEmpty()) {
                                            onLoadMore()
                                        }
                                    }
                                    if (picker.isLoadingMore) {
                                        CircularProgressIndicator(strokeWidth = 2.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) { Text(text = "取消") }
                TextButton(
                    onClick = onConfirm,
                    modifier = Modifier.testTag("notification-project-confirm"),
                ) {
                    Text(text = "确定")
                }
            }
        }
    }
}
