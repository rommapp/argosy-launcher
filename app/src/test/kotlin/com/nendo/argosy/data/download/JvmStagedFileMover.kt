package com.nendo.argosy.data.download

import java.io.File

internal fun jvmMover(): StagedFileMover = StagedFileMover(renameFile = File::renameTo)
