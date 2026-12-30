package com.nendo.argosy.data.sync.fixtures

import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.sync.SaveBytes
import com.nendo.argosy.data.sync.SaveVersionKeys.Companion.mainOf
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.data.sync.platform.PlatformSaveHandler
import com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry
import com.nendo.argosy.data.sync.platform.SaveWithinRoot
import com.nendo.argosy.data.sync.platform.SigilCollect
import com.nendo.argosy.data.sync.platform.SigilProbe
import com.nendo.argosy.data.sync.platform.SigilRestore
import com.nendo.argosy.data.sync.platform.SigilRestoreTarget
import com.nendo.argosy.data.sync.platform.SigilRoute
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import com.nendo.argosy.data.sync.snapshot.SnapshotStates
import io.mockk.mockk
import java.io.File

/**
 * A resolver over [gameDao] for tests whose games have a main file only.
 */
fun mainVersionFiles(gameDao: GameDao): VersionFileResolver =
    VersionFileResolver(gameDao, mockk(relaxed = true), mockk())

suspend fun SigilSaveHandler.route(gameId: Long, emulatorId: String? = null): SigilRoute? = route(mainOf(gameId), emulatorId)

suspend fun SigilSaveHandler.localRoute(gameId: Long, emulatorId: String? = null): SigilRoute? =
    localRoute(mainOf(gameId), emulatorId)

suspend fun SigilSaveHandler.sharedLibretroRoot(gameId: Long, emulatorId: String?): String? =
    sharedLibretroRoot(mainOf(gameId), emulatorId)

suspend fun SigilSaveHandler.saveWithin(gameId: Long, emulatorId: String?, path: String): SaveWithinRoot? =
    saveWithin(mainOf(gameId), emulatorId, path)

suspend fun SigilSaveHandler.lacksEmulatorUser(gameId: Long, emulatorId: String?): Boolean =
    lacksEmulatorUser(mainOf(gameId), emulatorId)

suspend fun SigilSaveHandler.isRootWithoutUnclaimedSaves(gameId: Long, emulatorId: String?, path: String): Boolean =
    isRootWithoutUnclaimedSaves(mainOf(gameId), emulatorId, path)

suspend fun SigilSaveHandler.collect(gameId: Long, emulatorId: String? = null, claimNewSaves: Boolean = false): SigilCollect =
    collect(mainOf(gameId), emulatorId, claimNewSaves)

suspend fun SigilSaveHandler.collectHashes(gameId: Long, emulatorId: String? = null, claimNewSaves: Boolean = false): SigilCollect =
    collectHashes(mainOf(gameId), emulatorId, claimNewSaves)

suspend fun SigilSaveHandler.restore(
    gameId: Long,
    unitFile: File,
    emulatorId: String? = null,
    unitName: String?,
    trackedPath: String? = null
): SigilRestore = restore(mainOf(gameId), unitFile, emulatorId, unitName, trackedPath)

suspend fun SigilSaveHandler.restoreTarget(gameId: Long, emulatorId: String?): SigilRestoreTarget? =
    restoreTarget(mainOf(gameId), emulatorId)

suspend fun SigilSaveHandler.repairForm(gameId: Long, emulatorId: String?, saveFile: File): SigilRestore =
    repairForm(mainOf(gameId), emulatorId, saveFile)

suspend fun SigilSaveHandler.restoreInto(route: SigilRoute, gameId: Long, unit: SaveBytes, unitName: String?): SigilRestore =
    restoreInto(route, mainOf(gameId), unit, unitName)

suspend fun SigilSaveHandler.probe(route: SigilRoute, gameId: Long): SigilProbe = probe(route, mainOf(gameId))

suspend fun SigilSaveHandler.convertNative(route: SigilRoute, gameId: Long, files: Map<String, ByteArray>): SigilCollect =
    convertNative(route, mainOf(gameId), files)

suspend fun PlatformSaveHandlerRegistry.isSigilRoutedFor(
    gameId: Long,
    config: SavePathConfig?,
    platformSlug: String,
    emulatorId: String
): Boolean = isSigilRoutedFor(mainOf(gameId), config, platformSlug, emulatorId)

suspend fun PlatformSaveHandlerRegistry.getHandlerFor(
    gameId: Long,
    config: SavePathConfig?,
    platformSlug: String,
    emulatorId: String
): PlatformSaveHandler = getHandlerFor(mainOf(gameId), config, platformSlug, emulatorId)

suspend fun SnapshotStates.live(game: GameEntity, emulatorId: String): SnapshotStates.Live? =
    live(VersionFile.ofMain(game), emulatorId, null)

suspend fun SnapshotStates.hasOtherCores(game: GameEntity, emulatorId: String): Boolean =
    hasOtherCores(VersionFile.ofMain(game), emulatorId)

suspend fun SnapshotStates.swapToRunningCore(game: GameEntity, emulatorId: String, channelName: String?, held: SnapshotStates.Held?) =
    swapToRunningCore(VersionFile.ofMain(game), emulatorId, channelName, held)
