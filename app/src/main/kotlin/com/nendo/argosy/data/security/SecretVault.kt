package com.nendo.argosy.data.security

import com.nendo.argosy.util.Logger
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "SecretVault"
private const val SEALED_PREFIX = "argosy-sealed:1:"
private const val OPEN_ATTEMPTS = 3
private const val RETRY_DELAY_MS = 40L

interface SecretCipher {
    /**
     * Makes sure an encryption key exists. False when this device can't provide one.
     */
    fun prepare(): Boolean

    /**
     * Encrypted [plain], or null when no key exists.
     */
    fun encrypt(plain: String): String?

    /**
     * Decrypted [encrypted]. Throws when the key can't read it.
     */
    fun decrypt(encrypted: String): String
}

/**
 * Seals logins before they are stored and opens them again. A value stored before sealing existed
 * opens as it is, and a device without a working key keeps storing values unsealed.
 */
class SecretVault(private val cipher: SecretCipher) {
    private val opened = ConcurrentHashMap<String, String>()

    fun prepare(): Boolean = cipher.prepare()

    fun isSealed(stored: String): Boolean = stored.startsWith(SEALED_PREFIX)

    /**
     * Whether [open] answers without reaching the key.
     */
    fun opensAtOnce(stored: String): Boolean = !isSealed(stored) || opened.containsKey(stored)

    fun seal(plain: String): String {
        if (plain.isBlank()) return plain
        val encrypted = try {
            cipher.encrypt(plain)
        } catch (e: Exception) {
            Logger.warn(TAG, "Could not seal a login: ${e.javaClass.simpleName}")
            null
        } ?: return plain
        return (SEALED_PREFIX + encrypted).also { opened[it] = plain }
    }

    /**
     * The login behind [stored], or null when the key can't read it.
     */
    fun open(stored: String): String? {
        if (!isSealed(stored)) return stored
        opened[stored]?.let { return it }
        repeat(OPEN_ATTEMPTS) { attempt ->
            try {
                return cipher.decrypt(stored.removePrefix(SEALED_PREFIX)).also { opened[stored] = it }
            } catch (e: Exception) {
                Logger.warn(TAG, "Could not open a login, attempt ${attempt + 1}: ${e.javaClass.simpleName}")
                if (attempt < OPEN_ATTEMPTS - 1) Thread.sleep(RETRY_DELAY_MS)
            }
        }
        return null
    }

    companion object {
        val device: SecretVault = SecretVault(KeystoreSecretCipher())
    }
}
