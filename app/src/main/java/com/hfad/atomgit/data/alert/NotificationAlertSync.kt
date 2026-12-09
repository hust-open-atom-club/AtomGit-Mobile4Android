package com.hfad.atomgit.data.alert

import com.hfad.atomgit.data.model.RepoSort
import com.hfad.atomgit.data.model.RepoVisibility
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.repository.NotificationPreferencesRepository
import com.hfad.atomgit.data.repository.NotificationRepository
import com.hfad.atomgit.data.repository.RepoRepository
import com.hfad.atomgit.data.session.CurrentAccountSource
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject
import javax.inject.Singleton

/** 与收件箱相同：最近推送的仓库，并发有上限。 */
private const val RepoCap = 8
private const val FetchConcurrency = 3
private const val PerPage = 20

/**
 * 拉取未读操作 / @。第一次只建立基线；之后的新 id 交给 [SystemNotifier]。
 * 全部仓库都失败时不把空列表当成基线。
 */
@Singleton
class NotificationAlertSync @Inject constructor(
    private val notifications: NotificationRepository,
    private val repos: RepoRepository,
    private val accountSource: CurrentAccountSource,
    private val preferences: NotificationPreferencesRepository,
    private val notifier: SystemNotifier,
    private val permission: NotificationPermission,
) {
    suspend fun sync() {
        if (!preferences.isEnabled()) return
        if (!permission.canPost()) return
        if (accountSource.get() == null) return
        val listed = repos.listMine(
            query = "",
            visibility = RepoVisibility.All,
            sort = RepoSort.PushedDesc,
            page = 1,
            perPage = RepoCap,
        )
        val repoList = when (listed) {
            is ApiResult.Failure -> return
            is ApiResult.Success -> listed.value.items.mapNotNull { item ->
                val owner = item.ownerPath
                val path = item.path
                if (owner.isBlank() || path.isBlank()) null else RepoTarget(owner, path)
            }.distinctBy { "${it.owner}/${it.path}" }
        }
        val memory = preferences.memory()
        if (repoList.isEmpty()) {
            if (!memory.baselined) {
                preferences.saveMemory(decideAlerts(emptyList(), memory).memory)
            }
            return
        }
        val pages = fetch(repoList)
        val failures = pages.count { it.second is ApiResult.Failure }
        if (failures == pages.size) return
        val incoming = pages.flatMap { (_, result) ->
            when (result) {
                is ApiResult.Success -> result.value
                is ApiResult.Failure -> emptyList()
            }
        }
        val decision = decideAlerts(incoming, memory)
        if (decision.toPost.isNotEmpty()) notifier.post(decision.toPost)
        preferences.saveMemory(decision.memory)
    }

    private suspend fun fetch(
        targets: List<RepoTarget>,
    ) = coroutineScope {
        val gate = Semaphore(FetchConcurrency)
        targets.map { repo ->
            async {
                gate.withPermit {
                    repo to notifications.listRepo(
                        owner = repo.owner,
                        repo = repo.path,
                        unread = true,
                        page = 1,
                        perPage = PerPage,
                    )
                }
            }
        }.awaitAll()
    }
}

private data class RepoTarget(val owner: String, val path: String)
