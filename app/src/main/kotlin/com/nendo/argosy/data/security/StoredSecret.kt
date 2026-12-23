package com.nendo.argosy.data.security

/**
 * A login held in a database column. The column is sealed on disk, and [value] is the plain login,
 * empty when this device can't open what is stored.
 */
class StoredSecret private constructor(val value: String, private val unreadable: String?) {

    constructor(value: String) : this(value, null)

    fun toColumn(vault: SecretVault = SecretVault.device): String = unreadable ?: vault.seal(value)

    override fun equals(other: Any?): Boolean =
        other is StoredSecret && other.value == value && other.unreadable == unreadable

    override fun hashCode(): Int = 31 * value.hashCode() + unreadable.hashCode()

    override fun toString(): String = "StoredSecret(hidden)"

    companion object {
        fun fromColumn(stored: String, vault: SecretVault = SecretVault.device): StoredSecret =
            vault.open(stored)?.let(::StoredSecret) ?: StoredSecret("", stored)
    }
}
