package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.ArchiveRomNaming
import com.nendo.argosy.data.emulator.BuiltinCoreResolver
import com.nendo.argosy.data.emulator.CartFeatureScanner
import com.nendo.argosy.data.emulator.ScummvmGame
import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import com.nendo.argosy.libretro.coreoptions.CoreOptionResolver
import com.nendo.argosy.util.Logger
import com.nendo.sigil.Sigil
import com.nendo.sigil.SigilResult
import com.nendo.sigil.SigilSaveMember
import com.nendo.sigil.SigilSaveUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A resolved save unit anchored at the save root it was listed from. Member paths are
 * relative to [root]; [absolute] joins them.
 */
data class ResolvedSaveUnit(
    val root: String,
    val layout: String,
    val unit: SigilSaveUnit
) {
    val members: List<SigilSaveMember> get() = unit.members
    val isMulti: Boolean get() = unit.shape == SigilSaveUnit.Shape.Multi
    val isEmpty: Boolean get() = unit.members.isEmpty()
    val primary: SigilSaveMember? get() = unit.members.firstOrNull()
    val primaryPath: String? get() = primary?.let { absolute(it) }
    val memberPaths: List<String> get() = unit.members.map { absolute(it) }

    fun absolute(member: SigilSaveMember): String = "$root/${member.path}"

    fun memberForEntry(entry: String): SigilSaveMember? = unit.members.firstOrNull { it.entry == entry }
}

/**
 * Argosy's half of Sigil's save-unit contract: the save root, the listing under it, the
 * core options in force, and the cart features already persisted on the game. Sigil does
 * the naming, membership and hashing, except for ScummVM, which has no Sigil layout: there
 * [ScummvmSaveNames] picks the members, and any number of them is a bundle.
 */
