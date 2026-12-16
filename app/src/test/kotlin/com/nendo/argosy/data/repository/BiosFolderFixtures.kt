package com.nendo.argosy.data.repository

import com.nendo.argosy.data.emulator.EmulatorBiosFolders
import com.nendo.argosy.data.emulator.RetroArchConfigParser
import com.nendo.argosy.data.emulator.RetroArchSaveConfig
import com.nendo.argosy.data.preferences.EmulatorBiosFolderRepository
import com.nendo.argosy.data.storage.AndroidDataMirror
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * A real [EmulatorBiosFolders] over in-memory folder choices. [retroArchSystemDirs] maps a
 * RetroArch package to the `system_directory` its config names; [mirror] defaults to a device with
 * no route into Android/data.
 */
internal fun biosFoldersOf(
    custom: Map<String, String> = emptyMap(),
    retroArchSystemDirs: Map<String, String> = emptyMap(),
    mirror: AndroidDataMirror = noAndroidDataRoute()
): EmulatorBiosFolders {
    val stored = MutableStateFlow(custom)
    val repository = mockk<EmulatorBiosFolderRepository>()
    every { repository.folders } returns stored
    coEvery { repository.setFolder(any(), any()) } answers {
        val id = firstArg<String>()
        val path = secondArg<String?>()
        stored.value = if (path.isNullOrBlank()) stored.value - id else stored.value + (id to path)
    }
    val parser = mockk<RetroArchConfigParser>()
    every { parser.parse(any()) } answers {
        retroArchSystemDirs[firstArg()]?.let { dir ->
            RetroArchSaveConfig(
                savefileDirectory = null,
                savefilesInContentDir = false,
                sortByContentDirectory = false,
                sortByCore = false,
                systemDirectory = dir
            )
        }
    }
    return EmulatorBiosFolders(repository, parser, mirror)
}

internal fun noAndroidDataRoute(): AndroidDataMirror = mockk {
    every { route } returns AndroidDataMirror.Route.NONE
    every { adoptAppOwnership(any()) } returns false
}
