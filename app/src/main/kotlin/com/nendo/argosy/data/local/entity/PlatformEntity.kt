package com.nendo.argosy.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Instant

@Entity(tableName = "platforms")
data class PlatformEntity(
    @PrimaryKey
    val id: Long,
    val slug: String,
    val fsSlug: String? = null,
    val name: String,
    val shortName: String,
    val sortOrder: Int = 0,
    val isVisible: Boolean = true,
    val logoPath: String? = null,
    val romExtensions: String,
    val lastScanned: Instant? = null,
    val gameCount: Int = 0,
    val syncEnabled: Boolean = true,
    val customRomPath: String? = null,
    val combineContent: Boolean = false,
    val decompressNsw: Boolean = true,
    /**
     * Left out of the full library pass. The changes pass and a sync of this platform alone
     * still cover it.
     */
    val skipFullSync: Boolean = false,
    /**
     * The format RomM converts this platform's games to for download, or null for the stored file.
     */
    val downloadFormat: String? = null
)

fun PlatformEntity.getDisplayName(maxLength: Int? = null): String {
    if (maxLength == null || name.length <= maxLength) return name
    if (shortName.length <= maxLength) return shortName
    return shortName.take(maxLength - 1) + "…"
}
