package com.nendo.argosy.data.sync.platform

import com.nendo.sigil.SigilFileAccess
import com.nendo.sigil.SigilFileEntry
import com.nendo.sigil.SigilFolderFileAccess
import com.nendo.sigil.SigilReadable
import com.nendo.sigil.SigilStreamFileAccess

/**
 * A user-picked folder that holds each game's save as `<titleId>`, `<titleId>_device` or
 * `<titleId>_user_<uid>`, with no `saves` folder around them: Peanuts Native's Saves folder.
 */
object OpenSavesFolder {

    const val TOP = "saves"

    /**
     * The save root handed to Sigil for such a folder. [OpenSavesFolderAccess] maps it back.
     */
    const val SIGIL_ROOT = "/open-saves-folder"

    private val LAYOUTS = setOf("peanuts")
    private val GAME_FOLDER = Regex("[0-9A-Fa-f]{16}(?:_device|_user_[0-9a-f]{32})?")
    private val PACKAGE_DATA = Regex("^(.*/Android/data/[^/]+)(?:/files)?$")

    fun appliesTo(layout: String): Boolean = layout in LAYOUTS

    fun isGameFolder(name: String): Boolean = GAME_FOLDER.matches(name)

    /**
     * The root for [path]: the folder above `saves` when [path] is or holds one, the app's own
     * `files` folder for a package data path, and [path] itself as an open folder for any other.
     */
    fun rootOf(path: String, isDirectory: (String) -> Boolean): EmulatorSaveRoot {
        val trimmed = path.trimEnd('/')
        val folder = if (isGameFolder(trimmed.substringAfterLast('/'))) trimmed.substringBeforeLast('/') else trimmed
        PACKAGE_DATA.matchEntire(folder)?.let { return EmulatorSaveRoot("${it.groupValues[1]}/files") }
        return when {
            folder.endsWith("/$TOP") -> EmulatorSaveRoot(folder.removeSuffix("/$TOP"))
            isDirectory("$folder/$TOP") -> EmulatorSaveRoot(folder)
            else -> EmulatorSaveRoot(folder, open = true)
        }
    }

    /**
     * The path inside the folder for [relative], a path in the layout's own terms.
     */
    fun inside(relative: String): String = relative.removePrefix(TOP).trimStart('/')
}

/**
 * [delegate] over the open saves folder [folder], presented to Sigil as a root that holds it as
 * `saves`. Only game folders are listed, and nothing outside one is written or removed.
 */
open class OpenSavesFolderAccess(
    private val delegate: SigilFileAccess,
    protected val folder: String
) : SigilFolderFileAccess {

    override fun list(root: String, path: String): List<SigilFileEntry>? {
        if (path.isEmpty()) return listOf(SigilFileEntry(OpenSavesFolder.TOP, true))
        val inside = inFolder(path) ?: return null
        val entries = delegate.list(folder, inside) ?: return null
        if (inside.isNotEmpty()) return entries
        return entries.filter { it.isDirectory && OpenSavesFolder.isGameFolder(it.name) }
    }

    override fun read(root: String, path: String): ByteArray? =
        inGame(path)?.let { delegate.read(folder, it) }

    override fun write(root: String, path: String, data: ByteArray): Boolean =
        inGame(path)?.let { delegate.write(folder, it, data) } ?: false

    override fun remove(root: String, path: String): Boolean =
        inGame(path)?.let { delegate.remove(folder, it) } ?: false

    override fun makeFolder(root: String, path: String): Boolean =
        inGame(path)?.let { (delegate as? SigilFolderFileAccess)?.makeFolder(folder, it) } ?: false

    private fun inFolder(path: String): String? =
        path.takeIf { it == OpenSavesFolder.TOP || it.startsWith("${OpenSavesFolder.TOP}/") }
            ?.let(OpenSavesFolder::inside)

    protected fun inGame(path: String): String? =
        inFolder(path)?.takeIf { OpenSavesFolder.isGameFolder(it.substringBefore('/')) }
}

/**
 * [OpenSavesFolderAccess] over a [SigilStreamFileAccess], which reads and writes in pieces too.
 */
class OpenSavesFolderStreamAccess(
    private val stream: SigilStreamFileAccess,
    folder: String
) : OpenSavesFolderAccess(stream, folder), SigilStreamFileAccess {

    override fun open(root: String, path: String): SigilReadable? =
        inGame(path)?.let { stream.open(folder, it) }

    override fun writeFrom(root: String, path: String, source: SigilReadable): Boolean =
        inGame(path)?.let { stream.writeFrom(folder, it, source) } ?: false
}
