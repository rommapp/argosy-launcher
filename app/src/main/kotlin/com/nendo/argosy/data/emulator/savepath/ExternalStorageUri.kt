package com.nendo.argosy.data.emulator.savepath

import java.net.URLDecoder

object ExternalStorageUri {

    private const val TREE_MARKER = "/tree/"
    private const val DOCUMENT_MARKER = "/document/"
    private const val PRIMARY_VOLUME = "primary"
    private const val PRIMARY_ROOT = "/storage/emulated/0"

    /**
     * The file path an external-storage document or tree URI names: the document's own path when
     * the URI carries one, else the tree's root. A plain path is returned as it is. Null for any
     * other URI.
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
