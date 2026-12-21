package com.hfad.atomgit.ui.notification

import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.SourceFailure

data class NotificationRepoOption(
    val owner: String,
    val path: String,
) {
    val key: String get() = "$owner/$path"
    val label: String get() = "$owner/$path"
}

data class NotificationProjectPickerState(
    val query: String = "",
    val items: List<NotificationRepoOption> = emptyList(),
    val draftKeys: Set<String> = emptySet(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val endReached: Boolean = false,
    val error: ApiError? = null,
)

data class NotificationUiState(
    /** 只看被 @ 的通知。接口没有单独的重点字段，用类型 `referer`。 */
    val importantOnly: Boolean = false,
    val kindFilter: NotificationKindFilter = NotificationKindFilter.All,
    val repos: List<NotificationRepoOption> = emptyList(),
    val selectedProjects: List<NotificationRepoOption> = emptyList(),
    val threads: List<NotificationThread> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val endReached: Boolean = false,
    val error: ApiError? = null,
    val partialFailures: List<SourceFailure> = emptyList(),
    val notice: String? = null,
    /** null 表示未进入多选；空集合表示已进入，但当前没有勾选。 */
    val selectedThreadKeys: Set<String>? = null,
    val selectionBusy: Boolean = false,
    val markingAllRead: Boolean = false,
    /** 当前筛选范围内的仓库是否都已经翻完。 */
    val scopeEndReached: Boolean = false,
    val picker: NotificationProjectPickerState? = null,
) {
    val needsProjectSelection: Boolean
        get() = selectedProjects.isEmpty()

    val coverageLabel: String
        get() = when (selectedProjects.size) {
            0 -> "选择项目"
            1 -> selectedProjects.first().label
            else -> "已选 ${selectedProjects.size} 个"
        }

    val hasActiveFilter: Boolean
        get() = importantOnly ||
            kindFilter != NotificationKindFilter.All

    val canMarkAllRead: Boolean
        get() = kindFilter != NotificationKindFilter.Read &&
            !markingAllRead &&
            !selectionBusy &&
            !isLoading &&
            !isLoadingMore &&
            repos.isNotEmpty() &&
            (threads.any { it.unreadIds.isNotEmpty() } || !scopeEndReached)
}
