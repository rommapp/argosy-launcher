package com.nendo.argosy.data.emulator.savepath

import org.w3c.dom.Element
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The user folder a Citra-derived 3DS emulator chose through its folder picker, read from its
 * default SharedPreferences (`PermissionsHandler` in azahar-emu/azahar and Borked3DS). The value is
 * an external-storage tree URI; the emulator keeps `sdmc/Nintendo 3DS` inside that folder.
 */
object N3dsUserFolder {

    private const val SD_TREE = "sdmc/Nintendo 3DS"

    private val KEYS: Map<String, String> = mapOf(
        "azahar" to "CITRA_DIRECTORY",
        "azaharplus" to "CITRA_DIRECTORY",
        "borked3ds" to "BORKED3DS_DIRECTORY"
    )

    fun keyFor(configId: String): String? = KEYS[configId]

    fun prefsFileName(packageName: String): String = "${packageName}_preferences.xml"

    /**
     * The `Nintendo 3DS` folder under the user folder [xml] records for [key], or null when the
     * file has no such entry or it names no file path.
     */
    fun saveRoot(xml: String, key: String): String? {
        val uri = stringValue(xml, key) ?: return null
        val userDir = ExternalStorageUri.pathOf(uri) ?: return null
        return "$userDir/$SD_TREE"
    }

    private fun stringValue(xml: String, key: String): String? {
        val root = runCatching {
            DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(xml.byteInputStream()).documentElement
        }.getOrNull() ?: return null
        val strings = root.getElementsByTagName("string")
        for (i in 0 until strings.length) {
            val element = strings.item(i) as? Element ?: continue
            if (element.getAttribute("name") == key) return element.textContent?.trim()?.takeIf { it.isNotEmpty() }
        }
        return null
    }
}
