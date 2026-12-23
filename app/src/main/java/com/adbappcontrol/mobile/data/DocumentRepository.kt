package com.adbappcontrol.mobile.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.adbappcontrol.mobile.Rc2Exception
import com.adbappcontrol.mobile.Rc2Text
import java.io.File
import java.io.InputStream
import java.io.OutputStream

class DocumentRepository(context: Context) {
    companion object {
        private const val BUFFER_SIZE = 64 * 1024
        private const val MAX_APK_SIZE = 8L * 1024L * 1024L * 1024L
        private const val FREE_SPACE_RESERVE = 64L * 1024L * 1024L
    }

    private val app = context.applicationContext
    private val resolver = app.contentResolver

    data class DocumentInfo(val name: String, val size: Long?)

    fun info(uri: Uri): DocumentInfo {
        require(uri.scheme == "content")
        var name = "application.apk"
        var size: Long? = null
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameCol = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameCol >= 0 && !cursor.isNull(nameCol)) name = cursor.getString(nameCol).take(180)
                if (sizeCol >= 0 && !cursor.isNull(sizeCol)) size = cursor.getLong(sizeCol).takeIf { it > 0L }
            }
        }
        return DocumentInfo(name = name, size = size)
    }

    fun <T> withApkInput(uri: Uri, onPreparing: (Long) -> Unit, action: (input: InputStream, size: Long, name: String) -> T): T {
        val metadata = info(uri)
        val source = resolver.openInputStream(uri) ?: throw Rc2Exception(Rc2Text.FILE_ERROR)
        source.buffered(BUFFER_SIZE).use { input ->
            val knownSize = metadata.size
            if (knownSize != null) {
                require(knownSize in 1..MAX_APK_SIZE)
                return action(input, knownSize, metadata.name)
            }
            val temporary = File.createTempFile("rc2_install_", ".apk", app.cacheDir)
            try {
                var total = 0L
                val buffer = ByteArray(BUFFER_SIZE)
                temporary.outputStream().buffered(BUFFER_SIZE).use { output ->
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        total += count
                        require(total <= MAX_APK_SIZE)
                        if (app.cacheDir.usableSpace < FREE_SPACE_RESERVE) throw Rc2Exception(Rc2Text.FILE_ERROR)
                        output.write(buffer, 0, count)
                        onPreparing(total)
                    }
                }
                require(total > 0L)
                return temporary.inputStream().buffered(BUFFER_SIZE).use { stagedInput -> action(stagedInput, total, metadata.name) }
            } finally {
                temporary.delete()
            }
        }
    }

    fun writeDocument(uri: Uri, action: (OutputStream) -> Unit) {
        require(uri.scheme == "content")
        try {
            val output = resolver.openOutputStream(uri, "wt") ?: throw Rc2Exception(Rc2Text.FILE_ERROR)
            output.buffered(BUFFER_SIZE).use { buffered -> action(buffered) }
        } catch (error: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw error
        }
    }
}
