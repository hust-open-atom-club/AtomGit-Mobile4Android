package com.hfad.atomgit.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hfad.atomgit.ui.notification.NotificationSyncViewModel
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.hfad.atomgit.ui.code.CodeViewerScreen
import com.hfad.atomgit.ui.code.CodeViewerSettingsScreen
import com.hfad.atomgit.ui.components.openExternalLink
import com.hfad.atomgit.ui.feed.FeedScreen
import com.hfad.atomgit.ui.follow.FollowListScreen
import com.hfad.atomgit.ui.issue.IssueDetailScreen
import com.hfad.atomgit.ui.issue.RepoIssuesScreen
import com.hfad.atomgit.ui.notification.NotificationScreen
import com.hfad.atomgit.ui.org.OrgDetailScreen
import com.hfad.atomgit.ui.org.OrgListScreen
import com.hfad.atomgit.ui.profile.ProfileReposScreen
import com.hfad.atomgit.ui.profile.ProfileScreen
import com.hfad.atomgit.ui.ci.RepoCiScreen
import com.hfad.atomgit.ui.pull.PullDetailScreen
import com.hfad.atomgit.ui.pull.RepoPullsScreen
import com.hfad.atomgit.ui.repo.RepoDetailScreen
import com.hfad.atomgit.ui.settings.SettingsScreen
import com.hfad.atomgit.ui.todo.TodoScreen
import com.hfad.atomgit.ui.user.UserProfileScreen
import kotlin.time.Duration.Companion.milliseconds

private const val NavMotionMillis = 250
private const val BottomBarMotionMillis = 200

/**
 * 单 Activity 的主导航。
 */
