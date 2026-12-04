package com.nendo.argosy.data.local.entity

data class MissingLocalGame(
    val id: Long,
    val title: String,
    val platformId: Long,
    val platformSlug: String,
    val platformName: String,
    val localPath: String?,
    val crcHash: String?,
    val md5Hash: String?,
    val sha1Hash: String?
)
