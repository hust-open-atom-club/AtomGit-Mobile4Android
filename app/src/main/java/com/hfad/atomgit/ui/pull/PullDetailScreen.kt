package com.hfad.atomgit.ui.pull

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hfad.atomgit.data.model.CodeViewerPreferences
import com.hfad.atomgit.data.model.PullComment
import com.hfad.atomgit.data.model.PullDetail
import com.hfad.atomgit.data.model.PullFileChange
import com.hfad.atomgit.data.model.PullFileKind
import com.hfad.atomgit.data.model.PullParticipant
import com.hfad.atomgit.data.model.PullStatus
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.navigation.PullDetailRoute
import com.hfad.atomgit.ui.components.Avatar
import com.hfad.atomgit.ui.components.CodeBlock
import com.hfad.atomgit.ui.components.M3CardPadding
import com.hfad.atomgit.ui.components.M3LowCard
import com.hfad.atomgit.ui.issue.IssueMarkdownContent
import com.hfad.atomgit.ui.issue.IssueTimeText
import com.hfad.atomgit.ui.theme.AccentBlue

private const val MaxPreviewLines = 80

@Composable
fun PullDetailScreen(
    route: PullDetailRoute,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PullDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val codePreferences by viewModel.codePreferences.collectAsStateWithLifecycle()
    LaunchedEffect(route.owner, route.repo, route.number) {
        viewModel.start(route.owner, route.repo, route.number)
    }
    PullDetailContent(
        state = state,
        onBack = onBack,
        onRefresh = viewModel::refresh,
        onRetry = viewModel::retry,
        onRetryFiles = viewModel::retryFiles,
        onRetryComments = viewModel::retryComments,
        onLoadMoreComments = viewModel::loadMoreComments,
        onDraftChange = viewModel::updateDraft,
        onPostComment = viewModel::postComment,
        onApprove = viewModel::approve,
        onMerge = viewModel::merge,
        onClose = viewModel::close,
        codePreferences = codePreferences,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PullDetailContent(
    state: PullDetailUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onRetryFiles: () -> Unit,
    onRetryComments: () -> Unit,
    onLoadMoreComments: () -> Unit,
    onDraftChange: (String) -> Unit,
    onPostComment: () -> Unit,
    onApprove: () -> Unit,
    onMerge: () -> Unit,
    onClose: () -> Unit,
    codePreferences: CodeViewerPreferences,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    val pageUrl = pullPageUrl(state.pull?.htmlUrl, state.owner, state.repo, state.number)
    var menuExpanded by remember { mutableStateOf(false) }
    var commentSheetOpen by remember { mutableStateOf(false) }
    var confirmMerge by remember { mutableStateOf(false) }
    var confirmClose by remember { mutableStateOf(false) }
    var webFailure by remember { mutableStateOf<String?>(null) }
    val commentSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var wasPosting by remember { mutableStateOf(false) }
    LaunchedEffect(state.isPosting) {
        if (wasPosting && !state.isPosting && state.postError == null && state.draft.isEmpty()) {
            commentSheetOpen = false
        }
        wasPosting = state.isPosting
    }
    val openWeb = { url: String ->
        openPullPage(uriHandler, url) { webFailure = it }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("screen-pull-detail"),
    ) {
        val open = state.pull?.status == PullStatus.Open
        val busy = state.isActing || state.isPosting
        PullTopBar(
            menuExpanded = menuExpanded,
            canClose = open,
            closeEnabled = !busy,
            onBack = onBack,
            onMenuToggle = { menuExpanded = !menuExpanded },
            onDismissMenu = { menuExpanded = false },
            onRefresh = {
                menuExpanded = false
                onRefresh()
            },
            onOpenWeb = {
                menuExpanded = false
                openWeb(pageUrl)
            },
            onClose = {
                menuExpanded = false
                confirmClose = true
            },
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.pull == null && state.isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
                state.pull == null && state.error != null -> {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(state.error.pullMessage())
                        TextButton(onClick = onRetry) { Text("重试") }
                        TextButton(onClick = { openWeb(pageUrl) }) { Text("在网页打开") }
                    }
                }
                state.pull != null -> {
                    PullBody(
                        state = state,
                        pull = state.pull,
                        codePreferences = codePreferences,
                        onRetry = onRetry,
                        onRetryFiles = onRetryFiles,
                        onRetryComments = onRetryComments,
                        onLoadMoreComments = onLoadMoreComments,
                        onOpenWeb = openWeb,
                        pageUrl = pageUrl,
                    )
                    CommentFab(
                        enabled = !busy,
                        onClick = { commentSheetOpen = true },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 16.dp),
                    )
                }
            }
        }
        if (state.pull != null && (open || state.syncMessage != null || state.notice != null || state.actionError != null)) {
            PullDecisionBar(
                state = state,
                showActions = open,
                onApprove = onApprove,
                onMerge = { confirmMerge = true },
            )
        }
    }

    if (commentSheetOpen && state.pull != null) {
        ModalBottomSheet(
            onDismissRequest = { commentSheetOpen = false },
            sheetState = commentSheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
            ) {
                Text(
                    text = "发表评论",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
                Text(
                    text = "评论成功只表示已发表，不会合并或关闭这个 PR。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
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
    if (confirmMerge) {
        AlertDialog(
            onDismissRequest = { confirmMerge = false },
            title = { Text("合并 Pull Request") },
            text = {
                Text(
                    state.pull?.mergeableLabel()?.let { "$it。是否成功以回读到的状态为准。" }
                        ?: "将按 merge 方式合并。是否成功以回读到的状态为准，批准本身不会合并。",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmMerge = false
                        onMerge()
                    },
                ) { Text("合并") }
            },
            dismissButton = {
                TextButton(onClick = { confirmMerge = false }) { Text("取消") }
            },
        )
    }
    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text("关闭 Pull Request") },
            text = { Text("关闭后它不再出现在打开的待办里。这不会删除仓库里的提交，也没有单独的删除 PR 接口。") },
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
    webFailure?.let { text ->
        AlertDialog(
            onDismissRequest = { webFailure = null },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = { webFailure = null }) { Text("知道了") }
            },
        )
    }
}

