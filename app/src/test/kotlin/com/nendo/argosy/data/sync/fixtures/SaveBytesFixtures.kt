package com.nendo.argosy.data.sync.fixtures

import com.nendo.argosy.data.sync.SaveBytes
import com.nendo.argosy.data.sync.platform.SigilCollect

fun SaveBytes.contents(): ByteArray = when (this) {
    is SaveBytes.InMemory -> data
    is SaveBytes.Temporary -> file.readBytes()
    is SaveBytes.Stored -> file.readBytes().copyOf(length.toInt())
}

fun sigilUnit(
    data: ByteArray,
    artifact: String,
    contentHash: String,
    identityHash: String,
    root: String? = null
): SigilCollect.Found =
    SigilCollect.Found(SaveBytes.InMemory(data), data.size.toLong(), artifact, contentHash, identityHash, root = root)

fun sigilHashes(unit: SigilCollect.Found): SigilCollect.Found = unit.copy(bytes = null)
