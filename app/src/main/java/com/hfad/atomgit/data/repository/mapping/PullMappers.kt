package com.hfad.atomgit.data.repository.mapping

import com.hfad.atomgit.data.model.PullComment
import com.hfad.atomgit.data.model.PullDetail
import com.hfad.atomgit.data.model.PullFileChange
import com.hfad.atomgit.data.model.PullFileKind
import com.hfad.atomgit.data.model.PullParticipant
import com.hfad.atomgit.data.model.PullSummary
import com.hfad.atomgit.data.remote.dto.PullAssigneeDto
import com.hfad.atomgit.data.remote.dto.PullCommentDto
import com.hfad.atomgit.data.remote.dto.PullFileDto
import com.hfad.atomgit.data.remote.dto.PullFilesJsonDto
import com.hfad.atomgit.data.remote.dto.PullMergeableStateDto
import com.hfad.atomgit.data.remote.dto.PullRequestDto
import com.hfad.atomgit.data.remote.dto.PullReviewerDto

/**
 * 单文件 diff 字符上限。任务书要求可测试的降级阈值：
 * 超过后不把补丁放进界面，只留网页入口，避免大 diff 拖垮主线程。
 */
internal const val MaxPullDiffChars = 48_000

internal const val PullCommentType = "pr_comment"

internal fun PullRequestDto.toPullDetail(): PullDetail = PullDetail(
    number = number,
    title = title?.trim()?.takeIf { it.isNotEmpty() },
    body = body,
    state = state?.trim()?.takeIf { it.isNotEmpty() },
    mergedAt = mergedAt?.trim()?.takeIf { it.isNotEmpty() },
    mergeable = mergeable,
    mergeBlockers = mergeBlockersOf(mergeable, mergeableState),
    htmlUrl = htmlUrl?.trim()?.takeIf { it.isNotEmpty() },
    createdAt = createdAt,
    updatedAt = updatedAt,
    authorLogin = user?.login?.trim()?.takeIf { it.isNotEmpty() },
    authorName = user?.name?.trim()?.takeIf { it.isNotEmpty() },
    authorAvatarUrl = user?.avatarUrl?.trim()?.takeIf { it.isNotEmpty() },
    headRef = head?.ref?.trim()?.takeIf { it.isNotEmpty() },
    headSha = head?.sha?.trim()?.takeIf { it.isNotEmpty() },
    baseRef = base?.ref?.trim()?.takeIf { it.isNotEmpty() },
    baseSha = base?.sha?.trim()?.takeIf { it.isNotEmpty() },
    assignees = assignees.orEmpty().map { it.toParticipant() },
    reviewers = approvalReviewers.orEmpty().map { it.toParticipant() },
)

internal fun PullRequestDto.toPullSummary(): PullSummary = PullSummary(
    number = number,
    title = title?.trim()?.takeIf { it.isNotEmpty() },
    state = state?.trim()?.takeIf { it.isNotEmpty() },
    mergedAt = mergedAt?.trim()?.takeIf { it.isNotEmpty() },
    authorLogin = user?.login?.trim()?.takeIf { it.isNotEmpty() },
    authorAvatarUrl = user?.avatarUrl?.trim()?.takeIf { it.isNotEmpty() },
    updatedAt = updatedAt,
)

internal fun mergeBlockersOf(
    mergeable: Boolean?,
    state: PullMergeableStateDto?,
): List<String> = buildList {
    val conflictFailed = state?.conflictPassed == false || (state?.conflictPassed == null && mergeable == false)
    if (conflictFailed) add("存在冲突")
    if (state?.reviewersPassed == false) add("审查未通过")
    if (state?.approversPassed == false) add("批准未通过")
    if (state?.testersPassed == false) add("测试未通过")
    if (state?.ciPassed == false) add("流水线未通过")
    if (state?.discussionsPassed == false) add("还有未解决的讨论")
    if (state?.mergeBySelfPassed == false) add("不能合并自己发起的 PR")
    if (state?.branchPassed == false) add("分支不存在")
    if (state?.draftPassed == false) add("仍是草稿")
    if (state?.nonFfPassed == false) add("不能快进合并")
}

internal fun PullCommentDto.toPullComment(): PullComment = PullComment(
    id = id,
    body = body,
    authorLogin = user?.login?.trim()?.takeIf { it.isNotEmpty() },
    authorName = user?.name?.trim()?.takeIf { it.isNotEmpty() },
    authorAvatarUrl = user?.avatarUrl?.trim()?.takeIf { it.isNotEmpty() },
    createdAt = createdAt,
)

internal fun PullFilesJsonDto.binaryPaths(): Set<String> =
    diffs.orEmpty()
        .filter { it.statistic?.type.equals("binary_type", ignoreCase = true) }
        .flatMap { listOfNotNull(it.path, it.newPath, it.oldPath) }
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toSet()

internal fun PullFileDto.toFileChange(
    binary: Boolean,
    maxChars: Int = MaxPullDiffChars,
): PullFileChange {
    val patchDiff = patch?.diff?.replace("\r\n", "\n")?.trimEnd()
    val tooLarge = tooLarge == true || patch?.tooLarge == true || (patchDiff?.length ?: 0) > maxChars
    val deleted = deletedFile == true || patch?.deletedFile == true || status.isOneOf("removed", "deleted")
    val renamed = renamedFile == true || patch?.renamedFile == true || status.isOneOf("renamed")
    val added = newFile == true || patch?.newFile == true || status.isOneOf("added")
    val path = filename?.trim()?.takeIf { it.isNotEmpty() }
        ?: patch?.newPath?.trim()?.takeIf { it.isNotEmpty() }
        ?: "未命名文件"
    val previousPath = patch?.oldPath?.trim()?.takeIf { it.isNotEmpty() && it != path }
    val kind = when {
        tooLarge -> PullFileKind.Truncated
        deleted -> PullFileKind.Deleted
        renamed -> PullFileKind.Renamed
        added -> PullFileKind.Added
        binary || status.isOneOf("binary") -> PullFileKind.Binary
        else -> PullFileKind.Modified
    }
    val keepDiff = kind != PullFileKind.Truncated && kind != PullFileKind.Binary && !patchDiff.isNullOrBlank()
    return PullFileChange(
        path = path,
        previousPath = previousPath,
        kind = kind,
        additions = additions ?: 0,
        deletions = deletions ?: 0,
        diff = if (keepDiff) patchDiff else null,
        webUrl = blobUrl?.trim()?.takeIf { it.isNotEmpty() }
            ?: rawUrl?.trim()?.takeIf { it.isNotEmpty() },
    )
}

private fun PullAssigneeDto.toParticipant(): PullParticipant = PullParticipant(
    login = login?.trim()?.takeIf { it.isNotEmpty() },
    name = name?.trim()?.takeIf { it.isNotEmpty() },
    accept = accept,
    acceptStatus = acceptStatus?.trim()?.takeIf { it.isNotEmpty() },
)

private fun PullReviewerDto.toParticipant(): PullParticipant = PullParticipant(
    login = login?.trim()?.takeIf { it.isNotEmpty() },
    name = name?.trim()?.takeIf { it.isNotEmpty() },
    accept = accept,
    acceptStatus = acceptStatus?.trim()?.takeIf { it.isNotEmpty() },
)

private fun String?.isOneOf(vararg names: String): Boolean {
    val value = this?.trim()?.lowercase() ?: return false
    return names.any { it == value }
}
