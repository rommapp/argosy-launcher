package com.nendo.argosy.data.local.dao

suspend fun GameDao.isServerBacked(gameId: Long): Boolean = getById(gameId)?.isServerBacked == true
