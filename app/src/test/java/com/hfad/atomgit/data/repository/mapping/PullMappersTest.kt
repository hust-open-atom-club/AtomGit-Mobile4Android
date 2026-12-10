package com.hfad.atomgit.data.repository.mapping

import com.hfad.atomgit.data.model.PullFileKind
import com.hfad.atomgit.data.model.PullStatus
import com.hfad.atomgit.data.model.sameReviewTarget
import com.hfad.atomgit.data.remote.dto.PullMergeableStateDto
import com.hfad.atomgit.data.remote.dto.PullFileDto
import com.hfad.atomgit.data.remote.dto.PullPatchDto
import com.hfad.atomgit.data.remote.dto.PullRequestDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class PullMappersTest {

    @Test
    fun mergedAtMarksMergedEvenWhenStateStaysOpen() {
        val detail = PullRequestDto(
            number = 7,
            state = "open",
            mergedAt = "2026-03-01T00:00:00Z",
        ).toPullDetail()

        assertEquals(PullStatus.Merged, detail.status)
    }

    @Test
    fun summaryKeepsMergedStateAndTrimsAuthor() {
        val summary = PullRequestDto(
            number = 7,
            title = "  修复登录  ",
            state = "open",
            mergedAt = "2026-03-01T00:00:00Z",
            user = com.hfad.atomgit.data.remote.dto.ActorDto(login = " alice "),
        ).toPullSummary()

        assertEquals(7, summary.number)
        assertEquals("修复登录", summary.title)
        assertEquals("alice", summary.authorLogin)
        assertEquals(PullStatus.Merged, summary.status)
    }

    @Test
    fun summaryReportsClosedAndUnknownStates() {
        val closed = PullRequestDto(number = 8, state = "closed").toPullSummary()
        val unknown = PullRequestDto(number = 9, state = null).toPullSummary()

        assertEquals(PullStatus.Closed, closed.status)
        assertEquals(PullStatus.Unknown, unknown.status)
    }

    @Test
    fun mergeBlockersComeFromFailedChecksNotFromUnacceptedReviewers() {
        val conflict = PullRequestDto(
            number = 7,
            state = "open",
            mergeable = true,
            mergeableState = PullMergeableStateDto(
                conflictPassed = false,
                reviewersPassed = true,
                approversPassed = true,
            ),
        ).toPullDetail()
        assertEquals(listOf("存在冲突"), conflict.mergeBlockers)

        val review = PullRequestDto(
            number = 7,
            state = "open",
            mergeableState = PullMergeableStateDto(
                conflictPassed = true,
                reviewersPassed = false,
                approversPassed = true,
            ),
        ).toPullDetail()
        assertEquals(listOf("审查未通过"), review.mergeBlockers)
    }

    @Test
    fun openStateIsNotMerged() {
        val detail = PullRequestDto(number = 7, state = "open").toPullDetail()

        assertEquals(PullStatus.Open, detail.status)
        assertNull(detail.mergedAt)
    }

    @Test
    fun differentHeadIsNotTheSameReviewTarget() {
        val viewed = PullRequestDto(
            number = 7,
            state = "open",
            head = com.hfad.atomgit.data.remote.dto.PullRefDto(ref = "feature", sha = "aaa"),
        ).toPullDetail()
        val fresh = PullRequestDto(
            number = 7,
            state = "open",
            head = com.hfad.atomgit.data.remote.dto.PullRefDto(ref = "feature", sha = "bbb"),
        ).toPullDetail()

        assertFalse(viewed.sameReviewTarget(fresh))
    }

    @Test
    fun fileKindsCoverAddedDeletedRenamedBinaryAndTruncated() {
        assertEquals(PullFileKind.Added, file(newFile = true, diff = "+a").kind)
        assertEquals(PullFileKind.Deleted, file(deletedFile = true, diff = "-a").kind)
        assertEquals(
            "old.kt",
            file(renamedFile = true, oldPath = "old.kt", diff = "+a").previousPath,
        )
        assertEquals(PullFileKind.Renamed, file(renamedFile = true, diff = "+a").kind)
        assertEquals(PullFileKind.Binary, file(status = "binary").kind)
        assertEquals(PullFileKind.Binary, change(binary = true).kind)

        val truncated = change(diff = "x".repeat(20), maxChars = 10)
        assertEquals(PullFileKind.Truncated, truncated.kind)
        assertNull(truncated.diff)

        val flagged = file(tooLarge = true, diff = "+still here")
        assertEquals(PullFileKind.Truncated, flagged.kind)
        assertNull(flagged.diff)
    }

    private fun change(
        diff: String? = null,
        binary: Boolean = false,
        maxChars: Int = MaxPullDiffChars,
    ) = PullFileDto(
        filename = "app/A.kt",
        patch = PullPatchDto(diff = diff),
    ).toFileChange(binary = binary, maxChars = maxChars)

    private fun file(
        newFile: Boolean? = null,
        deletedFile: Boolean? = null,
        renamedFile: Boolean? = null,
        tooLarge: Boolean? = null,
        status: String? = null,
        oldPath: String? = null,
        diff: String? = null,
    ): com.hfad.atomgit.data.model.PullFileChange = PullFileDto(
        filename = "app/A.kt",
        status = status,
        additions = 1,
        deletions = 1,
        newFile = newFile,
        deletedFile = deletedFile,
        renamedFile = renamedFile,
        tooLarge = tooLarge,
        patch = PullPatchDto(diff = diff, oldPath = oldPath),
    ).toFileChange(binary = false)
}
