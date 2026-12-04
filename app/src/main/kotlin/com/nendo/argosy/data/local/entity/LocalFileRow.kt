package com.nendo.argosy.data.local.entity

data class LocalFileRow(val id: Long, val platformId: Long, val localPath: String?, val hasFileOnDisk: Boolean)