@Singleton
class SaveUnitResolver @Inject constructor(
    private val fal: FileAccessLayer,
    private val coreOptionResolver: CoreOptionResolver,
    private val cartFeatureScanner: CartFeatureScanner,
    private val builtinCoreResolver: BuiltinCoreResolver,
    private val emulatorConfigDao: EmulatorConfigDao,
    private val saveArchiver: SaveArchiver
) {
    companion object {
        private const val TAG = "SaveUnitResolver"
        private const val SUBDIR_LIST_DEPTH = 3
        private const val ROOT_ASCENT = 3
    }

    suspend fun layoutFor(game: GameEntity, emulatorId: String, coreName: String?): String? {
        if (emulatorId !in PlatformSaveHandlerRegistry.UNIT_EMULATOR_IDS) return null
        coreName?.let { return it }
        if (emulatorId in PlatformSaveHandlerRegistry.RETROARCH_EMULATOR_IDS) {
            return emulatorConfigDao.getByGameId(game.id)?.coreName
                ?: emulatorConfigDao.getDefaultForPlatform(game.platformId)?.coreName
                ?: ScummvmSaveNames.CORE_ID.takeIf { PlatformDefinitions.getCanonicalSlug(game.platformSlug) == it }
        }
        return builtinCoreResolver.resolveCoreId(game.id, game.platformId, game.platformSlug)
    }

    /**
     * The name a layout matches [game]'s saves by under [emulatorId], or null without a file.
     */
    fun contentNameOf(game: GameEntity, emulatorId: String?): String? =
        game.localPath?.let { ArchiveRomNaming.contentName(File(it), game.platformSlug, emulatorId, game.isMultiDisc) }

    suspend fun resolveForSavePath(
        savePath: String,
        game: GameEntity,
        emulatorId: String,
        coreName: String?,
        hash: Boolean
    ): ResolvedSaveUnit? {
        val layout = layoutFor(game, emulatorId, coreName) ?: return null
        val contentName = contentNameOf(game, emulatorId) ?: return null
        return resolveForMember(savePath, layout, game.platformSlug, contentName, game, hash)
    }

    suspend fun resolve(
        root: String,
        layout: String,
        platformSlug: String?,
        contentName: String,
        game: GameEntity?,
        hash: Boolean
    ): ResolvedSaveUnit? = withContext(Dispatchers.IO) {
        if (fal.exists(root) && !fal.isDirectory(root)) return@withContext null
        if (layout == ScummvmSaveNames.CORE_ID) return@withContext resolveScummvm(root, game, hash)
        val sigilLayout = SigilSaveHandler.libretroLayoutName(layout)
        val listing = if (fal.exists(root)) listRoot(root, sigilLayout) else emptyList()
        val options = optionsFor(layout, game?.id)
        val identity = persisted(platformSlug, game, game?.let { cartFeatureScanner.featuresFor(it) } ?: 0)
        val unit = runCatching {
            val located = Sigil.locateSaves(identity, sigilLayout, contentName, listing = listing, options = options)
            if (hash) Sigil.hashSaves(located, root, FalSigilFileAccess(fal)) else located
        }.getOrElse { return@withContext null }
        Logger.debug(
            TAG,
            "[SaveSync] UNIT | root=$root layout=$sigilLayout content=$contentName shape=${unit.shape} " +
                "members=${unit.members.map { it.path }} expected=${unit.expected.map { it.path }} " +
                "unkeyed=${unit.unkeyed} hash=${unit.contentHash}"
        )
        ResolvedSaveUnit(root, sigilLayout, unit)
    }

    private fun resolveScummvm(root: String, game: GameEntity?, hash: Boolean): ResolvedSaveUnit? {
        val names = scummvmNames(game) ?: return null
        if (holdsGameFiles(root, game)) {
            Logger.debug(TAG, "[SaveSync] UNIT | root=$root is the game's own folder, where ScummVM data files share the save names")
            return null
        }
        val members = fal.listFiles(root).orEmpty()
            .filter { it.isFile && names.owns(it.name) }
            .map { it.name }
            .sortedBy { it.lowercase() }
        val contentHash = if (hash && members.isNotEmpty()) {
            runCatching { saveArchiver.calculateFilesAsZipHash(members.map { "$root/$it" }) }.getOrElse { return null }
        } else {
            ""
        }
        Logger.debug(TAG, "[SaveSync] UNIT | root=$root layout=${ScummvmSaveNames.CORE_ID} members=$members hash=$contentHash")
        val unit = SigilSaveUnit(
            key = names.target,
            shapeCode = (if (members.isEmpty()) SigilSaveUnit.Shape.None else SigilSaveUnit.Shape.Multi).code,
            members = members.mapIndexed { index, name -> scummvmMember(name, primary = index == 0, present = true) },
            expected = listOf(scummvmMember(names.autosave, primary = true, present = false)),
            unkeyed = emptyList(),
            artifact = "",
            contentHash = contentHash,
            identityHash = ""
        )
        return ResolvedSaveUnit(root, ScummvmSaveNames.CORE_ID, unit)
    }

    private fun scummvmMember(name: String, primary: Boolean, present: Boolean): SigilSaveMember {
        val role = if (primary) SigilSaveMember.Role.Primary else SigilSaveMember.Role.Sidecar
        return SigilSaveMember(path = name, entry = name, roleCode = role.code, present = present)
    }

    private fun scummvmNames(game: GameEntity?): ScummvmSaveNames? =
        game?.localPath?.let { ScummvmGame.of(File(it)) }?.let(::ScummvmSaveNames)

    private fun holdsGameFiles(root: String, game: GameEntity?): Boolean {
        val rom = game?.localPath?.let(::File) ?: return false
        return File(root) == rom || File(root) == rom.parentFile
    }

    /**
     * Which file names in [layout]'s save folder are [game]'s own, for a core that names them
     * after something other than the ROM. Null when the ROM name decides.
     */
    suspend fun ownedNames(layout: String, game: GameEntity?): ((String) -> Boolean)? = withContext(Dispatchers.IO) {
        if (layout != ScummvmSaveNames.CORE_ID) null else scummvmNames(game)?.let { it::owns }
    }

    /**
     * Deletes the live members a placed bundle left out, so the files on disk are the bundle's
     * and no others. Applies only where a save is any number of files. Callers keep a copy of
     * the save being replaced before they place the bundle.
     */
    suspend fun clearSuperseded(placed: Collection<String>, anchorPath: String, layout: String, game: GameEntity?) {
        if (layout != ScummvmSaveNames.CORE_ID || placed.isEmpty()) return
        val keep = placed.map { it.lowercase() }.toSet()
        withContext(Dispatchers.IO) {
            resolveScummvm(anchorPath.substringBeforeLast('/', ""), game, hash = false)
                ?.memberPaths.orEmpty()
                .filter { it.lowercase() !in keep }
                .forEach { path ->
                    val removed = fal.delete(path)
                    Logger.info(TAG, "[SaveSync] UNIT | Slot is not in the restored save | path=$path removed=$removed")
                }
        }
    }

    /**
     * Re-derives the unit a member path belongs to, walking up from the member's folder until
     * a root reproduces that path, so a caller holding only the primary path (the way every
     * sync row does) gets the whole set back. A ScummVM save resolves from its folder alone,
     * whether or not [memberPath] still exists.
     */
    suspend fun resolveForMember(
        memberPath: String,
        layout: String,
        platformSlug: String?,
        contentName: String,
        game: GameEntity?,
        hash: Boolean
    ): ResolvedSaveUnit? {
        var root = memberPath.substringBeforeLast('/', "")
        if (layout == ScummvmSaveNames.CORE_ID) {
            return root.takeIf { it.isNotEmpty() }?.let { resolve(it, layout, platformSlug, contentName, game, hash) }
        }
        repeat(ROOT_ASCENT) {
            if (root.isEmpty()) return null
            val resolved = resolve(root, layout, platformSlug, contentName, game, hash)
            if (resolved != null && resolved.memberPaths.any { it == memberPath }) return resolved
            root = root.substringBeforeLast('/', "")
        }
        return null
    }

    fun placeEntries(
        entries: List<String>,
        layout: String,
        platformSlug: String?,
        contentName: String,
        game: GameEntity?,
        options: Map<String, String>
    ): Map<String, SigilSaveMember> {
        if (layout == ScummvmSaveNames.CORE_ID) {
            val names = scummvmNames(game) ?: return emptyMap()
            return entries.filter(names::owns).associateWith { scummvmMember(it, primary = it == entries.first(), present = true) }
        }
        val sigilLayout = SigilSaveHandler.libretroLayoutName(layout)
        val subdirs = Sigil.layoutSubdirs(sigilLayout)
        val candidates = entries.flatMap { entry ->
            listOf(entry) + subdirs.map { "$it/$entry" }
        }
        val identity = persisted(platformSlug, game, game?.saveFeatures ?: 0)
        val unit = runCatching {
            Sigil.locateSaves(identity, sigilLayout, contentName, listing = candidates, options = options)
        }.getOrElse { return emptyMap() }
        return entries.mapNotNull { entry -> unit.members.firstOrNull { it.entry == entry }?.let { entry to it } }.toMap()
    }

    private fun persisted(platformSlug: String?, game: GameEntity?, features: Int): SigilResult =
        SigilResult.persisted(platformSlug ?: "", game?.titleId ?: "", game?.saveId ?: "", features)

    /**
     * Destinations for a bundle's entries under the root an anchor path sits in, or null when
     * an entry names no member of the layout, which is how a save that is itself a zip is told
     * apart from a bundle. A ScummVM save is always a bundle, so an entry that is not this
     * game's gets no destination and the extraction refuses the whole bundle.
     */
    suspend fun placeBundle(
        entries: List<String>,
        anchorPath: String,
        layout: String,
        platformSlug: String?,
        contentName: String,
        game: GameEntity?
    ): Map<String, String>? {
        if (entries.isEmpty()) return null
        if (layout == ScummvmSaveNames.CORE_ID) {
            val root = anchorPath.substringBeforeLast('/')
            if (holdsGameFiles(root, game)) return emptyMap()
            return placeEntries(entries, layout, platformSlug, contentName, game, emptyMap()).mapValues { (entry, _) -> "$root/$entry" }
        }
        val placed = placeEntries(entries, layout, platformSlug, contentName, game, optionsFor(layout, game?.id))
        if (placed.size != entries.size) return null
        val root = rootForAnchor(anchorPath, placed.values.map { it.path })
        return placed.mapValues { (_, member) -> "$root/${member.path}" }
    }

    /**
     * The absolute path the layout's primary member takes under the root an anchor path sits
     * in, present or not, so a fresh download lands under the name the core will read. An
     * anchor that is a directory is the root itself.
     */
    suspend fun expectedPrimaryPath(
        anchorPath: String,
        layout: String,
        platformSlug: String?,
        contentName: String,
        game: GameEntity?
    ): String? {
        val anchorIsRoot = withContext(Dispatchers.IO) { fal.isDirectory(anchorPath) }
        val root = if (anchorIsRoot) anchorPath.trimEnd('/') else anchorPath.substringBeforeLast('/', "")
        if (root.isEmpty()) return null
        val resolved = resolve(root, layout, platformSlug, contentName, game, hash = false)
            ?: return null
        val primary = resolved.unit.members.firstOrNull { it.role == SigilSaveMember.Role.Primary }
            ?: resolved.unit.expected.firstOrNull { it.role == SigilSaveMember.Role.Primary }
            ?: return null
        return "$root/${primary.path}"
    }

    /**
     * The absolute path of the member named [entry] in the unit whose primary member is at
     * [primaryPath], or null when [layout] names no member for that file.
     */
    suspend fun memberPathBeside(
        entry: String,
        primaryPath: String,
        layout: String,
        platformSlug: String?,
        contentName: String,
        game: GameEntity?
    ): String? {
        val primaryEntry = primaryPath.substringAfterLast('/')
        val placed = placeEntries(
            listOf(primaryEntry, entry).distinct(), layout, platformSlug, contentName, game, optionsFor(layout, game?.id)
        )
        val member = placed[entry] ?: return null
        val root = rootForAnchor(primaryPath, listOfNotNull(placed[primaryEntry]?.path))
        return "$root/${member.path}"
    }

    fun rootForAnchor(anchor: String, memberPaths: List<String>): String {
        val parent = anchor.substringBeforeLast('/')
        val suffix = memberPaths.firstOrNull { anchor.endsWith("/$it") } ?: return parent
        return anchor.removeSuffix("/$suffix")
    }

    suspend fun optionsFor(layout: String, gameId: Long?): Map<String, String> =
        coreOptionResolver.resolveVariables(layout, gameId)
            .mapNotNull { v -> v.key?.let { k -> v.value?.let { k to it } } }
            .toMap()

    private fun listRoot(root: String, layout: String): List<String> {
        val out = ArrayList<String>()
        fal.listFiles(root)?.forEach { if (it.isFile) out.add(it.name) }
        Sigil.layoutSubdirs(layout).forEach { subdir ->
            listRecursive("$root/$subdir", subdir, SUBDIR_LIST_DEPTH, out)
        }
        return out
    }

    private fun listRecursive(dir: String, relative: String, depth: Int, out: MutableList<String>) {
        if (depth == 0 || !fal.exists(dir) || !fal.isDirectory(dir)) return
        fal.listFiles(dir)?.forEach { info ->
            val rel = "$relative/${info.name}"
            if (info.isFile) out.add(rel)
            else if (info.isDirectory) listRecursive("$dir/${info.name}", rel, depth - 1, out)
        }
    }
}
