package com.nendo.argosy.data.sync.fixtures

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.preferences.SessionPreferencesRepository
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.SharedVersionSaves
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.data.sync.VersionWork
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter
import io.mockk.coEvery
import io.mockk.mockk

fun noSharedSaves(): SharedVersionSaves {
    val shared = mockk<SharedVersionSaves>()
    coEvery { shared.otherVersionAt(any(), any(), any()) } returns null
    coEvery { shared.ownsSave(any(), any()) } returns true
    coEvery { shared.sharingWith(any(), any()) } returns emptyList()
    return shared
}

fun mainVersionWork(gameDao: GameDao, sessions: SessionPreferencesRepository = noSessionInPlay()): VersionWork =
    versionWorkOver(mainVersionFiles(gameDao), sessions = sessions)

fun versionWorkOver(
    versionFiles: VersionFileResolver,
    router: dagger.Lazy<SnapshotSyncRouter> = legacySnapshotRouter(),
    sessions: SessionPreferencesRepository = noSessionInPlay(),
    sharedSaves: SharedVersionSaves = noSharedSaves(),
    saveVersionKeys: SaveVersionKeys = SaveVersionKeys(mockk(), mockk())
): VersionWork = VersionWork(versionFiles, saveVersionKeys, sharedSaves, mockk(relaxed = true), sessions, router)
