package com.nendo.argosy.data.remote.romm

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalGameMatcherTest {

    private fun local(
        id: Long,
        path: String? = "/roms/snes/game$id.sfc",
        slug: String = "snes",
        sha1: String? = null,
        md5: String? = null,
        crc: String? = null,
        size: Long? = null,
        titleId: String? = null,
        title: String = "Game $id"
    ) = GameEntity(
        id = id,
        platformId = -1001L,
        platformSlug = slug,
        title = title,
        sortTitle = title.lowercase(),
        localPath = path,
        rommId = null,
        igdbId = null,
        source = GameSource.LOCAL_ONLY,
        sha1Hash = sha1,
        md5Hash = md5,
        crcHash = crc,
        fileSizeBytes = size,
        titleId = titleId
    )

    private fun rom(
        fileName: String = "server.sfc",
        sha1: String? = null,
        md5: String? = null,
        crc: String? = null,
        size: Long = 0,
        titleId: String? = null,
        name: String = "Server Name"
    ) = RomMRom(
        id = 42L,
        platformId = 1L,
        platformSlug = "snes",
        name = name,
        fileName = fileName,
        fileSize = size,
        sha1Hash = sha1,
        md5Hash = md5,
        crcHash = crc,
        titleId = titleId
    )

    private fun found(match: LocalGameMatcher.Match): Pair<Long, LocalGameMatcher.Key>? =
        (match as? LocalGameMatcher.Match.Found)?.let { it.game.id to it.key }

    @Test
    fun `sha1 matches regardless of case`() {
        val matcher = LocalGameMatcher(listOf(local(1, sha1 = "ABCDEF")))

        assertEquals(1L to LocalGameMatcher.Key.SHA1, found(matcher.match(rom(sha1 = "abcdef"), "snes")))
    }

    @Test
    fun `sha1 decides before md5 when they disagree`() {
        val matcher = LocalGameMatcher(listOf(local(1, sha1 = "aa"), local(2, md5 = "bb")))

        assertEquals(1L to LocalGameMatcher.Key.SHA1, found(matcher.match(rom(sha1 = "aa", md5 = "bb"), "snes")))
    }

    @Test
    fun `md5 matches when sha1 is absent on either side`() {
        val matcher = LocalGameMatcher(listOf(local(1, md5 = "bb")))

        assertEquals(1L to LocalGameMatcher.Key.MD5, found(matcher.match(rom(sha1 = "aa", md5 = "bb"), "snes")))
    }

    @Test
    fun `crc matches only with an equal file size`() {
        val matcher = LocalGameMatcher(listOf(local(1, crc = "1234abcd", size = 4096)))

        assertEquals(1L to LocalGameMatcher.Key.CRC, found(matcher.match(rom(crc = "1234ABCD", size = 4096), "snes")))
        assertEquals(LocalGameMatcher.Match.None, matcher.match(rom(crc = "1234abcd", size = 2048), "snes"))
        assertEquals(LocalGameMatcher.Match.None, matcher.match(rom(crc = "1234abcd", size = 0), "snes"))
    }

    @Test
    fun `title id matches a switch dump with no hash`() {
        val matcher = LocalGameMatcher(listOf(local(1, slug = "switch", path = "/roms/switch/hades.nsp", titleId = "0100535012974000")))

        val match = matcher.match(rom(titleId = "0100535012974000"), "switch")

        assertEquals(1L to LocalGameMatcher.Key.TITLE_ID, found(match))
    }

    @Test
    fun `an exact file or folder name matches when nothing else identifies the rom`() {
        val matcher = LocalGameMatcher(listOf(local(1, slug = "dreamcast", path = "/roms/dc/Shenmue (USA)")))

        val match = matcher.match(rom(fileName = "Shenmue (USA)"), "dreamcast")

        assertEquals(1L to LocalGameMatcher.Key.FILE_NAME, found(match))
    }

    @Test
    fun `a folder rom matches the local file inside a folder of the same name`() {
        val matcher = LocalGameMatcher(listOf(local(1, slug = "switch", path = "/Games/switch/Hades/Hades.xci")))

        val match = matcher.match(rom(fileName = "Hades"), "switch")

        assertEquals(1L to LocalGameMatcher.Key.FILE_NAME, found(match))
    }

    @Test
    fun `a single-file rom never matches by the local file's folder`() {
        val matcher = LocalGameMatcher(listOf(local(1, path = "/Games/snes/Hades.sfc/other.sfc")))

        assertEquals(LocalGameMatcher.Match.None, matcher.match(rom(fileName = "Hades.sfc"), "snes"))
    }

    @Test
    fun `a matching title alone never links`() {
        val matcher = LocalGameMatcher(listOf(local(1, title = "Chrono Trigger", path = "/roms/snes/ct-usa.sfc")))

        val match = matcher.match(rom(fileName = "Chrono Trigger (USA).sfc", name = "Chrono Trigger"), "snes")

        assertEquals(LocalGameMatcher.Match.None, match)
    }

    @Test
    fun `platform slugs compare by their canonical form in both directions`() {
        val dc = LocalGameMatcher(listOf(local(1, slug = "dreamcast", sha1 = "aa")))
        val vita = LocalGameMatcher(listOf(local(2, slug = "psvita", sha1 = "bb")))

        assertEquals(1L, found(dc.match(rom(sha1 = "aa"), "dc"))?.first)
        assertEquals(2L, found(vita.match(rom(sha1 = "bb"), "vita"))?.first)
    }

    @Test
    fun `a hash on another platform does not match`() {
        val matcher = LocalGameMatcher(listOf(local(1, slug = "gba", sha1 = "aa")))

        assertEquals(LocalGameMatcher.Match.None, matcher.match(rom(sha1 = "aa"), "snes"))
    }

    @Test
    fun `two hash hits narrow to the one whose file name is the rom's`() {
        val matcher = LocalGameMatcher(
            listOf(
                local(1, path = "/roms/snes/a/server.sfc", sha1 = "aa"),
                local(2, path = "/roms/snes/b/copy.sfc", sha1 = "aa")
            )
        )

        assertEquals(1L to LocalGameMatcher.Key.SHA1, found(matcher.match(rom(sha1 = "aa"), "snes")))
    }

    @Test
    fun `two hash hits with no file name to choose between them link nothing`() {
        val matcher = LocalGameMatcher(listOf(local(1, sha1 = "aa"), local(2, sha1 = "aa")))

        val match = matcher.match(rom(sha1 = "aa"), "snes")

        assertEquals(LocalGameMatcher.Match.Ambiguous(LocalGameMatcher.Key.SHA1, 2), match)
    }

    @Test
    fun `an ambiguous hash does not fall through to a weaker key`() {
        val matcher = LocalGameMatcher(
            listOf(local(1, sha1 = "aa"), local(2, sha1 = "aa"), local(3, titleId = "t", sha1 = null))
        )

        val match = matcher.match(rom(sha1 = "aa", titleId = "t"), "snes")

        assertEquals(LocalGameMatcher.Match.Ambiguous(LocalGameMatcher.Key.SHA1, 2), match)
    }

    @Test
    fun `a local row with no path is never a candidate`() {
        val matcher = LocalGameMatcher(listOf(local(1, path = null, sha1 = "aa")))

        assertEquals(LocalGameMatcher.Match.None, matcher.match(rom(sha1 = "aa"), "snes"))
    }
}
