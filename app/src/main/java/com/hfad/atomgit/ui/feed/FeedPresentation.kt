package com.hfad.atomgit.ui.feed

import com.hfad.atomgit.data.model.FeedEvent
import com.hfad.atomgit.navigation.AtomGitLink
import com.hfad.atomgit.navigation.parseAtomGitLink
import java.net.URI
import java.util.Locale

internal sealed interface FeedTarget {
    data class Issue(val project: FeedProject, val number: Int, val commentId: Long? = null) : FeedTarget
    data class Pull(val project: FeedProject, val number: Int) : FeedTarget
    data class Repository(val project: FeedProject) : FeedTarget
    data class Web(val url: String) : FeedTarget
}

/** 可识别的 AtomGit 地址进入应用内详情，其余网页地址保留原始目标 */
internal fun FeedEvent.target(selectedProject: FeedProject?): FeedTarget? {
    val action = actionUrl?.let(::webUri)
    val commentId = noteId?.takeIf { it > 0 }
        ?: action?.fragment?.let { Regex("note_(\\d+)").matchEntire(it)?.groupValues?.get(1)?.toLongOrNull() }
            ?.takeIf { it > 0 }
    val actionRepo = action?.let { parseAtomGitLink(it.toString()) as? AtomGitLink.Repo }
    val projectLink = projectUrl?.let(::webUri)?.let { parseAtomGitLink(it.toString()) as? AtomGitLink.Repo }
        ?: actionRepo
    val project = projectLink?.let { FeedProject(it.owner, it.repo) } ?: selectedProject
    if (action != null) {
        val segments = action.path.orEmpty().split('/').filter { it.isNotEmpty() }
        val atomGit = action.host?.lowercase() in setOf("atomgit.com", "www.atomgit.com")
        if (atomGit && segments.size >= 4) {
            val actionProject = FeedProject(segments[0], segments[1])
            val rest = segments.drop(2).dropWhile { it == "-" }
            val number = rest.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }
            if (number != null && rest.size == 2) {
                when (rest[0]) {
                    "issues" -> return FeedTarget.Issue(actionProject, number, commentId)
                    "pulls", "pull", "merge_requests" -> return FeedTarget.Pull(actionProject, number)
                }
            }
        }
        if (actionRepo == null) return FeedTarget.Web(action.toString())
    }
    val number = noteableIid?.takeIf { it > 0 }
    if (project != null && number != null) {
        when (noteableType?.lowercase()) {
            "issue" -> return FeedTarget.Issue(project, number, commentId)
            "mergerequest", "pullrequest" -> return FeedTarget.Pull(project, number)
        }
    }
    if (actionRepo != null) {
        return FeedTarget.Repository(FeedProject(actionRepo.owner, actionRepo.repo))
    }
    return project?.let { FeedTarget.Repository(it) }
        ?: projectUrl?.let(::webUri)?.let { FeedTarget.Web(it.toString()) }
}

private fun webUri(raw: String): URI? {
    if (raw.isBlank()) return null
    val uri = runCatching {
        URI("https://atomgit.com").resolve(raw.trim())
    }.getOrNull() ?: return null
    return uri.takeIf { it.scheme?.lowercase() in setOf("https", "http") && !it.host.isNullOrBlank() }
}

internal val FeedEvent.actorLabel: String
    get() = authorName?.takeIf { it.isNotBlank() } ?: authorUsername?.takeIf { it.isNotBlank() } ?: "用户"

internal val FeedEvent.actionLabel: String
    get() = actionName?.takeIf { it.isNotBlank() } ?: "项目活动"

internal val FeedEvent.contentLabel: String?
    get() = listOf(title, noteBody, commitTitle).firstOrNull { !it.isNullOrBlank() }

/** 动作本身已经说明的状态，不再重复展示 */
internal fun impliedState(action: String): String? = when (action.trim().lowercase(Locale.ROOT)) {
    "opened", "reopened", "created", "open" -> "open"
    "closed", "close" -> "closed"
    "merged", "merge" -> "merged"
    else -> null
}