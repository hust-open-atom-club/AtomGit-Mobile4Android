package com.hfad.atomgit.ui.issue

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import android.provider.Settings
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hfad.atomgit.data.model.IssueComment
import com.hfad.atomgit.data.model.IssueDetail
import com.hfad.atomgit.data.model.IssueLabel
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.navigation.IssueDetailRoute
import com.hfad.atomgit.ui.components.AtomPullRefreshIndicator
import com.hfad.atomgit.ui.components.AtomTopBar
import com.hfad.atomgit.ui.components.CopyLinkIcon
import com.hfad.atomgit.ui.components.OpenInWebArrow
import com.hfad.atomgit.ui.components.copyShareLink
import com.hfad.atomgit.ui.components.Avatar
import com.hfad.atomgit.ui.components.M3LowCard
import com.hfad.atomgit.ui.components.pageBackgroundColor
import com.hfad.atomgit.data.repository.mapping.parseNotificationTime
import com.hfad.atomgit.ui.theme.accentPalette
import com.hfad.atomgit.ui.theme.dangerPalette
import com.hfad.atomgit.ui.theme.mergedPalette
import com.hfad.atomgit.ui.theme.successPalette
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun IssueDetailScreen(
    route: IssueDetailRoute,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: IssueDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(route.owner, route.repo, route.number) {
        viewModel.start(route.owner, route.repo, route.number)
    }
    IssueDetailContent(
        state = state,
        onBack = onBack,
        onRefresh = viewModel::refresh,
        onRetry = viewModel::retry,
        onRetryComments = viewModel::retryComments,
        onLoadMoreComments = viewModel::loadMoreComments,
        onDraftChange = viewModel::updateDraft,
        onPostComment = viewModel::postComment,
        onClose = viewModel::close,
        commentId = route.commentId,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IssueDetailContent(
    state: IssueDetailUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onRetryComments: () -> Unit,
    onLoadMoreComments: () -> Unit,
    onDraftChange: (String) -> Unit,
    onPostComment: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    commentId: Long? = null,
) {
    val uriHandler = LocalUriHandler.current
    val listState = rememberLazyListState()
    var locationHandled by remember(state.owner, state.repo, state.number, commentId) { mutableStateOf(false) }
    var highlightedCommentId by remember { mutableStateOf<Long?>(null) }
    val commentHighlight = remember { Animatable(0f) }
    val context = LocalContext.current
    val reduceMotion = remember {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
    val location = issueCommentLocation(state, commentId)
    LaunchedEffect(location, locationHandled, commentId) {
        if (locationHandled) return@LaunchedEffect
        when (location) {
            is IssueCommentLocation.Found -> {
                snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > location.itemIndex }
                try {
                    if (reduceMotion) {
                        listState.scrollToItem(location.itemIndex)
                    } else {
                        val durationScale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
                        withContext(object : MotionDurationScale {
                            override val scaleFactor = durationScale * 2.5f
                        }) {
                            listState.animateScrollToItem(location.itemIndex)
                        }
                    }
                    highlightedCommentId = commentId
                } finally {
                    locationHandled = true
                }
            }
            IssueCommentLocation.LoadMore -> onLoadMoreComments()
            else -> Unit
        }
    }
    LaunchedEffect(highlightedCommentId) {
        val target = highlightedCommentId ?: return@LaunchedEffect
        commentHighlight.snapTo(0f)
        if (!reduceMotion) {
            repeat(2) {
                commentHighlight.animateTo(1f, tween(220))
                delay(80.milliseconds)
                commentHighlight.animateTo(0f, tween(380))
                delay(120.milliseconds)
            }
        }
        if (highlightedCommentId == target) highlightedCommentId = null
    }
    var confirmClose by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val pageUrl = issuePageUrl(state.issue?.htmlUrl, state.owner, state.repo, state.number)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(pageBackgroundColor)
            .testTag("screen-issue-detail"),
    ) {
        IssueTopBar(
            pageUrl = pageUrl,
            canClose = state.issue?.isClosed() == false && !state.isPosting,
            closing = state.isClosing,
            onBack = onBack,
            onOpenWeb = { openIssuePage(uriHandler, pageUrl) { notice = it } },
            onClose = { confirmClose = true },
        )
        if (!locationHandled && commentId != null && state.issue != null) {
            val locationMessage = when {
                location == IssueCommentLocation.Missing -> "未找到这条评论，可能已被删除"
                state.commentsError != null -> "评论定位失败，请重试加载评论"
                else -> "正在定位评论…"
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = locationMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).testTag("issue-comment-location"),
                )
                if (state.commentsError != null) {
                    TextButton(onClick = onRetryComments) { Text("重试") }
                }
            }
        }
        val refreshing = state.isLoading && state.issue != null
        val pullState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            state = pullState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            indicator = { AtomPullRefreshIndicator(pullState, refreshing) },
        ) {
        when {
            state.issue == null && state.isLoading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            state.issue == null && state.error != null -> {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(state.error.issueMessage())
                    TextButton(onClick = onRetry) { Text("重试") }
                    TextButton(
                        onClick = { openIssuePage(uriHandler, pageUrl) { notice = it } },
                        modifier = Modifier.testTag("issue-open-web"),
                    ) {
                        Text("在网页打开")
                    }
                }
            }
            state.issue != null -> {
                val issue = state.issue
                val nowMillis = remember { System.currentTimeMillis() }
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        state.syncMessage?.let { message ->
                            item(key = "sync") {
                                Text(
                                    text = message,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                        .testTag("issue-sync"),
                                )
                            }
                        }
                        state.error?.let { error ->
                            item(key = "issue-error") {
                                InlineMessage(error.issueMessage(), "重试", onRetry)
                            }
                        }
                        item(key = "header") {
                            IssueHeader(
                                issue = issue,
                                owner = state.owner,
                                repo = state.repo,
                                nowMillis = nowMillis,
                            )
                        }
                        item(key = "comments-divider") {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(top = 16.dp),
                            )
                            IssueCommentsSectionTitle(count = state.comments.size)
                        }
                        itemsIndexed(
                            items = state.comments,
                            key = { index, comment ->
                                comment.id?.let { "comment-$it" } ?: "comment-$index"
                            },
                        ) { index, comment ->
                            CommentTimelineRow(
                                comment = comment,
                                nowMillis = nowMillis,
                                showConnector = index < state.comments.lastIndex || !state.commentsEndReached,
                                highlightProgress = if (comment.id != null && comment.id == highlightedCommentId) {
                                    commentHighlight.value
                                } else 0f,
                            )
                        }
                        if (state.comments.isEmpty() && state.commentsError == null && !state.isLoadingComments) {
                            item(key = "comments-empty") {
                                Text(
                                    text = "还没有评论",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                )
                            }
                        }
                        if (state.commentsError != null) {
                            item(key = "comments-error") {
                                InlineMessage(state.commentsError.commentsMessage(), "重试", onRetryComments)
                            }
                        } else if (!state.commentsEndReached && state.comments.isNotEmpty()) {
                            item(key = "comments-more") {
                                Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                                    if (state.isLoadingComments) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(24.dp),
                                            color = MaterialTheme.colorScheme.primary,
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        TextButton(onClick = onLoadMoreComments) { Text("更多评论") }
                                    }
                                }
                            }
                        }
                        item(key = "issue-journey") {
                            IssueJourneyPanel(issue = issue, nowMillis = nowMillis)
                        }
                    }
                }
            }
        }
        }
        val loaded = state.issue != null
        if (loaded) {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                state.closeNotice?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("issue-close-notice"),
                    )
                }
                state.closeError?.let { error ->
                    Text(
                        text = error.closeMessage(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("issue-close-error"),
                    )
                }
                CommentComposer(
                    draft = state.draft,
                    posting = state.isPosting,
                    error = state.postError?.commentPostMessage(),
                    onDraftChange = onDraftChange,
                    onPost = onPostComment,
                )
            }
        }
    }
    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text("关闭 Issue") },
            text = { Text("关闭后它不再出现在打开的待办里。这不会删除讨论记录。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClose = false
                        onClose()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) { Text("关闭") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClose = false }) { Text("取消") }
            },
        )
    }
    notice?.let { text ->
        AlertDialog(
            onDismissRequest = { notice = null },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = { notice = null }) { Text("知道了") }
            },
        )
    }
}

