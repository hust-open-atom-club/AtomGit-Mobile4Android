package com.hfad.atomgit.ui.feed

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import com.hfad.atomgit.data.model.FeedEvent
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.ui.theme.AtomGitTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FeedStateRestorationTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun scrollPositionSurvivesRecreationWhilePagesAreLoading() {
        val state = mutableStateOf(loadedState())
        lateinit var scrollState: LazyListState
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent {
            scrollState = rememberLazyListState()
            AtomGitTheme {
                FeedContent(
                    state = state.value, listState = scrollState,
                    onSelectSource = {}, onChooseProject = {}, onClearProject = {},
                    onRefresh = {}, onRetry = {}, onLoadMore = {}, onOpenEvent = {},
                )
            }
        }
        composeRule.runOnIdle { scrollState.requestScrollToItem(40, 17) }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(40, scrollState.firstVisibleItemIndex)
            assertEquals(17, scrollState.firstVisibleItemScrollOffset)
            state.value = FeedUiState(feed = FeedPageState(isLoading = true, restoreToPage = 3))
        }

        restoration.emulateSavedInstanceStateRestore()
        composeRule.runOnIdle { state.value = loadedState() }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(40, scrollState.firstVisibleItemIndex)
            assertEquals(17, scrollState.firstVisibleItemScrollOffset)
        }
    }

    @Test
    fun partialRestoreFailureDoesNotOverwriteScrollPositionBeforeRetry() {
        val state = mutableStateOf(loadedState())
        lateinit var scrollState: LazyListState
        composeRule.setContent {
            scrollState = rememberLazyListState()
            AtomGitTheme {
                FeedContent(
                    state = state.value, listState = scrollState,
                    onSelectSource = {}, onChooseProject = {}, onClearProject = {},
                    onRefresh = {}, onRetry = {}, onLoadMore = {}, onOpenEvent = {},
                )
            }
        }
        composeRule.runOnIdle { scrollState.requestScrollToItem(40, 17) }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            state.value = loadedState().copy(feed = FeedPageState(
                items = events.take(2), loaded = true, page = 1, restoreToPage = 3,
                error = ApiError.Network,
            ))
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { state.value = loadedState() }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(40, scrollState.firstVisibleItemIndex)
            assertEquals(17, scrollState.firstVisibleItemScrollOffset)
        }
    }

    private fun loadedState() = FeedUiState(feed = FeedPageState(
        items = events, loaded = true, page = 3, endReached = true,
    ))

    private val events = List(80) { index ->
        FeedEvent(
            accountId = "test", action = 1, actionName = "opened",
            createdAt = "2026-11-27T10:00:00Z", projectId = 1, projectName = "alice/demo",
            title = "动态 $index", authorUsername = "alice", noteId = index.toLong(),
            noteableType = "Issue", noteableIid = index + 1, actionUrl = null,
            projectUrl = "https://atomgit.com/alice/demo",
        )
    }
}
