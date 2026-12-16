package com.nendo.argosy.ui.filebrowser

internal const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
internal const val DOWNLOADS_AUTHORITY = "com.android.providers.downloads.documents"

internal fun storageDocumentPath(authority: String?, documentId: String?, primaryRoot: String): String? {
    if (documentId.isNullOrEmpty()) return null
    return when (authority) {
        EXTERNAL_STORAGE_AUTHORITY -> externalStoragePath(documentId, primaryRoot.trimEnd('/'))
        DOWNLOADS_AUTHORITY -> documentId.removePrefix("raw:").takeIf {
            documentId.startsWith("raw:/")
        }
        else -> null
    }
}

private fun externalStoragePath(documentId: String, primaryRoot: String): String? {
    val volume = documentId.substringBefore(':', missingDelimiterValue = "")
    if (volume.isEmpty() || '/' in volume) return null
    val relative = documentId.substringAfter(':').trim('/')
    val root = when (volume) {
        "primary" -> primaryRoot
        "home" -> "$primaryRoot/Documents"
        else -> "/storage/$volume"
    }
    return if (relative.isEmpty()) root else "$root/$relative"
}

internal fun systemPickerMimeTypes(filter: FileFilter?, typeOf: (String) -> String?): Array<String> {
    if (filter == null) return arrayOf(ANY_TYPE)
    if (filter.mimeTypes.isNotEmpty()) return filter.mimeTypes.toTypedArray()
    if (filter.extensions.isEmpty()) return arrayOf(ANY_TYPE)
    val types = filter.extensions.map { typeOf(it) ?: return arrayOf(ANY_TYPE) }
    return types.distinct().toTypedArray()
}

private const val ANY_TYPE = "*/*"
