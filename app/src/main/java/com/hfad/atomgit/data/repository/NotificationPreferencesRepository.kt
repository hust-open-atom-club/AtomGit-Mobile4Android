package com.hfad.atomgit.data.repository

import com.hfad.atomgit.data.alert.AlertMemory
import kotlinx.coroutines.flow.StateFlow

/** 系统通知开关，以及已经见过、不再重复弹出的通知 id。 */
interface NotificationPreferencesRepository {
    val enabled: StateFlow<Boolean>

    suspend fun isEnabled(): Boolean

    /** 打开时清掉基线，下一次同步只记当前未读、不弹出旧信。 */
    suspend fun setEnabled(enabled: Boolean)

    suspend fun memory(): AlertMemory

    suspend fun saveMemory(memory: AlertMemory)

    /** 退出登录时清掉已见 id，开关本身保留。 */
    suspend fun clearSeen()

    suspend fun selectedProjects(): Set<String>

    suspend fun saveSelectedProjects(keys: Set<String>)

    suspend fun clearSelectedProjects()
}
