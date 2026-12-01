package com.nendo.argosy.core.notification

import android.content.Context
import android.os.Bundle
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.unmockkAll
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class ResolvedNoticeAvatarTest {

    private val store = mutableMapOf<String, Any?>()
    private val avatar = NoticeAvatar(displayName = "Mira", avatarColor = "#6366f1", pngBase64 = "iVBORw0KGgo=")
    private val images = listOf(
        NoticeImage.Avatar(avatar),
        NoticeImage.Cover("/cache/cover.jpg"),
        NoticeImage.Avatar(avatar.copy(displayName = "Kai", pngBase64 = null))
    )

    @Before
    fun backBundlesWithMap() {
        mockkConstructor(Bundle::class)
        every { anyConstructed<Bundle>().putString(any(), any()) } answers {
            store[firstArg<String>()] = secondArg<String?>()
        }
        every { anyConstructed<Bundle>().putInt(any(), any()) } answers {
            store[firstArg<String>()] = secondArg<Int>()
        }
        every { anyConstructed<Bundle>().getString(any()) } answers { store[firstArg<String>()] as String? }
        every { anyConstructed<Bundle>().getInt(any()) } answers { store[firstArg<String>()] as Int }
        every { anyConstructed<Bundle>().containsKey(any()) } answers { firstArg<String>() in store }
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `bundle round trip keeps every image in order`() {
        val notice = ResolvedNotice(title = "2 friends online", body = "Mira, Kai", images = images)

        val restored = ResolvedNotice.fromBundle(notice.toBundle())

        assertEquals(images, restored?.images)
    }

    @Test
    fun `bundle carries the full image count past the images it drops`() {
        val six = (1..6).map { NoticeImage.Cover("/cache/cover$it.jpg") }

        val restored = ResolvedNotice.fromBundle(ResolvedNotice(title = "6 saves synced", images = six).toBundle())

        assertEquals(six.take(NOTICE_STACK_DEPTH), restored?.images)
        assertEquals(6, restored?.imageTotal)
    }

    @Test
    fun `a bundle without a total restores the count of its images`() {
        val bundle = ResolvedNotice(title = "2 friends online", images = images.take(2)).toBundle()
        store.remove("noticeImageTotal")

        val restored = ResolvedNotice.fromBundle(bundle)

        assertEquals(2, restored?.imageTotal)
    }

    @Test
    fun `a notice without images restores without any`() {
        val restored = ResolvedNotice.fromBundle(ResolvedNotice(title = "Saved").toBundle())

        assertEquals(emptyList<NoticeImage>(), restored?.images)
    }

    @Test
    fun `resolving a notification carries its images`() {
        val notification = Notification(
            title = NotificationText.Raw("Mira is online"),
            category = NotificationCategory.SOCIAL,
            images = images
        )

        val resolved = notification.toResolvedNotice(mockk<Context>())

        assertEquals(images, resolved.images)
        assertEquals("Mira is online", resolved.title)
    }

    @Test
    fun `coverOf drops a missing cover`() {
        assertEquals(emptyList<NoticeImage>(), NoticeImage.coverOf(null))
        assertEquals(listOf(NoticeImage.Cover("/c.jpg")), NoticeImage.coverOf("/c.jpg"))
    }
}
