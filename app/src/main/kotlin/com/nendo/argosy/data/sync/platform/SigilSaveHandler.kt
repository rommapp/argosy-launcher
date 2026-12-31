package com.nendo.argosy.data.sync.platform

import android.content.Context
import com.nendo.argosy.data.emulator.ArchiveRomNaming
import com.nendo.argosy.data.emulator.BuiltinSaveBase
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.CartFeatureScanner
import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorDefinitionLayer
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.BananaNative
import com.nendo.argosy.data.emulator.NativeBuildApp
import com.nendo.argosy.data.emulator.RetroArchPathResolver
import com.nendo.argosy.data.emulator.SaveRules
import com.nendo.argosy.data.emulator.TitleIdReader
import com.nendo.argosy.data.local.dao.SigilSyncStateDao
import com.nendo.argosy.data.local.entity.SigilSyncStateEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.sync.SaveUnitResolver
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.data.emulator.forVersion
import com.nendo.argosy.util.AppPaths
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.SwitchProfileParser
import com.nendo.argosy.data.emulator.savepath.FlycastStandaloneConfig
import com.nendo.argosy.data.emulator.savepath.Pcsx2CardsOnDisk
import com.nendo.argosy.data.emulator.savepath.Pcsx2DataFolder
import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.remote.romm.RomMConnectionManager
import com.nendo.argosy.data.repository.EmulatorSaveConfigRepository
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.SAVE_ACCESS_NOT_PREPARED
import com.nendo.argosy.data.storage.isProvenAbsent
import com.nendo.argosy.data.sync.FalSigilFileAccess
import com.nendo.argosy.data.sync.SaveBytes
import com.nendo.argosy.data.titledb.TitleDbRepository
import com.nendo.argosy.util.Logger
import com.nendo.sigil.PosixFileAccess
import com.nendo.sigil.Sigil
import com.nendo.sigil.SigilException
import com.nendo.sigil.SigilFileAccess
import com.nendo.sigil.SigilResult
import com.nendo.sigil.SigilSaveUnit
import com.nendo.sigil.SigilStreamFileAccess
import com.nendo.sigil.SigilSyncResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where a game's saves are and which Sigil layout reads them. [root] is the folder on this device;
 * Sigil is given [sigilRoot] with [accessThrough]. [openFolder] marks an [OpenSavesFolder] root,
 * and [renamedAnchor] names the layout anchor a [RenamedAnchorFolder] root stands for. [builtin]
 * marks the built-in player's saves.
 */
data class SigilRoute(
    val layout: String,
    val root: String,
    val emulatorPackage: String?,
    val profile: String?,
    val options: Map<String, String> = emptyMap(),
    val libretro: Boolean = false,
    val openFolder: Boolean = false,
    val renamedAnchor: String? = null,
    val builtin: Boolean = false
) {
    val sigilRoot: String
        get() = when {
            openFolder -> OpenSavesFolder.SIGIL_ROOT
            renamedAnchor != null -> RenamedAnchorFolder.SIGIL_ROOT
            else -> root
        }

    fun accessThrough(files: SigilFileAccess): SigilFileAccess = when {
        renamedAnchor != null && files is SigilStreamFileAccess -> RenamedAnchorStreamAccess(files, root, renamedAnchor)
        renamedAnchor != null -> RenamedAnchorAccess(files, root, renamedAnchor)
        !openFolder -> files
        files is SigilStreamFileAccess -> OpenSavesFolderStreamAccess(files, root)
        else -> OpenSavesFolderAccess(files, root)
    }

    /**
     * The file on this device for [relative], a path Sigil gave under [sigilRoot].
     */
    fun fileFor(relative: String): File = when {
        openFolder -> File(root, OpenSavesFolder.inside(relative))
        renamedAnchor != null -> File(root, RenamedAnchorFolder.inside(relative, renamedAnchor) ?: relative)
        else -> File(root, relative)
    }
}

/**
 * Where a restore places a game's save. [anchored] is false for a placement that stores no Sigil
 * sync state for [route]'s root.
 */
data class SigilRestoreTarget(val route: SigilRoute, val anchored: Boolean)

sealed class SigilCollect {
    data object NotRouted : SigilCollect()
    data object Absent : SigilCollect()
    data class Unreadable(
        val reason: String,
        val damagedFile: String? = null,
        val missingSaveId: Boolean = false
    ) : SigilCollect()

    /**
     * [bytes] is the unit, null for a collect that read the hashes only; a [SaveBytes.Temporary]
     * unit belongs to the caller. [size] is the unit's length either way. [root] is the save root
     * the unit was collected from. [pending] is the Sigil sync state this collect produced; it is
     * stored through [SigilSaveHandler.commit] once the unit reached RomM.
     */
    data class Found(
        val bytes: SaveBytes?,
        val size: Long,
        val artifact: String,
        val contentHash: String,
        val identityHash: String,
        val shape: String = SHAPE_SINGLE,
        val root: String? = null,
        val pending: SigilPendingState? = null
    ) : SigilCollect()

    companion object {
        const val SHAPE_SINGLE = "SINGLE"
        const val SHAPE_MULTI = "MULTI"
        const val SHAPE_FOLDER = "FOLDER"
    }
}

class SigilPendingState internal constructor(internal val row: SigilSyncStateEntity)

internal class NativeArrangement(val layout: String, val files: Map<String, ByteArray>, val options: Map<String, String>)

sealed class SigilRestore {
    data object NotRouted : SigilRestore()
    /**
     * [identityHash] is the identity Sigil gives the restored unit, empty when it gave none.
     */
    data class Restored(val hardcoreMarker: Boolean, val identityHash: String = "") : SigilRestore()

    /**
     * [code] is the [SigilException] code Sigil refused with, or null for a refusal Argosy made
     * itself.
     */
    data class Refused(val reason: String, val code: Int? = null) : SigilRestore()
}

/**
 * The save under a route's root as it is now, read without storing any Sigil sync state.
 * [anchored] says a sync state from an earlier restore or upload exists for the root, and
 * [changed] whether the saves differ from it; [changed] means nothing when [anchored] is false.
 */
sealed class SigilProbe {
    data object Absent : SigilProbe()
    data class Unreadable(val reason: String) : SigilProbe()
    data class Unsupported(val reason: String) : SigilProbe()
    data class Found(val unit: SigilCollect.Found, val anchored: Boolean, val changed: Boolean) : SigilProbe()
}

/**
 * The save handler for every emulator whose saves Sigil collects and restores: memory cards,
 * GCI folders and profile save trees. Sigil decides which files are the game's and what travels
 * to RomM; Argosy supplies the save root, the file access and the decision to write.
 */
