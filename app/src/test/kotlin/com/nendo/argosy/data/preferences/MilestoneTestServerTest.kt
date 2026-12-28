package com.nendo.argosy.data.preferences

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MilestoneTestServerTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `a build for a test server leaves the live account's milestone data alone`() = runTest {
        val file = temp.newFile("milestones.preferences_pb")
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(StandardTestDispatcher(testScheduler))) { file }
        val live = MilestonePreferencesRepository(store, isTestServer = false)
        val test = MilestonePreferencesRepository(store, isTestServer = true)
        val pins = UnsentMilestones(pins = PinChange(listOf("streak"), setOf(emptyList())))
        val record = MilestoneNoticeRecord(shown = mapOf("streak" to 3))
        live.storeUnsent("me", pins)
        live.storeNoticeRecord("me", record)
        live.setIntroduction("me", MilestoneIntroduction.DONE)
        live.setNoticeMode(MilestoneNoticeMode.COMPACT)

        test.storeUnsent("tester", UnsentMilestones())
        test.storeNoticeRecord("tester", MilestoneNoticeRecord())
        test.setIntroduction("tester", MilestoneIntroduction.WAITING)
        test.setNoticeMode(MilestoneNoticeMode.OFF)
        test.forgetList()

        assertEquals(pins, live.unsent("me"))
        assertEquals(record, live.noticeRecord("me"))
        assertEquals(MilestoneIntroduction.DONE, live.introduction("me"))
        assertEquals(MilestoneNoticeMode.COMPACT, live.noticeMode.first())
        assertTrue(store.data.first().asMap().keys.all { AccountScopedPreferenceKeys.isPerAccount(it) })
    }
}
