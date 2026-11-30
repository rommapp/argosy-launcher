package com.nendo.argosy.data.remote.romm

import androidx.room.withTransaction
import com.nendo.argosy.data.local.ALauncherDatabase
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.mockkStatic

/**
 * A relaxed database mock whose `withTransaction` runs its block in place. A relaxed mock alone
 * never completes Room's transaction, so a sync pass that wraps its writes would hang.
 */
fun inlineTransactionDatabase(): ALauncherDatabase {
    val database = mockk<ALauncherDatabase>(relaxed = true)
    mockkStatic("androidx.room.RoomDatabaseKt")
    coEvery { database.withTransaction(any<suspend () -> Any?>()) } coAnswers {
        secondArg<suspend () -> Any?>().invoke()
    }
    return database
}
