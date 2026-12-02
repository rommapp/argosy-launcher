package com.nendo.argosy.core.notification

import com.nendo.argosy.R
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncBatchNamesTest {

    @Test
    fun `two synced games list both names`() {
        assertEquals(
            NotificationText.Res(R.string.ui_sync_notice_batch_names_two, listOf("Zelda", "Mario")),
            syncBatchNames(listOf("Zelda", "Mario"))
        )
    }

    @Test
    fun `more synced games list two names and count the rest`() {
        assertEquals(
            NotificationText.Res(R.string.ui_sync_notice_batch_names_more, listOf("Zelda", "Mario", 1)),
            syncBatchNames(listOf("Zelda", "Mario", "Kirby"))
        )
        assertEquals(
            NotificationText.Res(R.string.ui_sync_notice_batch_names_more, listOf("Zelda", "Mario", 3)),
            syncBatchNames(listOf("Zelda", "Mario", "Kirby", "Metroid", "Pikmin"))
        )
    }

    @Test
    fun `one name stands alone and none gives no line`() {
        assertEquals(NotificationText.Raw("Zelda"), syncBatchNames(listOf("Zelda")))
        assertEquals(null, syncBatchNames(emptyList()))
    }
}
