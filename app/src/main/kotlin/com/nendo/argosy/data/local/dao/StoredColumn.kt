package com.nendo.argosy.data.local.dao

/**
 * A login column exactly as it is on disk, sealed or not.
 */
data class StoredColumn(
    val id: Long,
    val onDisk: String
) {
    override fun toString(): String = "StoredColumn(id=$id)"
}
