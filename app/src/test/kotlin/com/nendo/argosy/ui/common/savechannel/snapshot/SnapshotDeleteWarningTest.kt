package com.nendo.argosy.ui.common.savechannel.snapshot

import android.content.res.Resources
import com.nendo.argosy.R
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class SnapshotDeleteWarningTest {

    private val resources = mockk<Resources> {
        every { getString(R.string.save_channels_delete_confirm_latest) } returns "latest"
        every { getString(R.string.save_channels_delete_confirm_rest) } returns "rest"
        every { getQuantityString(R.plurals.save_channels_delete_confirm_pinned, 1, 1) } returns "1 pinned"
        every { getQuantityString(R.plurals.save_channels_delete_confirm_older, 3, 3) } returns "3 older"
    }

    private fun warning(pinned: Int, older: Int) = SnapshotConfirmUi.Delete(
        channelId = "channel",
        label = "Main",
        pinnedCount = pinned,
        olderSaveCount = older
    ).warning(resources)

    @Test
    fun `each kind of save the channel holds has its own line`() {
        assertEquals("latest\n1 pinned\n3 older\nrest", warning(pinned = 1, older = 3))
    }

    @Test
    fun `a kind the channel has none of is left out`() {
        assertEquals("latest\n1 pinned\nrest", warning(pinned = 1, older = 0))
        assertEquals("latest\n3 older\nrest", warning(pinned = 0, older = 3))
        assertEquals("latest\nrest", warning(pinned = 0, older = 0))
    }
}