@Composable
fun AtomGitNavHost(
    modifier: Modifier = Modifier,
    onExit: () -> Unit = {},
) {
    val navState = rememberTabNavState()
    val listStates = rememberTabListStates()
    val notificationSync: NotificationSyncViewModel = hiltViewModel()
    val pendingNotification by notificationSync.opener.pending.collectAsStateWithLifecycle()
    LifecycleStartEffect(Unit) {
        notificationSync.onForeground()
        onStopOrDispose { }
    }
    LaunchedEffect(pendingNotification) {
        val route = pendingNotification ?: return@LaunchedEffect
        when (route) {
            is IssueDetailRoute, is PullDetailRoute -> navState.push(route)
            NotificationRoute -> navState.select(TopLevelTab.Notification)
            else -> Unit
        }
        notificationSync.opener.consume()
    }

    val currentEntry = navState.currentStack.lastOrNull()

    var settledEntry by remember { mutableStateOf(currentEntry) }
    LaunchedEffect(currentEntry) {
        if (settledEntry == currentEntry) return@LaunchedEffect
        val enteringDetail = settledEntry.showBottomBar() && !currentEntry.showBottomBar()
        if (!enteringDetail) delay(NavMotionMillis.toLong().milliseconds)
        settledEntry = currentEntry
    }
    val bottomBarEnabled = settledEntry.showBottomBar()
    val atTabRoot = currentEntry is FeedRoute ||
        currentEntry is TodoRoute ||
        currentEntry is NotificationRoute ||
        currentEntry is ProfileRoute
    val tabListState = listStates.getValue(navState.selectedTab)
    val density = LocalDensity.current
    // 向下滚过一定距离收起底栏
    val hideThresholdPx = with(density) { 24.dp.toPx() }
    // 记最近一次滚动方向，收起与否由位置 + 方向算，
    var lastDirection by remember(tabListState, atTabRoot) { mutableIntStateOf(0) }
    LaunchedEffect(tabListState, atTabRoot) {
        if (!atTabRoot) return@LaunchedEffect
        var previousIndex = tabListState.firstVisibleItemIndex
        var previousOffset = tabListState.firstVisibleItemScrollOffset
        snapshotFlow {
            Triple(
                tabListState.firstVisibleItemIndex,
                tabListState.firstVisibleItemScrollOffset,
                tabListState.isScrollInProgress,
            )
        }.collect { (index, offset, scrolling) ->
            when {
                // 到顶当作该显示
                index == 0 && offset <= hideThresholdPx -> lastDirection = 0
                // 只有手指/惯性在滚时才更新方向
                scrolling -> {
                    val movedDown = index > previousIndex ||
                        (index == previousIndex && offset > previousOffset)
                    val movedUp = index < previousIndex ||
                        (index == previousIndex && offset < previousOffset)
                    if (movedDown) lastDirection = 1 else if (movedUp) lastDirection = -1
                }
            }
            previousIndex = index
            previousOffset = offset
        }
    }
    val hideBottomBar by remember(tabListState, atTabRoot) {
        derivedStateOf {
            atTabRoot && lastDirection > 0 &&
                (tabListState.firstVisibleItemIndex > 0 ||
                    tabListState.firstVisibleItemScrollOffset > hideThresholdPx)
        }
    }

    val layoutDirection = LocalLayoutDirection.current
    var barHeightPx by remember { mutableIntStateOf(0) }
    val barProgress by animateFloatAsState(
        targetValue = if (hideBottomBar) 1f else 0f,
        animationSpec = tween(BottomBarMotionMillis),
        label = "bottom-bar",
    )
    val barSpace by animateFloatAsState(
        targetValue = if (bottomBarEnabled) 1f else 0f,
        animationSpec = tween(BottomBarMotionMillis),
        label = "bottom-bar-space",
    )

    Scaffold(modifier = modifier) { innerPadding ->
        val barHeight = if (barHeightPx > 0) {
            with(density) { barHeightPx.toDp() }
        } else {
            80.dp + innerPadding.calculateBottomPadding()
        }
        Box(modifier = Modifier.fillMaxSize()) {
            NavDisplay(
                backStack = navState.currentStack,// 堆栈列表
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        PaddingValues(
                            start = innerPadding.calculateStartPadding(layoutDirection),
                            top = innerPadding.calculateTopPadding(),
                            end = innerPadding.calculateEndPadding(layoutDirection),
                            bottom = innerPadding.calculateBottomPadding() * (1f - barSpace) +
                                barHeight * (1f - barProgress) * barSpace,
                        ),
                    )
                    .clipToBounds(),
                onBack = { if (!navState.pop()) onExit() },
            // Tab 左右切换用双向平移翻页；栈内前进仍从右侧滑入，避免和返回叠层拖影。
            transitionSpec = {
                when (navState.motion) {
                    NavMotion.TabToRight -> {
                        // 点到右边的 Tab：新页从右进入，旧页往左移出
                        slideInHorizontally(tween(NavMotionMillis)) { fullWidth -> fullWidth } togetherWith
                            slideOutHorizontally(tween(NavMotionMillis)) { fullWidth -> -fullWidth }
                    }
                    NavMotion.TabToLeft -> {
                        // 点到左边的 Tab：新页从左进入，旧页往右移出
                        slideInHorizontally(tween(NavMotionMillis)) { fullWidth -> -fullWidth } togetherWith
                            slideOutHorizontally(tween(NavMotionMillis)) { fullWidth -> fullWidth }
                    }
                    NavMotion.Push -> {
                        slideInHorizontally(tween(NavMotionMillis)) { fullWidth -> fullWidth } togetherWith
                            ExitTransition.None
                    }
                }
            },
            popTransitionSpec = {
                EnterTransition.None togetherWith
                    slideOutHorizontally(tween(NavMotionMillis)) { fullWidth -> fullWidth }
            },
            predictivePopTransitionSpec = { _ ->
                EnterTransition.None togetherWith
                    slideOutHorizontally(tween(NavMotionMillis)) { fullWidth -> fullWidth }
            },
            entryDecorators = listOf(
                // 为每个 NavEntry 提供独立的 rememberSaveable 状态保存作用域
                rememberSaveableStateHolderNavEntryDecorator(),
                // 提供独立的 ViewModelStore 作用域
                rememberViewModelStoreNavEntryDecorator(),
            ),
            // 路由表
            entryProvider = remember(navState) {
                entryProvider<NavKey> {
                    entry<FeedRoute> {
                        FeedScreen(
                            listState = listStates.getValue(TopLevelTab.Feed),
                            onOpenIssue = { owner, repo, number, commentId ->
                                navState.push(IssueDetailRoute(owner, repo, number, commentId))
                            },
                            onOpenPull = { owner, repo, number -> navState.push(PullDetailRoute(owner, repo, number)) },
                            onOpenRepo = { owner, repo -> navState.push(RepoDetailRoute(owner, repo)) },
                        )
                    }
                    entry<TodoRoute> {
                        TodoScreen(
                            listState = listStates.getValue(TopLevelTab.Todo),
                            onOpenIssue = { owner, repo, number ->
                                navState.push(IssueDetailRoute(owner, repo, number))
                            },
                            onOpenPull = { owner, repo, number ->
                                navState.push(PullDetailRoute(owner, repo, number))
                            },
                        )
                    }
                    entry<NotificationRoute> {
                        NotificationScreen(
                            listState = listStates.getValue(TopLevelTab.Notification),
                            onOpenIssue = { owner, repo, number ->
                                navState.push(IssueDetailRoute(owner, repo, number))
                            },
                            onOpenPull = { owner, repo, number ->
                                navState.push(PullDetailRoute(owner, repo, number))
                            },
                            onOpenRepo = { owner, repo ->
                                navState.push(RepoDetailRoute(owner, repo))
                            },
                        )
                    }
                    entry<ProfileRoute> {
                        ProfileScreen(
                            listState = listStates.getValue(TopLevelTab.Profile),
                            onOpenRepos = { navState.push(ProfileReposRoute) },
                            onOpenOrgs = { navState.push(OrgListRoute) },
                            onOpenFollow = { login, kind -> navState.push(FollowListRoute(login, kind)) },
                            onOpenSettings = { navState.push(SettingsRoute) },
                        )
                    }
                    entry<OrgListRoute> {
                        OrgListScreen(
                            onBack = { navState.pop() },
                            onOpenOrg = { org -> navState.push(OrgDetailRoute(org)) },
                        )
                    }
                    entry<OrgDetailRoute> { route ->
                        OrgDetailScreen(
                            org = route.org,
                            onBack = { navState.pop() },
                            onOpenRepo = { owner, repo -> navState.push(RepoDetailRoute(owner, repo)) },
                        )
                    }
                    entry<ProfileReposRoute> {
                        ProfileReposScreen(
                            onBack = { navState.pop() },
                            onOpenRepo = { owner, repo -> navState.push(RepoDetailRoute(owner, repo)) },
                        )
                    }
                    entry<RepoDetailRoute> { route ->
                        val context = LocalContext.current
                        RepoDetailScreen(
                            owner = route.owner,
                            repo = route.repo,
                            onBack = { navState.pop() },
                            onOpenFile = { path, ref ->
                                navState.push(CodeViewerRoute(route.owner, route.repo, path, ref))
                            },
                            onOpenIssues = { navState.push(RepoIssuesRoute(route.owner, route.repo)) },
                            onOpenPulls = { navState.push(RepoPullsRoute(route.owner, route.repo)) },
                            onOpenCi = { navState.push(RepoCiRoute(route.owner, route.repo)) },
                            onOpenLink = { url ->
                                val link = parseAtomGitLink(url)
                                val sameRepo = link != null &&
                                    link.owner == route.owner && link.repo == route.repo
                                when {
                                    link is AtomGitLink.File ->
                                        navState.push(CodeViewerRoute(link.owner, link.repo, link.path, link.ref))
                                    link != null && !sameRepo ->
                                        navState.push(RepoDetailRoute(link.owner, link.repo))
                                    else -> openExternalLink(context, url)
                                }
                            },
                        )
                    }
                    entry<FollowListRoute> { route ->
                        FollowListScreen(
                            login = route.login,
                            kind = route.kind,
                            onBack = { navState.pop() },
                            onOpenUser = { navState.push(UserProfileRoute(it)) },
                        )
                    }
                    entry<UserProfileRoute> { route ->
                        UserProfileScreen(
                            login = route.login,
                            onBack = { navState.pop() },
                            onOpenFollow = { login, kind ->
                                navState.push(FollowListRoute(login, kind))
                            },
                        )
                    }
                    entry<SettingsRoute> {
                        SettingsScreen(
                            onBack = { navState.pop() },
                            onOpenCodeSettings = { navState.push(CodeViewerSettingsRoute) },
                        )
                    }
                    entry<CodeViewerSettingsRoute> {
                        CodeViewerSettingsScreen(
                            onBack = { navState.pop() },
                            onOpenSample = {
                                navState.push(CodeViewerRoute(sample = true))
                            },
                        )
                    }
                    entry<CodeViewerRoute> { route ->
                        CodeViewerScreen(
                            owner = route.owner,
                            repo = route.repo,
                            path = route.path,
                            ref = route.ref,
                            sample = route.sample,
                            onBack = { navState.pop() },
                            onOpenSettings = { navState.push(CodeViewerSettingsRoute) },
                        )
                    }
                    entry<RepoIssuesRoute> { route ->
                        RepoIssuesScreen(
                            owner = route.owner,
                            repo = route.repo,
                            onBack = { navState.pop() },
                            onOpenIssue = { number -> navState.push(IssueDetailRoute(route.owner, route.repo, number)) },
                        )
                    }
                    entry<RepoPullsRoute> { route ->
                        RepoPullsScreen(
                            owner = route.owner,
                            repo = route.repo,
                            onBack = { navState.pop() },
                            onOpenPull = { number -> navState.push(PullDetailRoute(route.owner, route.repo, number)) },
                        )
                    }
                    entry<RepoCiRoute> { route ->
                        RepoCiScreen(
                            owner = route.owner,
                            repo = route.repo,
                            onBack = { navState.pop() },
                        )
                    }
                    entry<IssueDetailRoute> { route ->
                        IssueDetailScreen(
                            route = route,
                            onBack = { navState.pop() },
                        )
                    }
                    entry<PullDetailRoute> { route ->
                        PullDetailScreen(
                            route = route,
                            onBack = { navState.pop() },
                        )
                    }
                }
            },
        )

            if (bottomBarEnabled) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .alpha((1f - barProgress) * barSpace)
                        .offset {
                            IntOffset(
                                x = 0,
                                y = with(density) {
                                    (barHeight * barProgress + barHeight * (1f - barSpace))
                                        .roundToPx()
                                },
                            )
                        },
                ) {
                    Box(modifier = Modifier.onSizeChanged { barHeightPx = it.height }) {
                        AtomGitBottomBar(
                            selected = navState.selectedTab,
                            onSelect = navState::select,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 底部导航栏
 */
@Composable
private fun AtomGitBottomBar(
    selected: TopLevelTab,
    onSelect: (TopLevelTab) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    NavigationBar(
        containerColor = colors.surface,
        contentColor = colors.onSurface,
    ) {
        TopLevelTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                icon = {
                    Icon(
                        imageVector = tab.icon(),
                        contentDescription = null,
                    )
                },
                label = { Text(text = tab.label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.onSurface,
                    selectedTextColor = colors.onSurface,
                    indicatorColor = colors.surfaceVariant,
                    unselectedIconColor = colors.onSurfaceVariant,
                    unselectedTextColor = colors.onSurfaceVariant,
                ),
                modifier = Modifier.testTag("tab-${tab.name}"),
            )
        }
    }
}

/**
 * 入口图标
 */
private fun TopLevelTab.icon(): ImageVector = when (this) {
    TopLevelTab.Feed -> Icons.Outlined.Home
    TopLevelTab.Todo -> Icons.Outlined.CheckCircle
    TopLevelTab.Notification -> Icons.Outlined.Notifications
    TopLevelTab.Profile -> Icons.Outlined.Person
}

/**
 * 每个入口列表滚动位置
 */
@Composable
private fun rememberTabListStates(): Map<TopLevelTab, LazyListState> {
    val feed = rememberLazyListState()
    val todo = rememberLazyListState()
    val notifications = rememberLazyListState()
    val profile = rememberLazyListState()
    return remember(feed, todo, notifications, profile) {
        mapOf(
            TopLevelTab.Feed to feed,
            TopLevelTab.Todo to todo,
            TopLevelTab.Notification to notifications,
            TopLevelTab.Profile to profile,
        )
    }
}

/** ��·���Ƿ��ɵ������У�����ҳ�Լ�ռ������ҳ�����ʾ������ */
private fun NavKey?.showBottomBar(): Boolean = this !is RepoDetailRoute &&
    this !is RepoIssuesRoute &&
    this !is RepoPullsRoute &&
    this !is RepoCiRoute &&
    this !is OrgListRoute &&
    this !is OrgDetailRoute &&
    this !is CodeViewerRoute &&
    this !is IssueDetailRoute &&
    this !is PullDetailRoute
