package com.qusay.netiscontroller.platform

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.OutputStream

object ExportFileWriter {
    const val MIME_CSV = "text/csv"
    const val MIME_PDF = "application/pdf"

    @Throws(IOException::class)
    internal suspend fun write(bytes: ByteArray, open: () -> OutputStream?, io: CoroutineDispatcher) {
        withContext(io) {
            ensureActive()
            val stream = open() ?: throw IOException("Unable to open output stream")
            // Opening a provider can block. Own the stream before checking cancellation again.
            stream.use {
                ensureActive()
                it.write(bytes)
            }
        }
    }
}
