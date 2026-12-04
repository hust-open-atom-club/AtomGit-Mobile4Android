package com.hfad.atomgit.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 详情里的写操作不能直接改待办分类。
 * 标脏之后列表重新查询，只有查询结果变了才移动事项。
 */
@Singleton
class TodoListRefresh @Inject constructor() {
    private val _epoch = MutableStateFlow(0)
    val epoch: StateFlow<Int> = _epoch.asStateFlow()

    fun markStale() {
        _epoch.update { it + 1 }
    }
}