@Composable
private fun PullBody(
    state: PullDetailUiState,
    pull: PullDetail,
    codePreferences: CodeViewerPreferences,
    onRetry: () -> Unit,
    onRetryFiles: () -> Unit,
    onRetryComments: () -> Unit,
    onLoadMoreComments: () -> Unit,
    onOpenWeb: (String) -> Unit,
    pageUrl: String,
) {
    val nowMillis = remember { System.currentTimeMillis() }
    var expandedIndex by rememberSaveable { mutableStateOf(-1) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        state.error?.let { error ->
            item(key = "pull-error") {
                InlineMessage(error.pullMessage(), "重试", onRetry)
            }
        }
        item(key = "header") {
            PullHeader(pull = pull, owner = state.owner, repo = state.repo, nowMillis = nowMillis)
        }
        item(key = "files-title") {
            SectionTitle("变更")
        }
        when {
            state.isLoadingFiles && state.files.isEmpty() -> item(key = "files-loading") {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            state.filesError != null && state.files.isEmpty() -> item(key = "files-error") {
                InlineMessage(state.filesError.filesMessage(), "重试", onRetryFiles)
            }
            state.files.isEmpty() -> item(key = "files-empty") {
                Text(
                    text = "没有文件变更",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        itemsIndexed(
            items = state.files,
            key = { index, file -> "${file.path}#$index" },
        ) { index, file ->
            PullFileCard(
                file = file,
                expanded = expandedIndex == index,
                codePreferences = codePreferences,
                onToggle = { expandedIndex = if (expandedIndex == index) -1 else index },
                onOpenWeb = onOpenWeb,
                fallbackUrl = pageUrl,
            )
        }
        item(key = "comments-title") {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SectionTitle(if (state.comments.isEmpty()) "评论" else "评论（${state.comments.size}）")
        }
        if (state.comments.isEmpty() && state.commentsError == null && !state.isLoadingComments) {
            item(key = "comments-empty") {
                Text(
                    text = "还没有评论",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        itemsIndexed(
            items = state.comments,
            key = { index, comment -> comment.id?.let { "comment-$it" } ?: "comment-$index" },
        ) { _, comment ->
            CommentRow(comment = comment, nowMillis = nowMillis)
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
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        TextButton(onClick = onLoadMoreComments) { Text("更多评论") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PullTopBar(
    menuExpanded: Boolean,
    canClose: Boolean,
    closeEnabled: Boolean,
    onBack: () -> Unit,
    onMenuToggle: () -> Unit,
    onDismissMenu: () -> Unit,
    onRefresh: () -> Unit,
    onOpenWeb: () -> Unit,
    onClose: () -> Unit,
) {
    TopAppBar(
        title = {},
        windowInsets = WindowInsets(0, 0, 0, 0),
        navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.testTag("pull-detail-back")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
            }
        },
        actions = {
            Box {
                IconButton(onClick = onMenuToggle) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "更多")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = onDismissMenu) {
                    DropdownMenuItem(text = { Text("刷新") }, onClick = onRefresh)
                    DropdownMenuItem(text = { Text("在网页打开") }, onClick = onOpenWeb)
                    if (canClose) {
                        DropdownMenuItem(
                            text = { Text("关闭", color = MaterialTheme.colorScheme.error) },
                            enabled = closeEnabled,
                            onClick = onClose,
                        )
                    }
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    )
}

@Composable
private fun PullHeader(
    pull: PullDetail,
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
        Text(
            text = "$owner/$repo",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = pullTitle(pull),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        StatusChip(status = pull.status, rawState = pull.state)
        if (pull.status == PullStatus.Open) {
            MergeStateCard(pull)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Avatar(name = pull.authorLabel, avatarUrl = pull.authorAvatarUrl, size = 28.dp)
            Column {
                Text(text = pull.authorLabel, style = MaterialTheme.typography.bodyMedium)
                IssueTimeText(raw = pull.updatedAt ?: pull.createdAt, nowMillis = nowMillis)
            }
        }
        if (pull.headRef != null || pull.baseRef != null || pull.headSha != null) {
            BranchPath(pull)
        }
        if (pull.assignees.isNotEmpty() || pull.reviewers.isNotEmpty()) {
            ParticipantCard(assignees = pull.assignees, reviewers = pull.reviewers)
        }
        M3LowCard(Modifier.fillMaxWidth()) {
            IssueMarkdownContent(
                content = pull.body,
                placeholder = "（无描述）",
                modifier = Modifier.padding(M3CardPadding),
            )
        }
    }
}

@Composable
private fun ParticipantCard(
    assignees: List<PullParticipant>,
    reviewers: List<PullParticipant>,
) {
    M3LowCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(M3CardPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (assignees.isNotEmpty()) {
                Text(
                    "审查人",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() },
                )
                assignees.forEach { person ->
                    val accepted = person.accept == true
                    ParticipantRow(
                        person = person,
                        status = if (accepted) "已接受" else "未接受",
                        positive = accepted,
                    )
                }
            }
            if (reviewers.isNotEmpty()) {
                Text(
                    "评审人",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() },
                )
                reviewers.forEach { person ->
                    ParticipantRow(
                        person = person,
                        status = person.acceptStatus ?: "未返回评审状态",
                        positive = null,
                    )
                }
            }
        }
    }
}

@Composable
private fun PullFileCard(
    file: PullFileChange,
    expanded: Boolean,
    codePreferences: CodeViewerPreferences,
    onToggle: () -> Unit,
    onOpenWeb: (String) -> Unit,
    fallbackUrl: String,
) {
    val webUrl = file.webUrl?.takeIf { it.startsWith("http") } ?: fallbackUrl
    M3LowCard(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KindChip(file.kind)
                Column(Modifier.weight(1f)) {
                    Text(
                        text = file.path,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    file.previousPath?.let { previous ->
                        Text(
                            text = previous,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                DiffCount(additions = file.additions, deletions = file.deletions)
            }
            if (expanded) {
                FileBody(
                    file = file,
                    webUrl = webUrl,
                    codePreferences = codePreferences,
                    onOpenWeb = onOpenWeb,
                )
            }
        }
    }
}

@Composable
private fun FileBody(
    file: PullFileChange,
    webUrl: String,
    codePreferences: CodeViewerPreferences,
    onOpenWeb: (String) -> Unit,
) {
    when (file.kind) {
        PullFileKind.Truncated -> FileNote("变更过大，已省略 diff", webUrl, onOpenWeb)
        PullFileKind.Binary -> FileNote("二进制文件，没有文本 diff", webUrl, onOpenWeb)
        else -> {
            val diff = file.diff
            if (diff.isNullOrBlank()) {
                FileNote(
                    text = if (file.kind == PullFileKind.Deleted) "文件已删除" else "没有文本 diff",
                    webUrl = webUrl,
                    onOpenWeb = onOpenWeb,
                )
            } else {
                val lineCount = diff.lineSequence().count()
                DiffCode(diff = diff, path = file.path, preferences = codePreferences)
                if (lineCount > MaxPreviewLines) {
                    TextButton(onClick = { onOpenWeb(webUrl) }) { Text("其余变更在网页查看") }
                }
            }
        }
    }
}

@Composable
private fun FileNote(
    text: String,
    webUrl: String,
    onOpenWeb: (String) -> Unit,
) {
    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = { onOpenWeb(webUrl) }) { Text("在网页查看") }
    }
}

@Composable
private fun DiffCode(
    diff: String,
    path: String,
    preferences: CodeViewerPreferences,
) {
    val preview = remember(diff) {
        diff.lineSequence().take(MaxPreviewLines).joinToString("\n")
    }
    val lineCount = remember(preview) { preview.lineSequence().count().coerceAtLeast(1) }
    val fontSp = if (preferences.overrideSystemFontSize) preferences.resolvedFontSizeSp else 13
    val lineHeight = with(LocalDensity.current) { (fontSp * 1.55f).sp.toDp() + 4.dp }
    CodeBlock(
        code = preview,
        preferences = preferences,
        path = path,
        modifier = Modifier
            .fillMaxWidth()
            .height((lineHeight * lineCount).coerceAtMost(420.dp)),
    )
}

@Composable
private fun CommentRow(comment: PullComment, nowMillis: Long) {
    M3LowCard(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Row(
            Modifier.padding(M3CardPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Avatar(name = comment.authorLabel, avatarUrl = comment.authorAvatarUrl, size = 32.dp)
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        comment.authorLabel,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    IssueTimeText(raw = comment.createdAt, nowMillis = nowMillis)
                }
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
private fun CommentFab(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    ExtendedFloatingActionButton(
        onClick = { if (enabled) onClick() },
        modifier = modifier
            .testTag("pull-comment")
            .semantics { contentDescription = "评论" },
        shape = MaterialTheme.shapes.large,
        containerColor = if (enabled) colors.primaryContainer else colors.surfaceVariant,
        contentColor = if (enabled) colors.onPrimaryContainer else colors.onSurfaceVariant,
        icon = {
            Icon(Icons.Outlined.Create, contentDescription = null)
        },
        text = { Text("评论") },
    )
}

@Composable
private fun PullDecisionBar(
    state: PullDetailUiState,
    showActions: Boolean,
    onApprove: () -> Unit,
    onMerge: () -> Unit,
) {
    val busy = state.isActing || state.isPosting
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Surface(color = colors.surfaceContainer) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.syncMessage?.let { message ->
                ActionNote(message, error = true, tag = "pull-sync")
            }
            state.notice?.let { message ->
                ActionNote(message, error = false, tag = "pull-notice")
            }
            state.actionError?.let { error ->
                ActionNote(error.actionMessage(), error = true, tag = null)
            }
            if (showActions) {
                if (state.isActing) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .size(18.dp),
                        strokeWidth = 2.dp,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalButton(
                        onClick = onApprove,
                        enabled = !busy,
                        shape = shape,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("pull-approve"),
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("批准")
                    }
                    Button(
                        onClick = onMerge,
                        enabled = !busy,
                        shape = shape,
                        modifier = Modifier
                            .weight(1.4f)
                            .height(52.dp)
                            .testTag("pull-merge"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("合并")
                    }
                }
            }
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
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(colors.surfaceVariant)
                .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            BasicTextField(
                value = draft,
                onValueChange = onDraftChange,
                enabled = !posting,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp)
                    .testTag("pull-comment-input"),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(AccentBlue),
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
            IconButton(onClick = onPost, enabled = canSend, modifier = Modifier.testTag("pull-comment-send")) {
                if (posting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送")
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics { heading() },
    )
}

@Composable
private fun StatusChip(status: PullStatus, rawState: String?) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val label = when (status) {
        PullStatus.Open -> "打开"
        PullStatus.Merged -> "已合并"
        PullStatus.Closed -> "已关闭"
        PullStatus.Unknown -> rawState?.trim()?.takeIf { it.isNotEmpty() } ?: "未知"
    }
    val (background, foreground) = when (status) {
        PullStatus.Open -> if (dark) Color(0xFF0D2818) to Color(0xFF3FB950) else Color(0xFFDCFFE4) to Color(0xFF1A7F37)
        PullStatus.Merged -> if (dark) Color(0xFF3D2D5C) to Color(0xFFCEBCFD) else Color(0xFFF3EEFF) to Color(0xFF8250DF)
        PullStatus.Closed -> if (dark) Color(0xFF3D1215) to Color(0xFFFF7B72) else Color(0xFFFFEBE9) to Color(0xFFCF222E)
        PullStatus.Unknown -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val icon = when (status) {
        PullStatus.Merged -> Icons.Outlined.CheckCircle
        PullStatus.Closed -> Icons.Outlined.Close
        else -> null
    }
    MetaChip(
        text = label,
        container = background,
        content = foreground,
        icon = icon,
        modifier = Modifier.testTag("pull-status"),
    )
}

@Composable
private fun KindChip(kind: PullFileKind) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val (background, foreground) = when (kind) {
        PullFileKind.Added -> if (dark) Color(0xFF0D2818) to Color(0xFF3FB950) else Color(0xFFDCFFE4) to Color(0xFF1A7F37)
        PullFileKind.Deleted -> if (dark) Color(0xFF3D1215) to Color(0xFFFF7B72) else Color(0xFFFFEBE9) to Color(0xFFCF222E)
        PullFileKind.Renamed -> if (dark) Color(0xFF0A2A4A) to Color(0xFF8AB4F8) else Color(0xFFD2E3FC) to Color(0xFF1A73E8)
        PullFileKind.Truncated -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        PullFileKind.Binary, PullFileKind.Modified ->
            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = kind.kindLabel(),
        color = foreground,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(background)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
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

private fun PullFileKind.kindLabel(): String = when (this) {
    PullFileKind.Added -> "新增"
    PullFileKind.Deleted -> "删除"
    PullFileKind.Renamed -> "重命名"
    PullFileKind.Modified -> "修改"
    PullFileKind.Binary -> "二进制"
    PullFileKind.Truncated -> "过大"
}

@Composable
private fun MetaChip(
    text: String,
    container: Color,
    content: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(container)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        icon?.let {
            Icon(it, contentDescription = null, modifier = Modifier.size(14.dp), tint = content)
        }
        Text(
            text = text,
            color = content,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun MergeStateCard(pull: PullDetail) {
    val blocked = pull.mergeBlockers.isNotEmpty() || pull.mergeable == false
    val colors = MaterialTheme.colorScheme
    val container = if (blocked) colors.errorContainer else colors.primaryContainer
    val content = if (blocked) colors.onErrorContainer else colors.onPrimaryContainer
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(container)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (blocked) Icons.Outlined.Warning else Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = if (blocked) "不能合并" else "可以合并",
                style = MaterialTheme.typography.titleSmall,
                color = content,
                fontWeight = FontWeight.Medium,
            )
        }
        if (pull.mergeBlockers.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                pull.mergeBlockers.forEach { blocker ->
                    MetaChip(text = blocker, container = colors.surface, content = colors.error)
                }
            }
        } else {
            Text(
                text = if (pull.mergeable == false) "存在冲突，合并可能失败" else "没有冲突",
                style = MaterialTheme.typography.bodySmall,
                color = content,
            )
        }
    }
}

@Composable
private fun BranchPath(pull: PullDetail) {
    val head = pull.headRef ?: pull.headSha?.take(7) ?: "?"
    val base = pull.baseRef ?: pull.baseSha?.take(7) ?: "?"
    M3LowCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BranchEnd(
                role = "源分支",
                name = head,
                sha = pull.headSha?.take(7),
                emphasized = true,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = "合并到",
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BranchEnd(
                role = "目标分支",
                name = base,
                sha = null,
                emphasized = false,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BranchEnd(
    role: String,
    name: String,
    sha: String?,
    emphasized: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = role,
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
        )
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            color = if (emphasized) colors.primary else colors.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        sha?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ParticipantRow(
    person: PullParticipant,
    status: String,
    positive: Boolean?,
) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (positive) {
        true -> colors.primaryContainer to colors.onPrimaryContainer
        false -> colors.surfaceVariant to colors.onSurfaceVariant
        null -> colors.secondaryContainer to colors.onSecondaryContainer
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Avatar(name = person.label, avatarUrl = null, size = 28.dp)
        Text(
            text = person.label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        MetaChip(text = status, container = container, content = content)
    }
}

@Composable
private fun DiffCount(additions: Int, deletions: Int) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "+$additions",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = if (additions > 0) diffTone(positive = true) else muted,
        )
        Text(
            text = "−$deletions",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = if (deletions > 0) diffTone(positive = false) else muted,
        )
    }
}

@Composable
private fun diffTone(positive: Boolean): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (positive) {
        if (dark) Color(0xFF3FB950) else Color(0xFF1A7F37)
    } else {
        if (dark) Color(0xFFFF7B72) else Color(0xFFCF222E)
    }
}

@Composable
private fun ActionNote(text: String, error: Boolean, tag: String?) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = if (error) colors.onErrorContainer else colors.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(if (error) colors.errorContainer else colors.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
    )
}

private fun pullTitle(pull: PullDetail): String {
    val title = pull.title?.trim().orEmpty()
    return if (title.isEmpty()) "#${pull.number}" else "$title #${pull.number}"
}

private fun PullDetail.mergeableLabel(): String? = when {
    mergeBlockers.isNotEmpty() -> "不能合并：${mergeBlockers.joinToString("、")}"
    mergeable == true -> "没有冲突"
    mergeable == false -> "存在冲突，合并可能失败"
    else -> null
}

private fun pullPageUrl(htmlUrl: String?, owner: String, repo: String, number: Int): String {
    val given = htmlUrl?.trim().orEmpty()
    if (given.startsWith("https://") || given.startsWith("http://")) return given
    if (owner.isBlank() || repo.isBlank() || number <= 0) return ""
    return "https://atomgit.com/$owner/$repo/pulls/$number"
}

private fun openPullPage(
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

private fun ApiError.pullMessage(): String = when (this) {
    ApiError.NotFound -> "PR 不存在或已删除"
    ApiError.Forbidden -> "没有权限查看这个 PR"
    ApiError.Unauthorized -> "登录状态已失效"
    ApiError.Network -> "网络连接失败"
    ApiError.Parse -> "数据解析失败"
    is ApiError.RateLimited -> "请求过于频繁，请稍后重试"
    else -> "加载失败，请稍后重试"
}

private fun ApiError.filesMessage(): String = when (this) {
    ApiError.Network -> "网络连接失败"
    ApiError.Forbidden -> "没有权限查看变更"
    else -> "变更加载失败"
}

private fun ApiError.commentsMessage(): String = when (this) {
    ApiError.Network -> "网络连接失败"
    ApiError.Unauthorized -> "登录状态已失效"
    else -> "评论加载失败"
}

private fun ApiError.commentPostMessage(): String = when (this) {
    ApiError.Forbidden -> "没有权限发表评论"
    ApiError.Unauthorized -> "登录状态已失效"
    ApiError.Network -> "网络连接失败"
    else -> "评论发送失败"
}

private fun ApiError.actionMessage(): String = when (this) {
    ApiError.Forbidden -> "没有权限执行这个操作"
    ApiError.Unauthorized -> "登录状态已失效"
    ApiError.NotFound -> "PR 不存在或已删除"
    ApiError.Network -> "网络连接失败"
    is ApiError.Unexpected -> message ?: "操作失败"
    is ApiError.Server -> message ?: "操作失败"
    else -> "操作失败"
}
