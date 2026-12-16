package com.nendo.argosy.data.sync.fixtures

import com.nendo.argosy.data.remote.romm.RomMConnectionManager
import io.mockk.every
import io.mockk.mockk

fun snapshotServer(): dagger.Lazy<RomMConnectionManager> = server(snapshots = true)

fun legacyServer(): dagger.Lazy<RomMConnectionManager> = server(snapshots = false)

private fun server(snapshots: Boolean): dagger.Lazy<RomMConnectionManager> {
    val manager = mockk<RomMConnectionManager> {
        every { snapshotsEnabled() } returns snapshots
    }
    return dagger.Lazy { manager }
}
