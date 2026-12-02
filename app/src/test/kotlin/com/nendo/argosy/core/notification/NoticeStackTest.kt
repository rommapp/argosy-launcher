package com.nendo.argosy.core.notification

import org.junit.Assert.assertEquals
import org.junit.Test

class NoticeStackTest {

    private fun covers(count: Int) = (1..count).map { NoticeImage.Cover("/cache/cover$it.jpg") }

    private fun pictures(images: List<NoticeImage>) = images.map { NoticeStackLayer.Picture(it) }

    @Test
    fun `one image draws as a single card`() {
        val images = covers(1)

        assertEquals(pictures(images), noticeStackLayers(images))
    }

    @Test
    fun `two images draw newest in front`() {
        val images = covers(2)

        assertEquals(pictures(images), noticeStackLayers(images))
    }

    @Test
    fun `three images all draw as themselves`() {
        val images = covers(3)

        assertEquals(pictures(images), noticeStackLayers(images))
    }

    @Test
    fun `four images put a plus two card in front of the two newest`() {
        val images = covers(4)

        assertEquals(
            listOf(NoticeStackLayer.More(2)) + pictures(images.take(2)),
            noticeStackLayers(images)
        )
    }

    @Test
    fun `six images put a plus four card in front of the two newest`() {
        val images = covers(6)

        assertEquals(
            listOf(NoticeStackLayer.More(4)) + pictures(images.take(2)),
            noticeStackLayers(images)
        )
    }

    @Test
    fun `a total past the images carried still counts every image`() {
        val carried = covers(3)

        assertEquals(
            listOf(NoticeStackLayer.More(4)) + pictures(carried.take(2)),
            noticeStackLayers(carried, total = 6)
        )
    }

    @Test
    fun `no images draw no cards`() {
        assertEquals(emptyList<NoticeStackLayer>(), noticeStackLayers(emptyList()))
    }
}
