package com.nendo.argosy.data.emulator.savepath

import com.nendo.argosy.data.storage.FileAccessLayer
import java.io.File

/**
 * What a PCSX2-family emulator's `PCSX2-Android.ini` says about its cards. [memoryCardsFolder]
 * is `[Folders] MemoryCards` as written, relative to the data folder unless absolute.
 * [slot1Card] is `[MemoryCards] Slot1_Filename`, null when slot 1 is disabled or names nothing.
 */
data class Pcsx2Settings(val memoryCardsFolder: String?, val slot1Card: String?)

/**
 * Where a PCSX2-family emulator's cards are: [cardsDir] is searched for them, and [activeCard]
 * is the path of the card slot 1 uses, null when the emulator names none.
 */
data class Pcsx2CardBase(val cardsDir: String, val activeCard: String?)

/**
 * The data folder a standalone PCSX2-family emulator runs from, told apart from stale copies by
 * the `PCSX2-Android.ini` it keeps there, in `inis/` or at the top.
 */
object Pcsx2DataFolder {
    const val INI_NAME = "PCSX2-Android.ini"
    private val INI_DIRS = listOf("inis/", "")
    private const val DEFAULT_CARDS_FOLDER = "memcards"
    private const val FOLDERS_SECTION = "Folders"
    private const val CARDS_SECTION = "MemoryCards"
    private const val CARDS_FOLDER_KEY = "MemoryCards"
    private const val SLOT1_ENABLE_KEY = "Slot1_Enable"
    private const val SLOT1_FILENAME_KEY = "Slot1_Filename"
    private const val FILE_CARD_SUFFIX = ".ps2"
    private const val GAME_SETTINGS_DIR = "gamesettings"
    private const val INI_SUFFIX = ".ini"
    private const val AETHERSX2_PACKAGE_PREFIX = "xyz.aethersx2."
    private val DISABLED_VALUES = setOf("false", "0", "no", "off")
    private val REGION_PREFIX = Regex("^B[AEI](?=[A-Z]{4})")
    private val NOT_ALPHANUMERIC = Regex("[^A-Z0-9]")

    /**
     * The settings [text] holds, with the `[MemoryCards]` entries of a game's own ini [gameText]
     * laid over them key by key, as the emulator layers a game's settings over its global ones.
     */
    fun parse(text: String, gameText: String? = null): Pcsx2Settings {
        val folders = IniSections.entries(text, FOLDERS_SECTION)
        val cards = IniSections.entries(text, CARDS_SECTION) +
            gameText?.let { IniSections.entries(it, CARDS_SECTION) }.orEmpty()
        val slot1Disabled = cards[SLOT1_ENABLE_KEY]?.trim()?.lowercase()?.let { it in DISABLED_VALUES } == true
        val slot1 = cards[SLOT1_FILENAME_KEY]?.trim()?.takeIf { !slot1Disabled && it.isNotEmpty() }
        val cardsFolder = folders[CARDS_FOLDER_KEY]?.trim()?.takeIf { it.isNotEmpty() }
        return Pcsx2Settings(cardsFolder, slot1)
    }

    /**
     * The settings of the data folder [dataRoot]: its `PCSX2-Android.ini`, else [privateText], the
     * settings the emulator keeps outside it as [cardSettingsOf] gives them. With a [serial], the
     * game's own `gamesettings/<serial>_<CRC>.ini` is laid over them; the newest such file wins
     * when the game has several discs. Null when none of them can be read.
     */
    fun read(dataRoot: String, fal: FileAccessLayer, serial: String? = null, privateText: String? = null): Pcsx2Settings? {
        val text = iniPath(dataRoot, fal)?.let { readText(it, fal) } ?: privateText?.takeIf { it.isNotBlank() }
        val gameText = serial?.let { gameIniPath(dataRoot, it, fal) }?.let { readText(it, fal) }
        if (text == null && gameText == null) return null
        return parse(text.orEmpty(), gameText)
    }

    /**
     * Whether [packageName] is an AetherSX2 or NetherSX2 build, which keeps its settings in its
     * private preferences and writes no `PCSX2-Android.ini`.
     */
    fun keepsPrivateSettings(packageName: String): Boolean = packageName.startsWith(AETHERSX2_PACKAGE_PREFIX)

