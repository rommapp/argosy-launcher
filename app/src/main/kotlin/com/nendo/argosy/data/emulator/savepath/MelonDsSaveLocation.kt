package com.nendo.argosy.data.emulator.savepath

import org.json.JSONArray
import org.w3c.dom.Element
import java.io.File
import java.net.URLDecoder
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Where melonDS Android writes a ROM's `.sav`, read the way the emulator decides it
 * (`SharedPreferencesSettingsRepository.getSaveFileDirectory(rom)`): the folder chosen in
 * `sram_dir` when "save next to ROM" is off, else the folder of the ROM's entry in the emulator's
 * own library. A launched ROM the library does not list has no known folder, and melonDS then
 * saves into its app folder, which [saveDir] reports as null.
 */
object MelonDsSaveLocation {

    data class Prefs(val useRomDir: Boolean, val sramDir: String?)

    private const val USE_ROM_DIR = "use_rom_dir"
    private const val SRAM_DIR = "sram_dir"
    private const val TREE_MARKER = "/tree/"
    private const val DOCUMENT_MARKER = "/document/"
    private const val PRIMARY_VOLUME = "primary"
    private const val PRIMARY_ROOT = "/storage/emulated/0"

    val DEFAULT_PREFS = Prefs(useRomDir = true, sramDir = null)

    fun prefsFileName(packageName: String): String = "${packageName}_preferences.xml"

    /**
     * The save settings in a SharedPreferences [xml] file. A missing key keeps the emulator's
     * default, so an absent file reads as [DEFAULT_PREFS]; unparseable text is null.
     */
    fun parsePrefs(xml: String?): Prefs? {
        if (xml.isNullOrBlank()) return DEFAULT_PREFS
        val root = runCatching {
            DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(xml.byteInputStream()).documentElement
        }.getOrNull() ?: return null
        var useRomDir = DEFAULT_PREFS.useRomDir
        var sramDir: String? = null
        val children = root.childNodes
        for (i in 0 until children.length) {
            val element = children.item(i) as? Element ?: continue
            when (element.getAttribute("name")) {
                USE_ROM_DIR -> useRomDir = element.getAttribute("value").toBooleanStrictOrNull() ?: useRomDir
                SRAM_DIR -> sramDir = element.getElementsByTagName("string").item(0)?.textContent?.trim()
            }
        }
        return Prefs(useRomDir, sramDir?.takeIf { it.isNotEmpty() })
    }

    /**
     * The folder of the library entry melonDS matches to the launched [romFileName]: same file
     * name, then same size when [sizeOf] can measure the entry. Null when the library lists no
     * such ROM or [romDataJson] cannot be read.
     */
    fun libraryFolder(romDataJson: String?, romFileName: String, romSize: Long?, sizeOf: (String) -> Long?): String? {
        if (romDataJson.isNullOrBlank()) return null
        val entries = runCatching { JSONArray(romDataJson) }.getOrNull() ?: return null
        val candidates = (0 until entries.length())
            .mapNotNull { entries.optJSONObject(it) }
            .filter { it.optString("fileName") == romFileName }
        val match = candidates.firstOrNull { entry ->
            val path = pathOf(entry.optString("uri")) ?: return@firstOrNull false
            val size = sizeOf(path)
            size == null || romSize == null || size == romSize
        } ?: return null
        val parent = match.optString("parentTreeUri").takeIf { it.isNotEmpty() && it != "null" }
        return parent?.let { pathOf(it) }
            ?: pathOf(match.optString("uri"))?.let { File(it).parent }
    }

    /**
     * The folder melonDS saves the launched ROM into when it is not its app folder, or null when
     * it is. [libraryFolder] is the folder [MelonDsSaveLocation.libraryFolder] found.
     */
    fun saveDir(prefs: Prefs, libraryFolder: String?): String? {
        if (!prefs.useRomDir) prefs.sramDir?.let { pathOf(it) }?.let { return it }
        return libraryFolder
    }

    /**
     * The file path an external-storage document or tree URI names: the document's own path when
     * the URI carries one, else the tree's root. Null for any other URI.
     */
    fun pathOf(uri: String): String? {
        if (uri.startsWith("/")) return uri.trimEnd('/')
        val documentId = when {
            uri.contains(DOCUMENT_MARKER) -> uri.substringAfter(DOCUMENT_MARKER)
            uri.contains(TREE_MARKER) -> uri.substringAfter(TREE_MARKER)
            else -> return null
        }.substringBefore('/')
        val decoded = URLDecoder.decode(documentId, Charsets.UTF_8.name())
        val volume = decoded.substringBefore(':', missingDelimiterValue = "").ifEmpty { return null }
        val relative = decoded.substringAfter(':').trim('/')
        val root = if (volume == PRIMARY_VOLUME) PRIMARY_ROOT else "/storage/$volume"
        return if (relative.isEmpty()) root else "$root/$relative"
    }
}
