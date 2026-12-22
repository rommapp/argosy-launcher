package com.nendo.argosy.data.emulator

import android.content.Context
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.RootShell
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

private const val TREE_URI_PREFIX = "content://$EXTERNAL_STORAGE_AUTHORITY/tree/"
private const val FLAG_GRANT_READ = 1
private const val PER_USER_UID_RANGE = 100000
private const val UNRESERVED_URI_MARKS = "_-!.~'()*"
private const val HEX_DIGITS = "0123456789ABCDEF"

private val URI_GRANT_ELEMENT = Regex("<uri-grant\\b([^>]*)>")
private val XML_ATTRIBUTE = Regex("([A-Za-z_][\\w.-]*)\\s*=\\s*\"([^\"]*)\"")

/**
 * A shared-storage folder another app holds a persisted read grant on, as the external storage
 * provider's [documentId] (`volume:relative/path`). [path] is empty for a whole volume.
 */
data class GrantedTree(val documentId: String, val volumeId: String, val path: String)

/**
 * The external-storage trees [packageName] holds a persisted prefix read grant on, parsed from the
 * text form of `/data/system/urigrants.xml`. Grants for other packages or other users, grants
 * without read access or without the prefix flag, and grants on anything other than a tree root are
 * left out.
 */
fun parsePersistedTreeGrants(xml: String, packageName: String, userId: Int): List<GrantedTree> =
    URI_GRANT_ELEMENT.findAll(xml).mapNotNull { element ->
        val attributes = XML_ATTRIBUTE.findAll(element.groupValues[1])
            .associate { it.groupValues[1] to unescapeXml(it.groupValues[2]) }
        val grantUser = (attributes["targetUserId"] ?: attributes["userHandle"])?.toIntOrNull()
        val readable = ((attributes["modeFlags"]?.toIntOrNull() ?: 0) and FLAG_GRANT_READ) != 0
        when {
            attributes["targetPkg"] != packageName -> null
            grantUser != null && grantUser != userId -> null
            !readable -> null
            attributes["prefix"] != "true" -> null
            else -> attributes["uri"]?.let(::grantedTreeOf)
        }
    }.distinct().toList()

/**
 * The deepest of [grants] on [volumeId] that is [folder] itself or one of its ancestors, or null
 * when none covers it.
 */
fun nearestGrantedTree(grants: List<GrantedTree>, volumeId: String, folder: String): GrantedTree? =
    grants.filter { it.volumeId == volumeId && covers(it.path, folder) }.maxByOrNull { it.path.length }

/**
 * [segment] percent-encoded byte for byte as android.net.Uri.encode encodes it.
 */
fun encodeUriSegment(segment: String): String = buildString {
    for (byte in segment.toByteArray(Charsets.UTF_8)) {
        val char = (byte.toInt() and 0xFF).toChar()
        if (char.isAsciiLetterOrDigit() || char in UNRESERVED_URI_MARKS) {
            append(char)
        } else {
            append('%')
            append(HEX_DIGITS[(byte.toInt() shr 4) and 0x0F])
            append(HEX_DIGITS[byte.toInt() and 0x0F])
        }
    }
}

fun treeDocumentUriString(treeId: String, documentId: String): String =
    "$TREE_URI_PREFIX${encodeUriSegment(treeId)}/document/${encodeUriSegment(documentId)}"

private fun covers(treePath: String, folder: String): Boolean =
    treePath.isEmpty() || folder == treePath || folder.startsWith("$treePath/")

private fun grantedTreeOf(uri: String): GrantedTree? {
    if (!uri.startsWith(TREE_URI_PREFIX)) return null
    val encodedId = uri.removePrefix(TREE_URI_PREFIX)
    if (encodedId.isEmpty() || '/' in encodedId) return null
    val documentId = percentDecode(encodedId) ?: return null
    val volumeId = documentId.substringBefore(':', missingDelimiterValue = "")
    if (volumeId.isEmpty()) return null
    val path = documentId.substringAfter(':').trim('/')
    return GrantedTree(documentId, volumeId, path)
}

private fun percentDecode(encoded: String): String? {
    val bytes = java.io.ByteArrayOutputStream()
    var index = 0
    while (index < encoded.length) {
        val char = encoded[index]
        if (char == '%') {
            if (index + 2 >= encoded.length) return null
            val value = encoded.substring(index + 1, index + 3).toIntOrNull(16) ?: return null
            bytes.write(value)
            index += 3
        } else {
            bytes.write(char.toString().toByteArray(Charsets.UTF_8))
            index++
        }
    }
    return bytes.toString(Charsets.UTF_8.name())
}

private fun unescapeXml(value: String): String =
    value.replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")

private fun Char.isAsciiLetterOrDigit(): Boolean = this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'

/**
 * Reads the external-storage trees an emulator holds persisted grants on, through root. Every call
 * reads the grants file afresh; nothing is cached.
 */
@Singleton
class DocumentTreeGrantReader @Inject constructor(
    @ApplicationContext private val context: Context
) {
    /**
     * The trees [packageName] holds persisted read grants on, an empty list when it holds none, or
     * null when Argosy has no root route or the grants file could not be read.
     */
    suspend fun treesHeldBy(packageName: String): List<GrantedTree>? = withContext(Dispatchers.IO) {
        if (!RootShell.isAvailable) return@withContext null
        val result = RootShell.run(context, READ_URI_GRANTS_SCRIPT)
        if (result == null || !result.succeeded) {
            Logger.warn(TAG, "could not read persisted uri grants | exit=${result?.exitCode}")
            return@withContext null
        }
        val userId = android.os.Process.myUid() / PER_USER_UID_RANGE
        parsePersistedTreeGrants(result.output.joinToString("\n"), packageName, userId).also {
            Logger.debug(TAG, "tree grants for $packageName: ${it.map(GrantedTree::documentId)}")
        }
    }

    private companion object {
        const val TAG = "DocumentTreeGrants"
        const val READ_URI_GRANTS_SCRIPT = "f=/data/system/urigrants.xml\n" +
            "[ -f \"\$f\" ] || exit 0\n" +
            "if [ \"\$(head -c 3 \"\$f\")\" = \"ABX\" ]; then abx2xml \"\$f\" -; else cat \"\$f\"; fi"
    }
}
