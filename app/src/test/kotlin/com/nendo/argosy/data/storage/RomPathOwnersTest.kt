package com.nendo.argosy.data.storage

import com.nendo.argosy.data.local.entity.RomPathOwnerRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RomPathOwnersTest {

    private val owners = RomPathOwners(
        listOf(
            RomPathOwnerRow(1L, "/roms/nes/Hacks/One.nes"),
            RomPathOwnerRow(2L, "/roms/nes/Hacks/Two.nes"),
            RomPathOwnerRow(3L, "/roms/pc/Folder Game/"),
            RomPathOwnerRow(4L, "/roms/nes/Hacksaw.nes")
        )
    )

    @Test
    fun `a file is owned by the game that points at it`() {
        assertEquals(setOf(1L), owners.ownersOf("/roms/nes/Hacks/One.nes"))
    }

    @Test
    fun `a folder is owned by every game with a path inside it`() {
        assertEquals(setOf(1L, 2L), owners.ownersOf("/roms/nes/Hacks"))
    }

    @Test
    fun `a file inside a folder a game points at belongs to that game`() {
        assertEquals(setOf(3L), owners.ownersOf("/roms/pc/Folder Game/data/game.exe"))
    }

    @Test
    fun `a name that only shares a prefix is not inside the folder`() {
        assertFalse(owners.ownersOf("/roms/nes/Hacks").contains(4L))
    }

    @Test
    fun `ownership by the asking game alone does not count as another owner`() {
        assertFalse(owners.isOwnedByOtherThan("/roms/nes/Hacks/One.nes", 1L))
        assertTrue(owners.isOwnedByOtherThan("/roms/nes/Hacks/One.nes", 2L))
    }

    @Test
    fun `an unreferenced path has no owners`() {
        assertTrue(owners.ownersOf("/roms/snes/Other.sfc").isEmpty())
    }
}
