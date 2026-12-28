package com.qusay.netiscontroller.platform

import android.content.ContentResolver
import android.net.Uri
import java.io.IOException

object ExportFileWriter {
    const val MIME_CSV = "text/csv"
    const val MIME_PDF = "application/pdf"

    @Throws(IOException::class)
    fun write(resolver: ContentResolver, uri: Uri, bytes: ByteArray) {
        val stream = resolver.openOutputStream(uri) ?: throw IOException("Unable to open output stream")
        stream.use { it.write(bytes) }
    }
}