@Composable
private fun IssueTopBar(
    pageUrl: String,
    canClose: Boolean,
    closing: Boolean,
    onBack: () -> Unit,
    onOpenWeb: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    AtomTopBar(onBack = onBack, backTestTag = "issue-detail-back") {
        if (canClose) {
            TextButton(
                onClick = onClose,
                enabled = !closing,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("issue-close"),
                contentPadding = PaddingValues(horizontal = 12.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
            ) {
                if (closing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colors.error,
                    )
                } else {
                    Text("关闭", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        IconButton(
            onClick = { copyShareLink(context, pageUrl) },
            enabled = pageUrl.startsWith("http"),
            modifier = Modifier.testTag("issue-copy-link"),
        ) {
            Icon(CopyLinkIcon, contentDescription = "复制分享链接")
        }
        IconButton(
            onClick = onOpenWeb,
            modifier = Modifier.testTag("issue-open-web-icon"),
        ) {
            Icon(OpenInWebArrow, contentDescription = "在网页打开")
        }
    }
}

@Composable
private fun IssueHeader(
    issue: IssueDetail,
    owner: String,
    repo: String,
    nowMillis: Long,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IssueRepoRow(issue, owner, repo)
        Text(
            text = issue.title?.trim()?.takeIf { it.isNotEmpty() } ?: "#${issue.number}",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        IssueStatusRow(issue)
        IssueAuthorRow(issue, nowMillis)
        if (issue.assignees.isNotEmpty()) {
            Text(
                text = "指派给 ${issue.assignees.joinToString("、")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IssueBodyPanel(body = issue.body)
    }
}

@Composable
private fun IssueBodyPanel(body: String?) {
    M3LowCard(Modifier.fillMaxWidth()) {
        IssueMarkdownContent(
            content = body,
            placeholder = "（无描述）",
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun IssueCommentsSectionTitle(count: Int) {
    val label = if (count > 0) "评论（$count）" else "评论"
    Text(
        text = label,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { heading() },
    )
}

@Composable
private fun IssueStatusRow(issue: IssueDetail) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        issue.displayStateLabel()?.let { label ->
            val closed = label.contains("关闭")
            val (background, foreground) = if (closed) {
                mergedPalette()
            } else {
                statusColors(label)
            }
            StatusChip(
                text = label,
                icon = if (closed) Icons.Outlined.CheckCircle else null,
                background = background,
                foreground = foreground,
            )
        }
        issue.issueState?.takeIf { it.isNotBlank() }?.let { business ->
            val (bg, fg) = statusColors(business)
            StatusChip(text = business, background = bg, foreground = fg)
        }
        issue.labels.forEach { label ->
            IssueLabelChip(label, dark)
        }
    }
}

@Composable
private fun IssueRepoRow(issue: IssueDetail, owner: String, repo: String) {
    val repoLabel = formatRepoLabel(issue.repoPath, owner, repo)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.testTag("issue-repo-row"),
    ) {
        Avatar(name = repoLabel, avatarUrl = issue.repoAvatarUrl, size = 28.dp)
        Text(
            text = if (issue.title?.isNotBlank() == true) {
                "$repoLabel  #${issue.number}"
            } else {
                repoLabel
            },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun IssueLabelChip(label: IssueLabel, dark: Boolean) {
    val colors = MaterialTheme.colorScheme
    val parsed = parseLabelColor(label.color, dark)
    val (bg, fg) = parsed ?: (colors.primaryContainer to colors.onPrimaryContainer)
    StatusChip(text = label.name, background = bg, foreground = fg)
}

private enum class IssueJourneyKind {
    Created,
    LabelsAdded,
    Commented,
    Updated,
    Closed,
}

private data class IssueJourneyEvent(
    val millis: Long,
    val rawAt: String?,
    val kind: IssueJourneyKind,
    val actorLogin: String,
    val labels: List<IssueLabel> = emptyList(),
    val detailLine: String? = null,
    val issueNumber: Int? = null,
)

private fun buildIssueJourney(issue: IssueDetail): List<IssueJourneyEvent> {
    val events = mutableListOf<IssueJourneyEvent>()
    val created = parseNotificationTime(issue.createdAt)
    val createdAuthor = issue.authorLogin?.takeIf { it.isNotBlank() } ?: issue.authorLabel
    if (created != null) {
        events += IssueJourneyEvent(
            millis = created,
            rawAt = issue.createdAt,
            kind = IssueJourneyKind.Created,
            actorLogin = createdAuthor,
        )
        if (issue.labels.isNotEmpty()) {
            events += IssueJourneyEvent(
                millis = created + 1,
                rawAt = issue.createdAt,
                kind = IssueJourneyKind.LabelsAdded,
                actorLogin = createdAuthor,
                labels = issue.labels,
            )
        }
    }
    val updated = parseNotificationTime(issue.updatedAt)
    if (updated != null && updated != created) {
        val isClosed = issue.state?.trim()?.lowercase(Locale.US) == "closed"
        val author = issue.authorLogin?.takeIf { it.isNotBlank() } ?: issue.authorLabel
        if (isClosed) {
            events += IssueJourneyEvent(
                millis = updated,
                rawAt = issue.updatedAt,
                kind = IssueJourneyKind.Closed,
                actorLogin = author,
                issueNumber = issue.number,
            )
        } else {
            val pieces = buildList {
                issue.displayStateLabel()?.let { add("状态：$it") }
                issue.issueState?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
            events += IssueJourneyEvent(
                millis = updated,
                rawAt = issue.updatedAt,
                kind = IssueJourneyKind.Updated,
                actorLogin = author,
                detailLine = pieces.takeIf { it.isNotEmpty() }?.joinToString(" · "),
            )
        }
    }
    return events.sortedBy { it.millis }
}

@Composable
private fun IssueJourneyPanel(
    issue: IssueDetail,
    nowMillis: Long,
) {
    val events = remember(issue) { buildIssueJourney(issue) }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val panelBackground = MaterialTheme.colorScheme.surfaceContainerLow
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .background(panelBackground)
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .testTag("issue-journey"),
    ) {
        Text(
            text = "历程",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(8.dp))
        if (events.isEmpty()) {
            Text(
                text = "暂无历程记录",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            events.forEachIndexed { index, event ->
                JourneyTimelineRow(
                    event = event,
                    nowMillis = nowMillis,
                    showConnector = index < events.lastIndex,
                    dark = dark,
                )
            }
        }
    }
}

@Composable
private fun JourneyTimelineRow(
    event: IssueJourneyEvent,
    nowMillis: Long,
    showConnector: Boolean,
    dark: Boolean,
) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(vertical = 4.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(32.dp)
                .fillMaxHeight(),
        ) {
            JourneyEventIcon(kind = event.kind)
            if (showConnector) {
                Box(
                    Modifier
                        .padding(top = 4.dp)
                        .width(2.dp)
                        .weight(1f)
                        .background(lineColor),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(
            Modifier
                .weight(1f)
                .padding(bottom = if (showConnector) 8.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            when (event.kind) {
                IssueJourneyKind.LabelsAdded -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        JourneyActorActionText(
                            actorLogin = event.actorLogin,
                            action = "添加了",
                        )
                        event.labels.forEach { label ->
                            IssueLabelChip(label, dark)
                        }
                    }
                }
                else -> {
                    JourneyActorActionText(
                        actorLogin = event.actorLogin,
                        action = journeyActionSuffix(event),
                    )
                }
            }
            event.detailLine?.let { detail ->
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = formatIssueDisplayTime(event.rawAt, nowMillis)
                    ?: formatJourneyTimestamp(event.millis),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun JourneyActorActionText(actorLogin: String, action: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = actorLogin,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = action,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun JourneyEventIcon(kind: IssueJourneyKind) {
    val purpleClose = kind == IssueJourneyKind.Closed
    val (icon, tint) = when (kind) {
        IssueJourneyKind.Created -> Icons.Outlined.Add to MaterialTheme.colorScheme.onSurfaceVariant
        IssueJourneyKind.LabelsAdded -> Icons.Outlined.Star to MaterialTheme.colorScheme.onSurfaceVariant
        IssueJourneyKind.Commented -> Icons.Outlined.Create to MaterialTheme.colorScheme.onSurfaceVariant
        IssueJourneyKind.Updated -> Icons.Outlined.Create to MaterialTheme.colorScheme.onSurfaceVariant
        IssueJourneyKind.Closed -> Icons.Outlined.CheckCircle to mergedPalette().second
    }
    val background = when {
        purpleClose -> mergedPalette().first
        else -> MaterialTheme.colorScheme.surface
    }
    Box(
        Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(background)
            .then(
                if (!purpleClose) {
                    Modifier.border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = CircleShape,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp),
        )
    }
}

private fun journeyActionSuffix(event: IssueJourneyEvent): String = when (event.kind) {
    IssueJourneyKind.Created -> "创建了 Issue"
    IssueJourneyKind.LabelsAdded -> "添加了"
    IssueJourneyKind.Commented -> "发表了评论"
    IssueJourneyKind.Updated -> "更新了 Issue"
    IssueJourneyKind.Closed -> {
        val n = event.issueNumber
        if (n != null) "已在 #$n 中关闭了这个" else "关闭了这个"
    }
}

private fun formatJourneyTimestamp(millis: Long): String {
    val formatter = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    return formatter.format(java.util.Date(millis))
}

private fun formatRepoLabel(repoPath: String?, owner: String, repo: String): String {
    val raw = repoPath?.takeIf { it.isNotBlank() } ?: "$owner/$repo"
    return raw.split('/').joinToString(" / ")
}

private fun parseLabelColor(raw: String?, dark: Boolean): Pair<Color, Color>? {
    if (raw.isNullOrBlank()) return null
    val hex = raw.trim().removePrefix("#")
    val rgb = when (hex.length) {
        6 -> hex.toLongOrNull(16)
        3 -> hex.map { "$it$it" }.joinToString("").toLongOrNull(16)
        else -> null
    } ?: return null
    val base = Color(0xFF000000L or rgb)
    val background = base.copy(alpha = if (dark) 0.28f else 0.14f)
    val foreground = if (dark) base.copy(alpha = 0.95f) else base
    return background to foreground
}

@Composable
private fun IssueAuthorRow(issue: IssueDetail, nowMillis: Long) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(
            name = issue.authorLabel,
            avatarUrl = issue.authorAvatarUrl,
            size = 40.dp,
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
            val login = issue.authorLogin?.takeIf { it.isNotBlank() }
            val displayName = issue.authorName?.takeIf { it.isNotBlank() && it != login }
            Text(
                text = displayName ?: login ?: issue.authorLabel,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (displayName != null && login != null) {
                    Text(
                        text = "@$login · ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                IssueTimeText(
                    raw = issue.createdAt,
                    nowMillis = nowMillis,
                    modifier = Modifier.testTag("issue-created-at"),
                )
            }
        }
    }
}

@Composable
private fun CommentTimelineRow(
    comment: IssueComment,
    nowMillis: Long,
    showConnector: Boolean,
    highlightProgress: Float = 0f,
) {
    val colors = MaterialTheme.colorScheme
    val rail = colors.outlineVariant
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("issue-comment-${comment.id}")
            .drawBehind {
                if (!showConnector || size.height <= 0f) return@drawBehind
                val x = 16.dp.toPx()
                val y = 40.dp.toPx()
                drawLine(
                    color = rail,
                    start = Offset(x, y),
                    end = Offset(x, size.height),
                    strokeWidth = 2.dp.toPx(),
                )
            }
            .then(
                if (highlightProgress > 0f) Modifier
                    .background(colors.primaryContainer.copy(alpha = 0.35f * highlightProgress), MaterialTheme.shapes.small)
                    .border(1.dp, colors.primary.copy(alpha = 0.5f * highlightProgress), MaterialTheme.shapes.small)
                else Modifier,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Avatar(
                name = comment.authorLabel,
                avatarUrl = comment.authorAvatarUrl,
                size = 32.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = comment.authorLogin ?: comment.authorLabel,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IssueTimeText(
                    raw = comment.createdAt,
                    nowMillis = nowMillis,
                    modifier = Modifier.testTag("comment-created-at"),
                )
                IssueMarkdownContent(
                    content = comment.body,
                    placeholder = "（无内容）",
                    compact = true,
                )
            }
        }
    }
}

@Composable
private fun SendCommentButton(
    enabled: Boolean,
    posting: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(48.dp)
            .testTag("issue-comment-send"),
        shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
            disabledContainerColor = colors.surfaceVariant,
            disabledContentColor = colors.onSurfaceVariant,
        ),
    ) {
        if (posting) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = if (enabled) colors.onPrimary else colors.onSurfaceVariant,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = "发送",
            )
        }
    }
}

@Composable
private fun CommentComposer(
    draft: String,
    posting: Boolean,
    error: String?,
    onDraftChange: (String) -> Unit,
    onPost: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val canSend = draft.isNotBlank() && !posting
    val fieldShape = MaterialTheme.shapes.extraLarge
    Column(Modifier.fillMaxWidth()) {
        error?.let {
            Text(
                text = it,
                color = colors.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicTextField(
                value = draft,
                onValueChange = onDraftChange,
                enabled = !posting,
                modifier = Modifier
                    .weight(1f)
                    .clip(fieldShape)
                    .background(colors.surfaceContainerLow)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("issue-comment-input"),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                maxLines = 8,
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        if (draft.isEmpty()) {
                            Text(
                                text = "写下评论",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        inner()
                    }
                },
            )
            SendCommentButton(enabled = canSend, posting = posting, onClick = onPost)
        }
    }
}

@Composable
private fun InlineMessage(message: String, action: String, onAction: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onAction) { Text(action) }
    }
}

@Composable
private fun StatusChip(
    text: String,
    background: Color,
    foreground: Color,
    icon: ImageVector? = null,
) {
    Row(
        modifier = Modifier
            .clip(MaterialTheme.shapes.extraLarge)
            .background(background)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        icon?.let {
            Icon(
                imageVector = it,
                contentDescription = null,
                tint = foreground,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = foreground,
        )
    }
}

private fun IssueDetail.displayStateLabel(): String? {
    val raw = state?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return when (raw.lowercase(Locale.US)) {
        "open", "opened", "reopened" -> "打开"
        "closed" -> "已关闭"
        else -> raw
    }
}

@Composable
private fun statusColors(raw: String): Pair<Color, Color> {
    val key = raw.trim().lowercase(Locale.US)
    return when {
        key.contains("close") || key == "closed" || key.contains("已完成") -> dangerPalette()
        key.contains("open") || key == "opened" || key.contains("待办") -> successPalette()
        else -> accentPalette()
    }
}

private fun issuePageUrl(htmlUrl: String?, owner: String, repo: String, number: Int): String {
    val given = htmlUrl?.trim().orEmpty()
    if (given.startsWith("https://") || given.startsWith("http://")) return given
    if (owner.isBlank() || repo.isBlank() || number <= 0) return ""
    return "https://atomgit.com/$owner/$repo/issues/$number"
}

private fun openIssuePage(
    uriHandler: androidx.compose.ui.platform.UriHandler,
    url: String,
    onFail: (String) -> Unit,
) {
    if (url.startsWith("https://") || url.startsWith("http://")) {
        runCatching { uriHandler.openUri(url) }.onFailure { onFail("无法打开网页") }
    } else {
        onFail("网页地址不可用")
    }
}

private fun ApiError.issueMessage(): String = when (this) {
    ApiError.NotFound -> "Issue 不存在或已删除"
    ApiError.Forbidden -> "没有权限查看这个 Issue"
    ApiError.Unauthorized -> "登录状态已失效"
    ApiError.Network -> "网络连接失败"
    ApiError.Parse -> "数据解析失败"
    is ApiError.RateLimited -> "请求过于频繁，请稍后重试"
    else -> "加载失败，请稍后重试"
}

private fun ApiError.commentsMessage(): String = when (this) {
    ApiError.Network -> "网络连接失败"
    ApiError.Unauthorized -> "登录状态已失效"
    else -> "评论加载失败"
}

private fun ApiError.closeMessage(): String = when (this) {
    ApiError.Forbidden -> "没有权限执行这个操作"
    ApiError.Unauthorized -> "登录状态已失效"
    ApiError.NotFound -> "Issue 不存在或已删除"
    ApiError.Network -> "网络连接失败"
    else -> "关闭失败，请重试"
}

private fun ApiError.commentPostMessage(): String = when (this) {
    ApiError.Forbidden -> "没有权限发表评论"
    ApiError.Unauthorized -> "登录状态已失效"
    ApiError.Network -> "网络连接失败"
    else -> "评论发送失败，请重试"
}
