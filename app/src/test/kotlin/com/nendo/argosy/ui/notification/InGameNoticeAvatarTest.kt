package com.nendo.argosy.ui.notification

import com.nendo.argosy.core.notification.NoticeAvatar
import com.nendo.argosy.core.notification.NoticeImage
import com.nendo.argosy.core.notification.ResolvedNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InGameNoticeAvatarTest {

    private val avatar = NoticeAvatar(displayName = "Mira", avatarColor = "#6366f1", pngBase64 = "iVBORw0KGgo=")

    @Test
    fun `a notice with images draws every image it carries, newest first`() {
        val images = listOf(NoticeImage.Avatar(avatar), NoticeImage.Cover("/cache/cover.jpg"))

        val notice = ResolvedNotice(title = "Mira is online", images = images).asInGameNotice()

        assertEquals(NoticeBandArt.Images(images, total = 2), notice.icon)
    }

    @Test
    fun `a notice that crossed a bundle keeps the count of images it could not carry`() {
        val images = listOf(
            NoticeImage.Cover("/a.jpg"),
            NoticeImage.Cover("/b.jpg"),
            NoticeImage.Cover("/c.jpg")
        )

        val notice = ResolvedNotice(title = "6 saves synced", images = images, imageTotal = 6).asInGameNotice()

        assertEquals(NoticeBandArt.Images(images, total = 6), notice.icon)
    }

    @Test
    fun `a notice without images has no icon`() {
        assertNull(ResolvedNotice(title = "Saved").asInGameNotice().icon)
    }
}
