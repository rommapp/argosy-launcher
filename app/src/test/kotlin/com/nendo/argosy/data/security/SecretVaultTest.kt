package com.nendo.argosy.data.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretVaultTest {

    private val cipher = FakeSecretCipher()

    @Test
    fun `a sealed login hides the plain text and opens again after a restart`() {
        val sealed = SecretVault(cipher).seal("hunter2")

        assertFalse(sealed.contains("hunter2"))
        assertTrue(SecretVault(cipher).isSealed(sealed))
        assertEquals("hunter2", SecretVault(cipher).open(sealed))
    }

    @Test
    fun `a login stored by an older version opens as it is`() {
        assertEquals("hunter2", SecretVault(cipher).open("hunter2"))
        assertEquals(0, cipher.decryptions)
    }

    @Test
    fun `without a key the login is stored as before`() {
        assertEquals("hunter2", SecretVault(FakeSecretCipher(hasKey = false)).seal("hunter2"))
    }

    @Test
    fun `an unreadable login is null and is tried again a while later`() {
        val sealed = SecretVault(cipher).seal("hunter2")
        var now = 0L
        val vault = SecretVault(cipher) { now }
        cipher.readable = false
        assertNull(vault.open(sealed))
        val asked = cipher.decryptions
        assertNull(vault.open(sealed))
        assertEquals(asked, cipher.decryptions)
        assertTrue(vault.opensAtOnce(sealed))

        cipher.readable = true
        now = 60_000L
        assertEquals("hunter2", vault.open(sealed))
    }

    @Test
    fun `a login the key can't read back stays as it was`() {
        cipher.readable = false

        assertEquals("hunter2", SecretVault(cipher).seal("hunter2"))
    }

    @Test
    fun `the key is asked once per login`() {
        val sealed = SecretVault(cipher).seal("hunter2")
        val vault = SecretVault(cipher)
        assertFalse(vault.opensAtOnce(sealed))
        val before = cipher.decryptions
        repeat(5) { vault.open(sealed) }

        assertEquals(before + 1, cipher.decryptions)
        assertTrue(vault.opensAtOnce(sealed))
    }

    @Test
    fun `an unreadable column is written back untouched`() {
        val sealed = SecretVault(cipher).seal("hunter2")
        cipher.readable = false
        val vault = SecretVault(cipher)
        val secret = StoredSecret.fromColumn(sealed, vault)

        assertEquals("", secret.value)
        assertEquals(sealed, secret.toColumn(vault))
    }

    @Test
    fun `logging a stored secret doesn't show it`() {
        assertFalse(StoredSecret("hunter2").toString().contains("hunter2"))
        assertEquals(StoredSecret("hunter2"), StoredSecret("hunter2"))
        assertNotEquals(StoredSecret("hunter2"), StoredSecret("hunter3"))
    }
}