@Singleton
class SigilSaveHandler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val versionFiles: VersionFileResolver,
    private val emulatorResolver: EmulatorResolver,
    private val emulatorSaveConfigRepository: EmulatorSaveConfigRepository,
    private val switchProfileParser: SwitchProfileParser,
    private val titleDbRepository: TitleDbRepository,
    private val emulatorConfigDao: EmulatorConfigDao,
    private val fal: FileAccessLayer,
    private val connectionManager: dagger.Lazy<RomMConnectionManager>,
    private val saveUnitResolver: SaveUnitResolver,
    private val builtinSaveBase: BuiltinSaveBase,
    private val retroArchPathResolver: RetroArchPathResolver,
    private val sigilSyncStateDao: SigilSyncStateDao,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val cartFeatureScanner: CartFeatureScanner,
    private val saveLocator: SigilSaveLocator,
    private val titleIdReader: TitleIdReader
) : PlatformSaveHandler {

    companion object {
        private const val TAG = "SigilSaveHandler"
        private const val NO_SAVE_ID = "the game has no save id, and its file gave none"
        private const val TOO_LARGE = "the save is too large to collect in memory"
        private const val UNFINDABLE_ID =
            "the save carries another game's id, and on a memory card shared by games it couldn't be told apart again"
        private val MEMORY_CARD_PLATFORMS = setOf("psx", "ps2", "gc")
        private const val UNIT_DIR = "sigil_units"
        private const val STALE_UNIT_MS = 6 * 60 * 60 * 1000L
        private const val NEUTRAL_SRAM_NAME = "save.sram"
        private val SRAM_NAMED_SINGLE_PLATFORMS = setOf("gb", "gbc", "gba")
        private val FORM_REPAIR_PLATFORMS = setOf("gba")
        private val RAW_CARD_PLATFORMS = setOf("ps2")
        private val ZIP_MAGIC = listOf(0x50, 0x4B)
        private const val GBA_CLOCK_FOOTER = 16L
        private const val GBA_FOOTER_ALIGNMENT = 512L
        private const val VBA_NEXT_FILE_SIZE = 0x22000L
        private const val GBA_CORE_SAVE_MEMORY = 0x20000L

        /**
         * Whether a raw save on [platformSlug] is a memory card several games share, which only
         * Sigil can take one game's saves out of.
         */
        fun sharesRawCards(platformSlug: String): Boolean =
            PlatformDefinitions.getCanonicalSlug(platformSlug) in RAW_CARD_PLATFORMS

        private fun isZip(file: File): Boolean = file.inputStream().use { input ->
            ZIP_MAGIC.all { input.read() == it }
        }

        internal fun isUnder(root: String, path: String): Boolean {
            val base = root.trimEnd('/')
            return path.trimEnd('/').let { it == base || it.startsWith("$base/") }
        }

        /**
         * Whether a [length]-byte save on [platformSlug] is another emulator's form that the
         * built-in core refuses, being longer than its 128 KiB save memory: standalone mGBA's
         * 16-byte clock footer past 128 KiB of flash, or VBA Next's 136 KiB file. A shorter
         * footered file loads as it is, with the clock where the core reads it.
         */
        fun needsFormRepair(platformSlug: String, length: Long): Boolean {
            if (PlatformDefinitions.getCanonicalSlug(platformSlug) !in FORM_REPAIR_PLATFORMS) return false
            if (length <= GBA_CORE_SAVE_MEMORY) return false
            val footered = length % GBA_FOOTER_ALIGNMENT == GBA_CLOCK_FOOTER
            return footered || length == VBA_NEXT_FILE_SIZE
        }

        const val GENERIC_LIBRETRO_LAYOUT = "libretro"

        private val rules: SaveRules get() = CustomEmulatorOverlays.saveRules

        private fun anchorFolders(layout: String): List<String>? =
            rules.layouts[layout]?.folders?.takeIf { it.isNotEmpty() }

        internal fun libretroUserDir(layout: String): String? = rules.layouts[layout]?.coreFolder

        private const val PCSX2_LAYOUT = "pcsx2"
        private const val PCSX2_MEMCARD_DIR = "pcsx2/memcards"
        const val PCSX2_STANDALONE_LAYOUT = "pcsx2_standalone"
        private const val PCSX2_STANDALONE_CARD_DIR = "memcards"
        private const val PCSX2_DEFAULT_CARD = Pcsx2CardsOnDisk.DEFAULT_CARD
        private const val PS2_CARD_SUFFIX = ".ps2"

        private const val FLYCAST_LAYOUT = "flycast"
        private const val FLYCAST_PER_CONTENT_VMUS = "reicast_per_content_vmus"
        private val FLYCAST_PER_GAME_VALUES = setOf("VMU A1", "All VMUs")
        private const val FLYCAST_SHARED_DIR = "dc"
        const val FLYCAST_STANDALONE_LAYOUT = "flycast_standalone"
        const val MGBA_STANDALONE_LAYOUT = "mgba_standalone"

        const val PIZZABOY_SC_LAYOUT = "pizzaboysc_standalone"

        val CONFIGURED_FOLDER_ROOT_LAYOUTS =
            setOf(FLYCAST_STANDALONE_LAYOUT, MGBA_STANDALONE_LAYOUT, PIZZABOY_SC_LAYOUT)

        /**
         * Layouts whose files on disk no other emulator reads. Their saves travel only as Sigil
         * units, on every server version.
         */
        val PACKED_LAYOUTS = setOf(PIZZABOY_SC_LAYOUT)

        private const val PCSX2_SLOT1_OPTION = "Slot1_Filename"

        private val SAVE_ID_PLATFORMS =
            setOf("wii", "wiiu", "3ds", "n3ds", "switch", BananaNative.PLATFORM_SLUG, "vita", "ps3", "psp")

        /**
         * Whether [layout] finds a game's saves on [platformSlug] only by its save id: every Sigil
         * layout on these platforms except the generic libretro one, which goes by file name.
         */
        fun keyedBySaveId(layout: String, platformSlug: String): Boolean =
            layout != GENERIC_LIBRETRO_LAYOUT &&
                PlatformDefinitions.getCanonicalSlug(platformSlug) in SAVE_ID_PLATFORMS

        private val PROFILE_FROM_EMULATOR_LAYOUTS = setOf("yuzu", "eden", "citron", "sudachi", "lemon")

        /**
         * The unowned shared-volume saves that were not unowned at the previous collect, given that
         * collect's newline-joined names. Null [previous] means no collect has seen the volume yet,
         * and then nothing is new.
         */
        fun newlyUnowned(previous: String?, unowned: List<String>): List<String> {
            if (previous == null) return emptyList()
            val known = previous.split('\n').filter { it.isNotEmpty() }.toSet()
            return unowned.filterNot { it in known }
        }

        fun holdsNoUnclaimedSaves(route: SigilRoute, path: String, unowned: String?): Boolean =
            route.root == path && unowned.isNullOrEmpty()

        /**
         * Names the save at [location]: equal for two games exactly when they write the same one.
         * Saves on a container every game shares go by the game's id, or its file name without one.
         */
        fun saveKey(location: SigilSaveLocation, game: GameEntity): String {
            if (location.own.isNotEmpty()) return location.own.map { it.lowercase() }.sorted().joinToString("\n")
            val title = game.saveId?.takeIf { it.isNotBlank() }
                ?: game.titleId?.takeIf { it.isNotBlank() }
                ?: game.localPath?.let { File(it).nameWithoutExtension }
                ?: game.title
            return title.lowercase()
        }

        private val NO_STATE = ByteArray(0)

        fun collectRow(stored: SigilSyncStateEntity?, collected: SigilSyncStateEntity, claimed: Boolean): SigilSyncStateEntity =
            if (claimed) collected else collected.copy(state = stored?.state ?: NO_STATE)

        fun commitRow(stored: SigilSyncStateEntity?, pending: SigilSyncStateEntity, now: Long): SigilSyncStateEntity =
            pending.copy(unowned = stored?.unowned ?: pending.unowned, updatedAt = now)

        fun committedState(stored: SigilSyncStateEntity?): ByteArray? = stored?.state?.takeIf { it.isNotEmpty() }

        /**
         * The shape RomM records for a unit collect reported as [sigilShape].
         */
        fun unitShape(sigilShape: SigilSaveUnit.Shape): String = when (sigilShape) {
            SigilSaveUnit.Shape.Multi -> SigilCollect.SHAPE_MULTI
            SigilSaveUnit.Shape.Folder -> SigilCollect.SHAPE_FOLDER
            else -> SigilCollect.SHAPE_SINGLE
        }

        /**
         * The shape RomM records for a unit read back from [file], such as a cached copy: not a zip
         * is SINGLE, a flat zip MULTI, and a zip of folders FOLDER.
         */
        fun unitShape(file: File): String {
            val names = runCatching {
                java.util.zip.ZipFile(file).use { zip -> zip.entries().toList().map { it.name } }
            }.getOrDefault(emptyList())
            return when {
                names.isEmpty() -> SigilCollect.SHAPE_SINGLE
                names.none { '/' in it.trimEnd('/') } -> SigilCollect.SHAPE_MULTI
                else -> SigilCollect.SHAPE_FOLDER
            }
        }

        /**
         * The file name a unit is pushed under. Sigil names a single-file Game Boy family unit after
         * the content. RomM's neutral name for that file is `save.sram`, and RomM up to 5.5.0-beta.1
         * refuses any other name for it.
         */
        fun pushName(platformSlug: String, unit: SigilCollect.Found): String =
            if (unit.shape == SigilCollect.SHAPE_SINGLE &&
                PlatformDefinitions.getCanonicalSlug(platformSlug) in SRAM_NAMED_SINGLE_PLATFORMS
            ) {
                NEUTRAL_SRAM_NAME
            } else {
                unit.artifact
            }

        /**
         * The id [game]'s saves are keyed by. A Switch-family game with none stored, as one played
         * from a native build that was never read from its dump, is keyed by its application id.
         */
        fun saveIdOf(game: GameEntity): String =
            game.saveId?.takeIf { it.isNotBlank() }
                ?: game.titleId?.let { NativeBuildApp.forPlatform(game.platformSlug)?.applicationId(it) }
                ?: ""

        /**
         * The slug Sigil is handed for [platformSlug]. RomM names Switch 2 `switch-2`, which Sigil
         * only knows as `switch2`. Every other slug passes through unchanged, since it is part of
         * the identity of saves already stored.
         */
        fun sigilPlatformSlug(platformSlug: String): String =
            if (PlatformDefinitions.getCanonicalSlug(platformSlug) == BananaNative.PLATFORM_SLUG) {
                BananaNative.PLATFORM_SLUG
            } else {
                platformSlug
            }

        fun layoutPlatformKey(platformSlug: String): String = PlatformDefinitions.getCanonicalSlug(platformSlug)

        fun isBuiltinLayoutEmulator(
            emulatorId: String,
            trusted: EmulatorDefinitionLayer? = CustomEmulatorOverlays.trusted
        ): Boolean =
            trusted?.sigilLayouts?.keys?.any { (_, id) -> id == emulatorId } == true

        fun layoutFor(emulatorId: String, platformSlug: String): String? {
            val platform = layoutPlatformKey(platformSlug)
            val current = CustomEmulatorOverlays.current
            return current?.trusted?.sigilLayouts?.get(platform to emulatorId)
                ?: current?.user?.sigilLayouts?.get(platform to emulatorId)
        }

        /**
         * The Sigil layout a libretro [core] saves in on [platformSlug], or null when Sigil does not
         * route it. The built-in-only layouts never route under RetroArch.
         */
        fun libretroLayoutFor(platformSlug: String, core: String, retroArch: Boolean): String? {
            val rule = rules.platforms[PlatformDefinitions.getCanonicalSlug(platformSlug)] ?: return null
            val covered = if (retroArch) rule.cores else rule.cores + rule.builtinCores
            return libretroLayoutName(core).takeIf { it in covered }
        }

        /**
         * The name Sigil knows a libretro [core]'s save layout by. Core option overrides stay keyed
         * by [core] itself.
         */
        fun libretroLayoutName(core: String): String = rules.cores[core]?.layout ?: core

        /**
         * Sigil's generic libretro layout ({stem}.srm and {stem}.rtc) for a [core] that has no layout
         * of its own on [platformSlug] under either frontend, or null when it has one. The generic
         * layout places saves on this device only and never decides what travels to RomM.
         */
        fun genericLibretroLayoutFor(platformSlug: String, core: String): String? {
            val hasOwn = libretroLayoutFor(platformSlug, core, retroArch = false) != null
            return GENERIC_LIBRETRO_LAYOUT.takeUnless { hasOwn }
        }

        internal fun nativeArrangements(
            layout: String,
            subdirs: List<String>,
            options: Map<String, String>,
            files: Map<String, ByteArray>,
            contentName: String
        ): List<NativeArrangement> {
            val named = listOfNotNull(files, underContentName(files, contentName))
            val placed = named.flatMap { set ->
                (listOf("") + subdirs).map { prefix ->
                    NativeArrangement(layout, if (prefix.isEmpty()) set else set.mapKeys { "$prefix/${it.key}" }, options)
                }
            }
            return listOfNotNull(folderCardArrangement(layout, options, files)) + placed
        }

        private fun underContentName(files: Map<String, ByteArray>, contentName: String): Map<String, ByteArray>? {
            val (name, bytes) = files.entries.singleOrNull() ?: return null
            val extension = name.substringAfterLast('.', "")
            if ('/' in name || extension.isEmpty()) return null
            val expected = "${contentName.substringBeforeLast('.')}.$extension"
            return mapOf(expected to bytes).takeIf { expected != name }
        }

        private fun folderCardArrangement(
            layout: String,
            options: Map<String, String>,
            files: Map<String, ByteArray>
        ): NativeArrangement? {
            val cardOptions = folderCardOptions(layout, options) ?: return null
            val entries = folderCardEntries(files) ?: return null
            val card = "$PCSX2_STANDALONE_CARD_DIR/${cardOptions.getValue(PCSX2_SLOT1_OPTION)}"
            val laid = entries.mapKeys { "$card/${it.key}" }
            val superblock = "$card/${Ps2FolderCardSuperblock.FILE_NAME}"
            val formatted = if (Ps2FolderCardSuperblock.isFormatted(laid[superblock])) {
                laid
            } else {
                laid + (superblock to Ps2FolderCardSuperblock.formatted8Mb())
            }
            return NativeArrangement(PCSX2_STANDALONE_LAYOUT, formatted, cardOptions)
        }

        private fun folderCardOptions(layout: String, options: Map<String, String>): Map<String, String>? =
            when (layout) {
                PCSX2_STANDALONE_LAYOUT -> {
                    val card = options[PCSX2_SLOT1_OPTION]?.takeIf { it.isNotBlank() } ?: PCSX2_DEFAULT_CARD
                    options + (PCSX2_SLOT1_OPTION to card)
                }
                PCSX2_LAYOUT -> mapOf(PCSX2_SLOT1_OPTION to PCSX2_DEFAULT_CARD)
                else -> null
            }

        private fun folderCardEntries(files: Map<String, ByteArray>): Map<String, ByteArray>? {
            if (files.keys.any { '/' !in it }) return null
            val root = files.keys.map { it.substringBefore('/') }.distinct().singleOrNull()
            val cardRooted = root != null && (
                root.endsWith(PS2_CARD_SUFFIX, ignoreCase = true) ||
                    "$root/${Ps2FolderCardSuperblock.FILE_NAME}" in files
                )
            return if (cardRooted) files.mapKeys { it.key.removePrefix("$root/") } else files
        }

        /**
         * Where the built-in PS2 core keeps its shared memory cards: `pcsx2/memcards` under the
         * libretro system directory, not the per-game save directory.
         */
        fun pcsx2MemcardRoot(libretroSystemDir: File): String =
            File(libretroSystemDir, PCSX2_MEMCARD_DIR).absolutePath

        fun rootFor(basePath: String, layout: String): String? =
            anchorFolders(layout)?.let { rootFor(basePath, it) }

        /**
         * The save root for a path set above the layout's folders: [path] itself, when one of the
         * layout's anchor folders exists directly inside it.
         */
        fun rootAbove(path: String, layout: String, isDirectory: (String) -> Boolean): String? {
            val root = path.trimEnd('/')
            val anchors = anchorFolders(layout) ?: return null
            return root.takeIf { anchors.any { anchor -> isDirectory("$root/${anchor.substringBefore('/')}") } }
        }

        /**
         * The save root a layout expects, found in [basePath] by the first folder of one of the
         * layout's subfolders: `memcards` gives the folder that holds `memcards/`.
         */
        fun rootFor(basePath: String, subdirs: List<String>): String? {
            val path = basePath.trimEnd('/')
            for (subdir in subdirs) {
                val index = anchorIndex(path, subdir.substringBefore('/')) ?: continue
                return path.substring(0, index)
            }
            return null
        }

        /**
         * Whether [path] names a Sigil anchor folder or a card or volume directly inside one.
         * Deeper paths, such as one game's folder on a PCSX2 folder card, are not protected. The
         * save root above the anchor is [holdsSaveRoot].
         */
        fun isProtectedSavePath(path: String): Boolean {
            val trimmed = path.trimEnd('/')
            return anchorsFor(trimmed).any { anchor ->
                val index = anchorIndex(trimmed, anchor) ?: return@any false
                val below = trimmed.substring(index + anchor.length + 1).trimStart('/')
                below.isEmpty() || !below.contains('/')
            }
        }

        /**
         * Whether [path] is a Sigil save root: a folder with one of a layout's anchor folders
         * directly inside it, such as an emulator's `files` folder holding `nand`.
         */
        fun holdsSaveRoot(path: String, isDirectory: (String) -> Boolean): Boolean {
            val trimmed = path.trimEnd('/')
            return anchorsFor(trimmed).map { it.substringBefore('/') }.distinct()
                .any { isDirectory("$trimmed/$it") }
        }

        private fun anchorsFor(path: String): List<String> =
            rules.layouts.values
                .filter { rule -> rule.packages.isEmpty() || rule.packages.any { "/$it/" in "$path/" } }
                .flatMap { it.folders }.distinct()

        internal fun missingRoot(fal: FileAccessLayer, root: String): SigilCollect? = when {
            fal.isDirectory(root) -> null
            fal.isProvenAbsent(root) -> SigilCollect.Absent
            else -> SigilCollect.Unreadable("the save root $root can't be read")
        }

        /**
         * The root for [path], a folder an emulator's settings report, when it stands in for one
         * of the layout's anchor folders under another name: the anchor the packaged
         * [defaultPaths] run through, with [path] ending in the same folders below it. Null when
         * no packaged path runs through a one-folder anchor or [path] ends differently.
         */
        fun renamedAnchorRoot(path: String, layout: String, defaultPaths: List<String>): EmulatorSaveRoot? {
            val anchors = anchorFolders(layout).orEmpty().filter { '/' !in it }
            val (anchor, below) = defaultPaths.firstNotNullOfOrNull { default ->
                val trimmed = default.trimEnd('/')
                anchors.firstNotNullOfOrNull { anchor ->
                    anchorIndex(trimmed, anchor)?.let { anchor to trimmed.substring(it + anchor.length + 1).trim('/') }
                }
            } ?: return null
            val reported = path.trimEnd('/')
            val folder = if (below.isEmpty()) reported else reported.removeSuffix("/$below").takeIf { it != reported }
            return folder?.takeIf { it.isNotEmpty() }?.let { EmulatorSaveRoot(it, renamedAnchor = anchor) }
        }

        private fun anchorIndex(path: String, anchor: String): Int? {
            val marker = "/$anchor"
            return path.indexOf("$marker/").takeIf { it >= 0 }
                ?: path.takeIf { it.endsWith(marker) }?.let { it.length - marker.length }
        }
    }

    private val fileAccess = FalSigilFileAccess(fal)

    private val saveRoots = EmulatorSaveRoots(context, fal, emulatorSaveConfigRepository)

    private val genesisSaveMemory = GenesisSaveMemory()

    private val cardsInStep by lazy { CardsInStep(context) }

    /**
     * Whether every routed save travels as a Sigil unit: on a RomM 5.5+ server, and while
     * disconnected from a server last seen at 5.5+. Older servers, and a server never reached,
     * keep the legacy formats for every save [route] does not route.
     */
    fun unitsEnabled(): Boolean = connectionManager.get().snapshotsEnabled()

    fun routes(emulatorId: String, platformSlug: String): Boolean =
        layoutFor(emulatorId, platformSlug)?.let { unitsEnabled() || it in PACKED_LAYOUTS } == true

    /**
     * The game's Sigil route for what travels to RomM. While [unitsEnabled] is false it routes only
     * [PACKED_LAYOUTS] and a game whose saves sit on a container every game shares and on none of
     * its own files, as [SigilSaveLocation.onSharedContainer] reads the root now.
     */
    suspend fun route(version: SaveVersion, emulatorId: String? = null): SigilRoute? = withContext(Dispatchers.IO) {
        val file = versionFiles.resolve(version) ?: return@withContext null
        routeOf(file, emulatorId)
    }

    private suspend fun routeOf(file: VersionFile, emulatorId: String?): SigilRoute? {
        val resolved = resolveRoute(file, emulatorId, allowGeneric = false) ?: return null
        return resolved.takeIf {
            unitsEnabled() || resolved.layout in PACKED_LAYOUTS || savesOnSharedContainer(resolved, file)
        }
    }

    /**
     * Whether [version]'s save under [emulatorId] belongs under an emulator user and the emulator
     * has none yet, as Eden before its first start: a restore then has no folder to place the
     * save in.
     */
    suspend fun lacksEmulatorUser(version: SaveVersion, emulatorId: String?): Boolean = withContext(Dispatchers.IO) {
        val route = route(version, emulatorId) ?: return@withContext false
        if (route.profile != null) return@withContext false
        if (Sigil.layouts().none { it.id == route.layout && it.profiles }) return@withContext false
        when (openRoot(route)) {
            SigilCollect.Absent -> return@withContext true
            is SigilCollect.Unreadable -> return@withContext false
            else -> Unit
        }
        runCatching {
            Sigil.listProfiles(route.layout, route.sigilRoot, route.accessThrough(fileAccess))
        }.getOrNull()?.isEmpty() == true
    }

    /**
     * The save root Sigil would use for [version] under [emulatorId], generic libretro layout
     * included, whether or not the game routes through Sigil today.
     */
    suspend fun saveRootFor(version: SaveVersion, emulatorId: String?): String? =
        localRoute(version, emulatorId)?.root

    private suspend fun savesOnSharedContainer(route: SigilRoute, file: VersionFile): Boolean {
        val location = locate(route, file) ?: return false
        if (location.onSharedContainer) {
            Logger.debug(TAG, "[SaveSync] SIGIL | game ${file.game.id} keeps its saves on shared ${location.shared} under ${route.layout}, routing it as a unit")
        }
        return location.onSharedContainer
    }

    private suspend fun locate(route: SigilRoute, file: VersionFile): SigilSaveLocation? {
        openRoot(route)?.let {
            Logger.debug(TAG, "[SaveSync] SIGIL | locate game ${file.game.id}: root ${route.root} not open: $it")
            return null
        }
        val keyed = withSaveId(route, file)
        return saveLocator.locate(route, identity(route, keyed.game, titleIdCandidates(keyed)), contentName(route, keyed.game))
    }

    /**
     * The save root of [version]'s libretro route for [emulatorId] when its saves sit only on
     * containers every game shares there, on any server.
     */
    suspend fun sharedLibretroRoot(version: SaveVersion, emulatorId: String?): String? = withContext(Dispatchers.IO) {
        val file = versionFiles.resolve(version) ?: return@withContext null
        val route = resolveRoute(file, emulatorId, allowGeneric = false)?.takeIf { it.libretro }
            ?: return@withContext null
        route.root.takeIf { locate(route, file)?.onSharedContainer == true }
    }

    /**
     * The files on this device that [version]'s saves sit in under its local route for
     * [emulatorId]: the shared cards or volumes and the version's own files present there.
     */
    suspend fun liveSaveFiles(version: SaveVersion, emulatorId: String?): List<File> = withContext(Dispatchers.IO) {
        val file = versionFiles.resolve(version) ?: return@withContext emptyList()
        val route = resolveRoute(file, emulatorId, allowGeneric = true) ?: return@withContext emptyList()
        val location = locate(route, file) ?: return@withContext emptyList()
        (location.shared + location.own).map(route::fileFor)
    }

    /**
     * The save [version] keeps under [path], when [path] is the folder its route for [emulatorId]
     * shares with other saves. Null when [path] is the save itself or cannot be listed.
     */
    suspend fun saveWithin(version: SaveVersion, emulatorId: String?, path: String): SaveWithinRoot? = withContext(Dispatchers.IO) {
        val file = versionFiles.resolve(version) ?: return@withContext null
        val route = routeOf(file, emulatorId)?.takeIf { it.root == path } ?: return@withContext null
        val location = locate(route, file) ?: return@withContext null
        val game = versionFiles.resolve(version)?.game ?: return@withContext null
        SaveWithinRoot(
            key = saveKey(location, game),
            files = location.own.ifEmpty { location.shared }.map(route::fileFor)
        )
    }

    /**
     * The game's Sigil route whatever server Argosy last reached, for placing saves on this
     * device. [route] is the route for what travels to RomM. Only this route falls back to
     * [GENERIC_LIBRETRO_LAYOUT] for a libretro core with no layout of its own.
     */
    suspend fun localRoute(version: SaveVersion, emulatorId: String? = null): SigilRoute? = withContext(Dispatchers.IO) {
        versionFiles.resolve(version)?.let { resolveRoute(it, emulatorId, allowGeneric = true) }
    }

    private suspend fun resolveRoute(
        file: VersionFile,
        emulatorId: String?,
        allowGeneric: Boolean
    ): SigilRoute? = withContext(Dispatchers.IO) {
        if (!file.isMain && file.romPath == null) return@withContext null
        val game = file.game
        val emulatorPackage = emulatorResolver.getEmulatorPackageForGame(game.id, game.platformId, game.platformSlug)
        val explicitId = emulatorId?.takeIf { it.isNotBlank() && it != "default" }
        val packageId = emulatorPackage?.let { emulatorResolver.resolveEmulatorId(it) }
        if (explicitId == null && emulatorPackage != null && packageId == null) return@withContext null
        val effectiveId = explicitId
            ?: packageId
            ?: emulatorResolver.getPreferredEmulatorId(game.platformSlug)
            ?: return@withContext null
        if (effectiveId in PlatformSaveHandlerRegistry.UNIT_EMULATOR_IDS) {
            return@withContext libretroRoute(file, effectiveId, allowGeneric)
        }
        val config = SavePathRegistry.getConfigForPlatform(effectiveId, game.platformSlug)
            ?: emulatorPackage?.let { SavePathRegistry.getConfigForPlatformByPackage(it, game.platformSlug) }
            ?: return@withContext null
        val layout = layoutFor(config.emulatorId, game.platformSlug) ?: return@withContext null
        val found = saveRoots.rootFor(config, game.platformSlug, layout, emulatorPackage) ?: return@withContext null
        if (layout == FLYCAST_STANDALONE_LAYOUT) return@withContext flycastStandaloneRoute(found.path, emulatorPackage)
        SigilRoute(
            layout = layout,
            root = found.path,
            emulatorPackage = emulatorPackage,
            profile = profileFor(layout, emulatorPackage, found),
            options = optionsFor(layout, game, config.emulatorId, found.path, emulatorPackage),
            openFolder = found.open,
            renamedAnchor = found.renamedAnchor
        )
    }

    private fun flycastStandaloneRoute(dataDir: String, emulatorPackage: String?): SigilRoute? {
        val settings = FlycastStandaloneConfig.read(dataDir, fal)
        val vmuDir = settings.vmuDir ?: run {
            Logger.warn(TAG, "[SaveSync] SIGIL | flycast VMU folder has no file path, not routing")
            return null
        }
        return SigilRoute(
            layout = FLYCAST_STANDALONE_LAYOUT,
            root = vmuDir,
            emulatorPackage = emulatorPackage,
            profile = null,
            options = settings.sigilOptions
        )
    }

    private suspend fun libretroRoute(file: VersionFile, emulatorId: String, allowGeneric: Boolean): SigilRoute? {
        val game = file.game
        val retroArch = emulatorId in PlatformSaveHandlerRegistry.RETROARCH_EMULATOR_IDS
        val core = saveUnitResolver.layoutFor(game, emulatorId, null) ?: return null
        val specific = libretroLayoutFor(game.platformSlug, core, retroArch)
        val layout = specific
            ?: genericLibretroLayoutFor(game.platformSlug, core)?.takeIf { allowGeneric }
            ?: return null
        val options = if (retroArch || specific == null) {
            emptyMap()
        } else {
            saveUnitResolver.optionsFor(core, game.id.takeIf { game.perGameSettingsEnabled })
        }
        val root = if (retroArch) retroArchRoot(game, emulatorId, core, layout) else builtinRoot(file, layout, options)
        if (root == null) {
            Logger.warn(TAG, "[SaveSync] SIGIL | no root for layout=$layout emulator=$emulatorId")
            return null
        }
        return SigilRoute(
            layout = layout,
            root = root,
            emulatorPackage = null,
            profile = null,
            options = options,
            libretro = true,
            builtin = !retroArch
        )
    }

    private suspend fun builtinRoot(file: VersionFile, layout: String, options: Map<String, String>): String {
        val sharedVmus = layout == FLYCAST_LAYOUT &&
            options[FLYCAST_PER_CONTENT_VMUS]?.let { it !in FLYCAST_PER_GAME_VALUES } == true
        return when {
            sharedVmus -> File(AppPaths.libretroSystemDir(context.filesDir), FLYCAST_SHARED_DIR).absolutePath
            layout == PCSX2_LAYOUT -> pcsx2MemcardRoot(AppPaths.libretroSystemDir(context.filesDir))
            else -> withUserDir(builtinSaveBase.forVersion(file), layout)
        }
    }

    private suspend fun retroArchRoot(game: GameEntity, emulatorId: String, core: String, layout: String): String? {
        val dirs = retroArchPathResolver.resolveSaveDirectories(
            RetroArchPathResolver.Request(emulatorId = emulatorId, coreName = core, romPath = game.localPath)
        ).map { withUserDir(it, layout) }
        return dirs.firstOrNull { fal.isDirectory(it) } ?: dirs.firstOrNull()
    }

    private fun withUserDir(saveDir: String, layout: String): String =
        libretroUserDir(layout)?.let { File(saveDir, it).absolutePath } ?: saveDir

    private suspend fun optionsFor(
        layout: String,
        game: GameEntity,
        configEmulatorId: String,
        root: String,
        emulatorPackage: String?
    ): Map<String, String> {
        if (layout != PCSX2_STANDALONE_LAYOUT) return emptyMap()
        val chosen = emulatorConfigDao.getSelectedMemcardForGame(game.id)
            ?: emulatorSaveConfigRepository.selectedMemcardPath(configEmulatorId)
        val name = chosen?.trimEnd('/')?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: slot1CardOf(root, game, emulatorPackage)
            ?: return emptyMap()
        return mapOf(PCSX2_SLOT1_OPTION to name)
    }

    private suspend fun slot1CardOf(root: String, game: GameEntity, emulatorPackage: String?): String? {
        val privateText = emulatorSaveConfigRepository.privateCardSettings(emulatorPackage)
        val settings = Pcsx2DataFolder.read(root, fal, game.saveId ?: game.titleId, privateText)
        return settings?.slot1Card
            ?: Pcsx2CardsOnDisk.list(Pcsx2DataFolder.cardsDir(root, settings), fal).withoutAsking?.name
    }

    private suspend fun slot1CardFor(version: SaveVersion, emulatorId: String?): String? {
        val file = versionFiles.resolve(version) ?: return null
        val route = resolveRoute(file, emulatorId, allowGeneric = false)?.takeIf { it.layout == PCSX2_STANDALONE_LAYOUT }
        return route?.let { it.options[PCSX2_SLOT1_OPTION] ?: PCSX2_DEFAULT_CARD }
    }

    /**
     * Whether [version]'s PS2 saves are now read from another memory card than the one last in
     * step, so a difference there is no progress since then.
     */
    suspend fun isOnAnotherCard(version: SaveVersion, emulatorId: String?): Boolean = withContext(Dispatchers.IO) {
        val card = slot1CardFor(version, emulatorId) ?: return@withContext false
        card != (cardsInStep.of(version) ?: PCSX2_DEFAULT_CARD)
    }

    /**
     * Notes that [version]'s save on the memory card in use now is the one last in step.
     */
    suspend fun rememberCard(version: SaveVersion, emulatorId: String?): Unit = withContext(Dispatchers.IO) {
        slot1CardFor(version, emulatorId)?.let { cardsInStep.remember(version, it) }
    }

    private fun accessPaths(route: SigilRoute): Array<String> = saveLocator.accessPaths(route).toTypedArray()

    private fun openRoot(route: SigilRoute): SigilCollect? {
        val missing = missingRoot(fal, route.root)
        if (missing == SigilCollect.Absent) return missing
        val paths = accessPaths(route)
        if (!fal.prepareSaveAccess(*paths)) return SigilCollect.Unreadable(SAVE_ACCESS_NOT_PREPARED)
        if (missing == null || paths.any(fal::isDirectory)) return null
        return missingRoot(fal, route.root)
    }

    private suspend fun withSaveId(route: SigilRoute, file: VersionFile): VersionFile {
        if (!file.isMain) return file
        val isIncomplete = lacksSaveId(route, file.game) || hasShortSaveId(route, file.game)
        return if (isIncomplete) file.copy(game = titleIdReader.withSaveId(file.game)) else file
    }

    private fun hasShortSaveId(route: SigilRoute, game: GameEntity): Boolean =
        keyedBySaveId(route.layout, game.platformSlug) && TitleIdReader.lacksCategory(game.platformSlug, saveIdOf(game))

    private fun lacksSaveId(route: SigilRoute, game: GameEntity): Boolean =
        keyedBySaveId(route.layout, game.platformSlug) && saveIdOf(game).isBlank()

    private fun profileFor(layout: String, pkg: String?, found: EmulatorSaveRoot): String? {
        if (layout !in PROFILE_FROM_EMULATOR_LAYOUTS || pkg == null) return null
        val nand = SwitchProfileParser.NAND_DIR
        val routed = when (found.renamedAnchor) {
            null -> "${found.path}/$nand"
            nand -> found.path
            else -> null
        }
        val folders = listOfNotNull(routed, found.packagedRoot?.let { "$it/$nand" }).distinct()
        return folders.firstNotNullOfOrNull { folder ->
            runCatching { switchProfileParser.parseActiveProfileInNand(pkg, folder) }.getOrNull()
        }
    }

    /**
     * The version's unit as it is on disk now. [claimNewSaves] is for a caller that runs while or
     * right after this version played: shared-volume saves no game owned that were not there at the
     * previous collect are given to it. On the first collect of a volume nothing is claimed.
     */
    suspend fun collect(
        version: SaveVersion,
        emulatorId: String? = null,
        claimNewSaves: Boolean = false
    ): SigilCollect = withContext(Dispatchers.IO) {
        collectRouted(version, emulatorId, claimNewSaves, keepUnit = true)
    }

    /**
     * [collect] reading the saves for their hashes and size, with no unit kept: a [SigilCollect.Found]
     * of null bytes. No save file is held whole in memory, whatever its size.
     */
    suspend fun collectHashes(
        version: SaveVersion,
        emulatorId: String? = null,
        claimNewSaves: Boolean = false
    ): SigilCollect = withContext(Dispatchers.IO) {
        collectRouted(version, emulatorId, claimNewSaves, keepUnit = false)
    }

    private suspend fun collectRouted(
        version: SaveVersion,
        emulatorId: String?,
        claimNewSaves: Boolean,
        keepUnit: Boolean
    ): SigilCollect {
        val route = route(version, emulatorId) ?: return SigilCollect.NotRouted
        val file = versionFiles.resolve(version) ?: return SigilCollect.NotRouted
        return collect(route, file, claimNewSaves, keepUnit)
    }

    private suspend fun collect(
        route: SigilRoute,
        stored: VersionFile,
        claimNewSaves: Boolean,
        keepUnit: Boolean
    ): SigilCollect {
        openRoot(route)?.let { return it }
        val file = withSaveId(route, stored)
        val game = file.game
        if (lacksSaveId(route, game)) return SigilCollect.Unreadable(NO_SAVE_ID, missingSaveId = true)
        val ids = titleIdCandidates(file)
        val stateKey = stateKey(route, game)
        val anchor = loadState(stateKey)
        val sigilGame = identity(route, game, ids)
        var kept: SaveBytes? = null
        return try {
            fun run(claimed: List<String>): Collected =
                collectOnce(route, sigilGame, contentName(route, game), ids, committedState(anchor), claimed, keepUnit)
            val first = run(emptyList()).also { kept = it.bytes }
            val fresh = if (claimNewSaves) newlyUnowned(anchor?.unowned, first.result.unowned) else emptyList()
            val chosen = if (fresh.isEmpty()) {
                first
            } else {
                first.bytes?.release()
                kept = null
                run(fresh).also { kept = it.bytes }
            }
            val result = chosen.result
            if (fresh.isNotEmpty()) {
                Logger.info(TAG, "[SaveSync] SIGIL | claimed ${fresh.size} new shared-volume saves for game ${game.id} | $fresh")
            }
            if (result.restoreAgain) {
                Logger.warn(TAG, "[SaveSync] SIGIL | the emulator overwrote the last restore for game ${game.id}")
            }
            val collected = row(stateKey, chosen.state, result.unowned)
            sigilSyncStateDao.upsert(collectRow(anchor, collected, claimed = fresh.isNotEmpty()))
            val bytes = chosen.bytes
            val size = bytes?.size ?: result.unitSize
            kept = null
            if (size <= 0L) {
                bytes?.release()
                SigilCollect.Absent
            } else {
                SigilCollect.Found(
                    bytes, size, result.artifact, result.contentHash, result.identityHash, unitShape(result.shape),
                    root = route.root,
                    pending = SigilPendingState(collected)
                )
            }
        } catch (e: SigilException) {
            when {
                e.code == SigilException.OOM -> tooLarge(game)
                e.code == SigilException.NOT_FOUND -> SigilCollect.Absent
                e.code == SigilException.UNSUPPORTED_FORMAT && route.layout in PACKED_LAYOUTS -> {
                    Logger.info(TAG, "[SaveSync] SIGIL | game ${game.id}: ${route.layout} can't convert this game's save, not syncing it")
                    SigilCollect.Absent
                }
                else -> SigilCollect.Unreadable(
                    describe(e),
                    damagedFile = e.problem.takeIf { e.code == SigilException.DAMAGED && it.isNotEmpty() }
                )
            }
        } finally {
            kept?.release()
        }
    }

    private fun collectOnce(
        route: SigilRoute,
        game: SigilResult,
        contentPath: String,
        ids: List<String>,
        state: ByteArray?,
        claimed: List<String>,
        keepUnit: Boolean
    ): Collected = BorrowedSaves.collect { borrowed ->
        if (borrowed.isNotEmpty()) {
            Logger.info(TAG, "[SaveSync] SIGIL | the card holds no save of the game's own id, taking those of $borrowed as its saves")
        }
        collectUnder(ids + borrowed, route, game, contentPath, state.takeIf { borrowed.isEmpty() }, claimed, keepUnit)
    }

    private fun collectUnder(
        ids: List<String>,
        route: SigilRoute,
        game: SigilResult,
        contentPath: String,
        state: ByteArray?,
        claimed: List<String>,
        keepUnit: Boolean
    ): Collected {
        val pieces = route.accessThrough(fileAccess)
        fun toFile(into: File?): SigilSyncResult = Sigil.collectTo(
            into, game, route.layout, contentPath, route.sigilRoot,
            options = route.options, gameIds = ids, state = state,
            claimed = claimed, profile = route.profile, fileAccess = pieces
        )
        if (!keepUnit) return Collected(toFile(null), null)
        val budget = ReadBudgetFileAccess(pieces, ReadBudgetFileAccess.IN_MEMORY_UNIT_BYTES)
        try {
            val result = Sigil.collect(
                game, route.layout, contentPath, route.sigilRoot,
                options = route.options, gameIds = ids, state = state,
                claimed = claimed, profile = route.profile, fileAccess = budget
            )
            return Collected(result, result.data?.takeIf { it.isNotEmpty() }?.let { SaveBytes.InMemory(it) })
        } catch (e: SigilException) {
            if (!budget.exceeded) throw e
        }
        val unitFile = File(unitDir(), "unit_${System.nanoTime()}")
        val result = toFile(unitFile)
        Logger.info(TAG, "[SaveSync] SIGIL | ${route.layout} unit of ${result.unitSize} bytes collected to a file")
        return Collected(result, SaveBytes.Temporary(unitFile))
    }

    private fun unitDir(): File = File(context.cacheDir, UNIT_DIR).apply {
        mkdirs()
        val stale = System.currentTimeMillis() - STALE_UNIT_MS
        listFiles()?.filter { it.lastModified() < stale }?.forEach { it.delete() }
    }

    /**
     * Places [unitFile], whatever form it was uploaded in, on every server. [trackedPath] is where
     * sync looks for this save; an unanchored placement whose root doesn't hold it is NotRouted.
     * NotRouted leaves the save to the caller's own writers.
     */
    suspend fun restore(
        version: SaveVersion,
        unitFile: File,
        emulatorId: String? = null,
        unitName: String?,
        trackedPath: String? = null
    ): SigilRestore = withContext(Dispatchers.IO) {
        val target = restoreTarget(version, emulatorId) ?: return@withContext SigilRestore.NotRouted
        val unit = SaveBytes.Stored(unitFile)
        if (target.anchored) return@withContext restoreInto(target.route, version, unit, unitName)
        if (trackedPath != null && !isUnder(target.route.root, trackedPath)) {
            Logger.info(TAG, "[SaveSync] SIGIL | game ${version.gameId}: the save is kept at $trackedPath, outside ${target.route.root}, not placing it under ${target.route.layout}")
            return@withContext SigilRestore.NotRouted
        }
        val file = versionFiles.resolve(version)?.let { withSaveId(target.route, it) }
        if (file == null || lacksSaveId(target.route, file.game)) return@withContext SigilRestore.NotRouted
        val placed = place(target.route, version, unit, anchor = false, unitName = unitName)
        if (placed !is SigilRestore.Refused) return@withContext placed
        if (sharesRawCards(file.game.platformSlug) && !isZip(unitFile)) return@withContext placed
        Logger.warn(TAG, "[SaveSync] SIGIL | game ${version.gameId}: ${target.route.layout} refused the save in its own form, placing it as it came | ${placed.reason}")
        SigilRestore.NotRouted
    }

    /**
     * Where a restore of [version]'s save for [emulatorId] is placed: under [route], anchored, or
     * under the game's own layout, unanchored, when nothing routes its uploads through Sigil.
     */
    suspend fun restoreTarget(version: SaveVersion, emulatorId: String?): SigilRestoreTarget? = withContext(Dispatchers.IO) {
        val file = versionFiles.resolve(version) ?: return@withContext null
        routeOf(file, emulatorId)?.let { return@withContext SigilRestoreTarget(it, anchored = true) }
        resolveRoute(file, emulatorId, allowGeneric = false)?.let { SigilRestoreTarget(it, anchored = false) }
    }

    /**
     * Rewrites [saveFile] into the form [emulatorId] reads through the game's own layout, on any
     * server and storing no sync state. NotRouted for a platform [needsFormRepair] never flags or a
     * [saveFile] that layout does not place.
     */
    suspend fun repairForm(version: SaveVersion, emulatorId: String?, saveFile: File): SigilRestore = withContext(Dispatchers.IO) {
        val file = versionFiles.resolve(version) ?: return@withContext SigilRestore.NotRouted
        if (PlatformDefinitions.getCanonicalSlug(file.game.platformSlug) !in FORM_REPAIR_PLATFORMS) {
            return@withContext SigilRestore.NotRouted
        }
        val route = resolveRoute(file, emulatorId, allowGeneric = false) ?: return@withContext SigilRestore.NotRouted
        if (!placesFile(route, file.game, saveFile)) return@withContext SigilRestore.NotRouted
        place(route, version, SaveBytes.Stored(saveFile), anchor = false, unitName = saveFile.name)
    }

    private fun placesFile(route: SigilRoute, game: GameEntity, file: File): Boolean =
        File(route.root).absoluteFile == file.absoluteFile.parentFile &&
            file.nameWithoutExtension == File(contentName(route, game)).nameWithoutExtension

    /**
     * Restores [unit] under [route], overwriting what is there, and stores the sync state the
     * restore produced for that root. Only this game's entries of a shared container change.
     */
    suspend fun restoreInto(route: SigilRoute, version: SaveVersion, unit: SaveBytes, unitName: String?): SigilRestore =
        place(route, version, unit, anchor = true, unitName = unitName)

    private suspend fun place(
        route: SigilRoute,
        version: SaveVersion,
        unit: SaveBytes,
        anchor: Boolean,
        unitName: String?
    ): SigilRestore =
        withContext(Dispatchers.IO) {
            val file = versionFiles.resolve(version)?.let { withSaveId(route, it) }
                ?: return@withContext SigilRestore.NotRouted
            RestoreGuard(context).blocker(route.layout, route.emulatorPackage)
                ?.let { return@withContext SigilRestore.Refused(it) }
            if (!fal.prepareSaveAccess(*accessPaths(route))) {
                return@withContext SigilRestore.Refused(SAVE_ACCESS_NOT_PREPARED)
            }
            try {
                restore(route, file, unit, anchor, unitName)
            } catch (e: SigilException) {
                SigilRestore.Refused(describe(e), e.code)
            }
        }

    suspend fun probe(route: SigilRoute, version: SaveVersion): SigilProbe = withContext(Dispatchers.IO) {
        val stored = versionFiles.resolve(version) ?: return@withContext SigilProbe.Absent
        when (val missing = openRoot(route)) {
            SigilCollect.Absent -> return@withContext SigilProbe.Absent
            is SigilCollect.Unreadable -> return@withContext SigilProbe.Unreadable(missing.reason)
            else -> Unit
        }
        val file = withSaveId(route, stored)
        val game = file.game
        if (lacksSaveId(route, game)) return@withContext SigilProbe.Unreadable(NO_SAVE_ID)
        val ids = titleIdCandidates(file)
        val anchor = committedState(loadState(stateKey(route, game)))
        try {
            val collected = collectOnce(route, identity(route, game, ids), contentName(route, game), ids, anchor, emptyList(), keepUnit = false)
            val result = collected.result
            if (result.unitSize <= 0L) {
                SigilProbe.Absent
            } else {
                SigilProbe.Found(
                    SigilCollect.Found(
                        null, result.unitSize, result.artifact, result.contentHash, result.identityHash,
                        unitShape(result.shape),
                        root = route.root
                    ),
                    anchored = anchor != null && !collected.isBorrowed,
                    changed = result.changed
                )
            }
        } catch (e: SigilException) {
            when {
                e.code == SigilException.OOM -> SigilProbe.Unreadable(tooLarge(game).reason)
                e.code == SigilException.NOT_FOUND -> SigilProbe.Absent
                e.code == SigilException.UNSUPPORTED_FORMAT -> SigilProbe.Unsupported(describe(e))
                else -> SigilProbe.Unreadable(describe(e))
            }
        }
    }

    /**
     * Turns a save the emulator of [route] wrote, given as [files] by root-relative path, into its
     * Sigil unit. The files are laid out under a scratch root, PCSX2 save folders on a folder card
     * collected under the standalone PS2 layout for either PS2 route, and any save at the save root
     * itself or under one of the layout's subfolders, and collected there with no sync state;
     * nothing is stored and the scratch root is deleted.
     */
    suspend fun convertNative(route: SigilRoute, version: SaveVersion, files: Map<String, ByteArray>): SigilCollect =
        withContext(Dispatchers.IO) {
            val file = versionFiles.resolve(version)?.let { withSaveId(route, it) }
                ?: return@withContext SigilCollect.NotRouted
            val game = file.game
            if (files.isEmpty()) return@withContext SigilCollect.Absent
            val ids = titleIdCandidates(file)
            val sigilGame = identity(route, game, ids)
            var refusal: String? = null
            val content = contentName(route, game, files.keys)
            val arrangements = nativeArrangements(route.layout, Sigil.layoutSubdirs(route.layout), route.options, files, content)
            for (arrangement in arrangements) {
                val scratch = File(context.cacheDir, "sigil_convert_${System.nanoTime()}")
                try {
                    if (!layOut(scratch, arrangement.files)) return@withContext SigilCollect.Unreadable("a save file name leaves the save root")
                    fun collectAs(accepted: List<String>) = Sigil.collect(
                        game = sigilGame,
                        core = arrangement.layout,
                        contentPath = content,
                        saveRoot = scratch.absolutePath,
                        options = arrangement.options,
                        gameIds = accepted,
                        state = null,
                        profile = route.profile,
                        fileAccess = PosixFileAccess
                    )
                    val result = BorrowedSaves.collect { Collected(collectAs(ids + it), bytes = null) }.result
                    val data = result.data
                    if (data != null && data.isNotEmpty()) {
                        return@withContext SigilCollect.Found(
                            SaveBytes.InMemory(data), data.size.toLong(), result.artifact, result.contentHash,
                            result.identityHash, unitShape(result.shape)
                        )
                    }
                } catch (e: SigilException) {
                    if (e.code != SigilException.NOT_FOUND) refusal = describe(e)
                } finally {
                    scratch.deleteRecursively()
                }
            }
            refusal?.let { SigilCollect.Unreadable(it) } ?: SigilCollect.Absent
        }

    private fun layOut(scratch: File, files: Map<String, ByteArray>): Boolean {
        val base = scratch.canonicalFile
        for ((path, bytes) in files) {
            val target = File(base, path).canonicalFile
            if (!target.path.startsWith(base.path + File.separator)) return false
            target.parentFile?.mkdirs()
            target.writeBytes(bytes)
        }
        return true
    }

    private suspend fun restore(
        route: SigilRoute,
        file: VersionFile,
        unit: SaveBytes,
        anchor: Boolean,
        unitName: String?
    ): SigilRestore {
        val game = file.game
        val ids = titleIdCandidates(file)
        val stateKey = stateKey(route, game)
        val sigilGame = identity(route, game, ids)
        val state = committedState(loadState(stateKey))
        val contentPath = contentName(route, game)
        val wholeFiles = route.accessThrough(fileAccess.whole)
        fun fromBytes(bytes: ByteArray, files: SigilFileAccess) = Sigil.restore(
            unit = bytes, game = sigilGame, core = route.layout, contentPath = contentPath,
            saveRoot = route.sigilRoot, options = route.options, gameIds = ids, state = state,
            overwriteLocal = true, profile = route.profile, fileAccess = files, unitName = unitName
        )
        fun fromFile(file: File, files: SigilFileAccess) = Sigil.restoreFrom(
            unitFile = file, game = sigilGame, core = route.layout, contentPath = contentPath,
            saveRoot = route.sigilRoot, options = route.options, gameIds = ids, state = state,
            overwriteLocal = true, profile = route.profile, fileAccess = files, unitName = unitName
        )
        val small = unit.size < ReadBudgetFileAccess.IN_MEMORY_UNIT_BYTES
        if (unit is SaveBytes.Stored && !small && unit.length != unit.file.length()) {
            return SigilRestore.Refused("${unit.file.name} holds more than the save, and the save is too large to read apart")
        }
        fun restoreThrough(trial: TrialFileAccess?): SigilSyncResult {
            val file = when (unit) {
                is SaveBytes.InMemory -> return fromBytes(unit.data, trial ?: wholeFiles)
                is SaveBytes.Temporary -> unit.file
                is SaveBytes.Stored -> unit.file
            }
            if (!small) return fromFile(file, trial ?: route.accessThrough(fileAccess))
            val length = if (unit is SaveBytes.Stored) unit.length else file.length()
            return fromBytes(readPrefix(file, length), trial ?: wholeFiles)
        }
        if (PlatformDefinitions.getCanonicalSlug(game.platformSlug) in MEMORY_CARD_PLATFORMS) {
            val trial = TrialFileAccess(wholeFiles)
            val isLost = BorrowedSaves.isLostAfter(restoreThrough(trial)) {
                Sigil.collectTo(
                    null, sigilGame, route.layout, contentPath, route.sigilRoot,
                    options = route.options, gameIds = ids, profile = route.profile, fileAccess = trial
                )
            }
            if (isLost) return SigilRestore.Refused(UNFINDABLE_ID, SigilException.NOT_FOUND)
        }
        val result = restoreThrough(trial = null)
        if (!fal.commitSaveAccess(*accessPaths(route))) {
            return SigilRestore.Refused("the restored files did not reach ${route.root}")
        }
        if (anchor) sigilSyncStateDao.upsert(row(stateKey, result.state, result.unowned))
        return SigilRestore.Restored(result.hardcoreMarker, result.identityHash)
    }

    /**
     * Whether [path] is the save root of [version] for [emulatorId], with no shared-volume save in
     * it that the last collect could match to no game. Such a save can be this version's.
     */
    suspend fun isRootWithoutUnclaimedSaves(version: SaveVersion, emulatorId: String?, path: String): Boolean =
        withContext(Dispatchers.IO) {
            val file = versionFiles.resolve(version) ?: return@withContext false
            val route = routeOf(file, emulatorId) ?: return@withContext false
            holdsNoUnclaimedSaves(route, path, loadState(stateKey(route, file.game))?.unowned)
        }

    /**
     * Stores the Sigil sync state a collect produced. Called once the collected unit reached RomM,
     * either pushed or found already there.
     */
    suspend fun commit(pending: SigilPendingState): Unit = withContext(Dispatchers.IO) {
        val key = pending.row
        val stored = sigilSyncStateDao.get(key.ownerUserId, key.platformSlug, key.layout, key.root)
        sigilSyncStateDao.upsert(commitRow(stored, pending.row, System.currentTimeMillis()))
    }

    private data class StateKey(val ownerUserId: Long, val platformSlug: String, val layout: String, val root: String)

    private suspend fun stateKey(route: SigilRoute, game: GameEntity): StateKey =
        StateKey(
            ownerUserId = syncPreferencesRepository.getRommUserId() ?: SigilSyncStateEntity.NO_OWNER,
            platformSlug = Sigil.platformSlug(sigilPlatformSlug(game.platformSlug)),
            layout = route.layout,
            root = route.root
        )

    private suspend fun loadState(key: StateKey): SigilSyncStateEntity? =
        sigilSyncStateDao.get(key.ownerUserId, key.platformSlug, key.layout, key.root)

    private fun row(key: StateKey, state: ByteArray, unowned: List<String>): SigilSyncStateEntity =
        SigilSyncStateEntity(
            ownerUserId = key.ownerUserId,
            platformSlug = key.platformSlug,
            layout = key.layout,
            root = key.root,
            state = state,
            unowned = unowned.joinToString("\n"),
            updatedAt = System.currentTimeMillis()
        )

    private suspend fun titleIdCandidates(file: VersionFile): List<String> {
        val game = file.game
        val guessesTitleId = file.isMain && game.titleId.isNullOrBlank() &&
            PlatformDefinitions.getCanonicalSlug(game.platformSlug) == "switch"
        return if (guessesTitleId) titleDbRepository.getCachedCandidates(game.id) else emptyList()
    }

    private suspend fun identity(route: SigilRoute, game: GameEntity, candidates: List<String>): SigilResult {
        val identity = SigilResult.persisted(
            sigilPlatformSlug(game.platformSlug),
            game.titleId?.takeIf { it.isNotBlank() } ?: candidates.firstOrNull().orEmpty(),
            saveIdOf(game),
            cartFeatureScanner.featuresFor(game)
        )
        if (route.layout != PIZZABOY_SC_LAYOUT) return identity
        return genesisSaveMemory.addTo(identity, game.localPath?.let(::File))
    }

    private fun contentName(route: SigilRoute, game: GameEntity, present: Collection<String>? = null): String {
        val rom = game.localPath?.let(::File) ?: return game.title
        if (route.builtin) {
            return ArchiveRomNaming.contentName(rom, game.platformSlug, EmulatorRegistry.BUILTIN_ID, game.isMultiDisc)
        }
        val emulatorId = route.emulatorPackage?.let(emulatorResolver::resolveEmulatorId)
        if (emulatorId != PokeDaisySaveNames.EMULATOR_ID) return rom.name
        val names = present ?: runCatching { route.accessThrough(fileAccess.whole).list(route.sigilRoot, "") }.getOrNull()
            .orEmpty().filterNot { it.isDirectory }.map { it.name }
        return "${PokeDaisySaveNames.stemFor(rom, names)}.${rom.extension}"
    }

    private fun describe(e: SigilException): String =
        listOf(e.message, e.problem.takeIf { it.isNotEmpty() }).filterNotNull().joinToString(": ")

    private fun readPrefix(file: File, length: Long): ByteArray =
        if (length == file.length()) {
            file.readBytes()
        } else {
            java.io.RandomAccessFile(file, "r").use { input -> ByteArray(length.toInt()).also { input.readFully(it) } }
        }

    private fun tooLarge(game: GameEntity): SigilCollect.Unreadable {
        Logger.warn(TAG, "[SaveSync] SIGIL | game ${game.id} | Sigil ran out of memory collecting the save")
        return SigilCollect.Unreadable(TOO_LARGE)
    }

    override suspend fun prepareForUpload(localPath: String, context: SaveContext): PreparedSave? {
        val collected = collect(context.version, context.emulatorId) as? SigilCollect.Found ?: return null
        val bytes = collected.bytes ?: return null
        val dir = File(this.context.cacheDir, "sigil_upload_${System.nanoTime()}").apply { mkdirs() }
        val file = File(dir, collected.artifact)
        if (!bytes.moveTo(file)) {
            bytes.release()
            dir.deleteRecursively()
            return null
        }
        return PreparedSave(file, isTemporary = true, originalPaths = listOf(localPath), sigilState = collected.pending)
    }

    /**
     * The version's own save files under its route, never a container other games share and never
     * the root itself. Empty when it owns nothing there or Sigil cannot list the root.
     */
    override suspend fun sourcePathsFor(localPath: String, context: SaveContext): List<String> =
        withContext(Dispatchers.IO) {
            val file = versionFiles.resolve(context.version) ?: return@withContext emptyList()
            val route = routeOf(file, context.emulatorId) ?: return@withContext emptyList()
            val location = locate(route, file) ?: return@withContext emptyList()
            location.own.map { route.fileFor(it).path }
        }

    override suspend fun extractDownload(tempFile: File, context: SaveContext): ExtractResult =
        when (val restored = restore(context.version, tempFile, context.emulatorId, context.unitName)) {
            is SigilRestore.Restored -> ExtractResult(true, route(context.version, context.emulatorId)?.root)
            is SigilRestore.Refused -> ExtractResult(false, null, restored.reason)
            SigilRestore.NotRouted -> ExtractResult(false, null, "no Sigil layout for ${context.emulatorId}")
        }
}
