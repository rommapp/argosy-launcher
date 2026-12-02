package com.nendo.argosy.data.download.transfer

import java.io.File
import java.io.RandomAccessFile

internal object PartFiles {
    fun startOver(file: File) {
        if (file.length() == 0L) return
        if (file.delete()) return
        RandomAccessFile(file, "rw").use {
            it.setLength(0)
            it.fd.sync()
        }
    }
}
