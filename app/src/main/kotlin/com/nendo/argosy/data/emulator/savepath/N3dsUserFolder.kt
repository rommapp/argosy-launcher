package com.nendo.argosy.data.emulator.savepath

/**
 * The user folder a Citra-derived 3DS emulator chose through its folder picker, read from its
 * default SharedPreferences (`PermissionsHandler` in azahar-emu/azahar and Borked3DS). The value is
 * an external-storage tree URI; the emulator keeps `sdmc/Nintendo 3DS` inside that folder.
 */
object N3dsUserFolder {

    private const val SD_TREE = "sdmc/Nintendo 3DS"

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

    private fun stringValue(xml: String, key: String): String? =
        SharedPrefsXml.parse(xml)[key]?.takeIf { it.isNotEmpty() }
}