    /**
     * The card settings in AetherSX2's preferences file [prefsXml], as ini text [parse] reads.
     */
    fun cardSettingsOf(prefsXml: String): String? {
        val prefs = SharedPrefsXml.parse(prefsXml)
        val lines = listOf(SLOT1_ENABLE_KEY, SLOT1_FILENAME_KEY)
            .mapNotNull { key -> prefs["$CARDS_SECTION/$key"]?.let { "$key = $it" } }
        return lines.takeIf { it.isNotEmpty() }?.joinToString("\n", prefix = "[$CARDS_SECTION]\n")
    }

    /**
     * The serial [id] reduces to for matching a game's ini: upper case, letters and digits only,
     * and without the region prefix a memory card save folder carries (`BASLUS-20675` is
     * `SLUS20675`).
     */
    fun serialKey(id: String): String =
        id.uppercase().replace(NOT_ALPHANUMERIC, "").replace(REGION_PREFIX, "")

    /**
     * The cards folder of the data folder [dataRoot]: the ini's `MemoryCards` folder, `memcards`
     * when [settings] names none.
     */
    fun cardsDir(dataRoot: String, settings: Pcsx2Settings?): String {
        val folder = settings?.memoryCardsFolder?.trimEnd('/') ?: DEFAULT_CARDS_FOLDER
        return if (folder.startsWith("/")) folder else "${dataRoot.trimEnd('/')}/$folder"
    }

    fun cardBase(dataRoot: String, settings: Pcsx2Settings?): Pcsx2CardBase {
        val cards = cardsDir(dataRoot, settings)
        return Pcsx2CardBase(cards, settings?.slot1Card?.let { "$cards/$it" })
    }

    /**
     * Whether a card that is not on disk yet is a folder card by its name: anything not ending
     * `.ps2`, which names a file card.
     */
    fun isFolderCardName(name: String): Boolean = !name.endsWith(FILE_CARD_SUFFIX, ignoreCase = true)

    /**
     * [paths] followed by each one placed on every other storage volume in [volumes], for a path
     * that lies on one of them.
     */
    fun acrossVolumes(paths: List<String>, volumes: List<String>): List<String> {
        val roots = volumes.map { it.trimEnd('/') }.filter { it.isNotEmpty() }
        return paths.flatMap { path ->
            val volume = roots.firstOrNull { path.startsWith("$it/") } ?: return@flatMap listOf(path)
            val relative = path.removePrefix(volume)
            listOf(path) + roots.map { it + relative }
        }.distinct()
    }

    /**
     * The cards folder among [candidates] whose data folder, its parent, holds a
     * `PCSX2-Android.ini`, the newest ini first and candidate order on a tie. Null when none does.
     */
    fun liveCardsDir(candidates: List<String>, fal: FileAccessLayer): String? =
        candidates
            .map { it.trimEnd('/') }
            .distinct()
            .mapNotNull { cards ->
                val dataRoot = File(cards).parent ?: return@mapNotNull null
                iniPath(dataRoot, fal)?.let { cards to fal.lastModified(it) }
            }
            .maxByOrNull { it.second }
            ?.first

    private fun iniPath(dataRoot: String, fal: FileAccessLayer): String? {
        val root = dataRoot.trimEnd('/')
        return INI_DIRS.map { "$root/$it$INI_NAME" }.firstOrNull { fal.exists(it) }
    }

    private fun gameIniPath(dataRoot: String, serial: String, fal: FileAccessLayer): String? {
        val key = serialKey(serial).takeIf { it.isNotEmpty() } ?: return null
        return fal.listFilesUnion("${dataRoot.trimEnd('/')}/$GAME_SETTINGS_DIR")
            .filter { it.isFile && it.name.endsWith(INI_SUFFIX, ignoreCase = true) }
            .filter { serialKey(it.name.substringBeforeLast('_')) == key }
            .maxByOrNull { it.lastModified }
            ?.path
    }

    private fun readText(path: String, fal: FileAccessLayer): String? =
        fal.getInputStream(path)?.use { it.bufferedReader().readText() }
}
