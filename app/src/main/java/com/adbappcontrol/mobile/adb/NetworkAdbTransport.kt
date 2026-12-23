package com.adbappcontrol.mobile.adb

import android.content.Context
import com.adbappcontrol.mobile.DeviceAddress
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import java.io.*
import java.security.PrivateKey
import java.security.cert.Certificate
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class NetworkAdbTransport(context: Context) : AdbTransport {
    companion object {
        private const val BUFFER_SIZE = 64 * 1024
        private const val MAX_SHELL_OUTPUT = 8 * 1024 * 1024
        private const val MAX_INSTALL_RESPONSE = 128 * 1024
    }

    private val closed = AtomicBoolean(false)
    private val identity = AdbIdentityStore.load(context.applicationContext)

    private val manager = object : AbsAdbConnectionManager() {
        override fun getPrivateKey(): PrivateKey = identity.key
        override fun getCertificate(): Certificate = identity.certificate
        override fun getDeviceName(): String = "ADB-AppControl-Mobile"
    }

    private fun ensureOpen() {
        if (closed.get() || Thread.currentThread().isInterrupted) throw IOException("ADB transport closed")
    }

    override fun connect(address: DeviceAddress) {
        ensureOpen()
        if (!manager.connect(address.host, address.port)) throw AdbConnectionException("ADB connection failed")
        ensureOpen()
        Thread.sleep(350)
        val verification = try {
            shell("getprop ro.build.version.sdk")
        } catch (_: Exception) {
            ensureOpen()
            Thread.sleep(500)
            shell("getprop ro.build.version.sdk")
        }
        ensureOpen()
        if (verification.trim().toIntOrNull() == null) {
            close()
            throw AdbConnectionException("ADB verification failed")
        }
    }

    override fun pair(address: DeviceAddress, code: String) {
        ensureOpen()
        require(code.matches(Regex("[0-9]{6}")))
        if (!manager.pair(address.host, address.port, code)) throw AdbConnectionException("Wireless pairing failed")
        ensureOpen()
    }

    override fun shell(command: String): String {
        ensureOpen()
        val token = UUID.randomUUID().toString().replace("-", "")
        val marker = "__AC_EXIT_${token}__"
        val endTag = "__AC_END_${token}__"
        val wrapped = "( $command ) 2>&1; rc=\$?; printf '\\n${marker}%s${endTag}\\n' \"\$rc\""
        val bytes = readUntilMarker("shell:$wrapped", endTag.toByteArray(Charsets.US_ASCII), MAX_SHELL_OUTPUT)
        val result = bytes.toString(Charsets.UTF_8).replace("\r\n", "\n")
        val position = result.lastIndexOf(marker)
        if (position < 0) throw AdbCommandException("Incomplete ADB response")
        val afterMarker = result.substring(position + marker.length)
        if (!afterMarker.contains(endTag)) throw AdbCommandException("Missing ADB completion marker")
        val exitCode = afterMarker.substringBefore(endTag).trim().toIntOrNull() ?: throw AdbCommandException("Missing ADB exit status")
        val output = result.substring(0, position).trimEnd()
        if (exitCode != 0) throw AdbCommandException(output.ifBlank { "Command failed: $exitCode" })
        return output
    }

    private fun readUntilMarker(service: String, markerBytes: ByteArray, maximumBytes: Int): ByteArray {
        ensureOpen()
        require(markerBytes.isNotEmpty())
        val stream = manager.openStream(service)
        try {
            val input = stream.openInputStream()
            val result = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            val prefix = IntArray(markerBytes.size)
            var prefixLength = 0
            for (i in 1 until markerBytes.size) {
                while (prefixLength > 0 && markerBytes[i] != markerBytes[prefixLength]) prefixLength = prefix[prefixLength - 1]
                if (markerBytes[i] == markerBytes[prefixLength]) prefixLength++
                prefix[i] = prefixLength
            }
            var matched = 0
            while (true) {
                ensureOpen()
                val count = try { input.read(buffer) } catch (e: IOException) { if (result.size() > 0) break else throw e }
                if (count < 0) break
                if (count == 0) continue
                if (result.size() > maximumBytes - count) throw AdbCommandException("ADB response exceeds limit")
                result.write(buffer, 0, count)
                for (i in 0 until count) {
                    val value = buffer[i]
                    while (matched > 0 && value != markerBytes[matched]) matched = prefix[matched - 1]
                    if (value == markerBytes[matched]) matched++
                    if (matched == markerBytes.size) return result.toByteArray()
                }
            }
            return result.toByteArray()
        } finally {
            runCatching { stream.close() }
        }
    }

    override fun readBinary(service: String, maximumBytes: Int): ByteArray {
        ensureOpen()
        require(maximumBytes > 0)
        val stream = manager.openStream(service)
        try {
            val input = stream.openInputStream()
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                ensureOpen()
                val count = try { input.read(buffer) } catch (e: IOException) { if (output.size() > 0) break else throw e }
                if (count < 0) break
                if (count == 0) continue
                if (output.size() > maximumBytes - count) throw AdbCommandException("Binary response exceeds limit")
                output.write(buffer, 0, count)
            }
            return output.toByteArray()
        } finally {
            runCatching { stream.close() }
        }
    }

    override fun writeStream(service: String, input: InputStream, size: Long, onProgress: TransferCallback): String {
        ensureOpen()
        require(size > 0L)
        val stream = manager.openStream(service)
        try {
            val remoteOutput = stream.openOutputStream()
            val remoteInput = stream.openInputStream()
            val buffer = ByteArray(BUFFER_SIZE)
            var transferred = 0L
            onProgress(0L, size)
            while (transferred < size) {
                ensureOpen()
                val requested = minOf(size - transferred, buffer.size.toLong()).toInt()
                val count = input.read(buffer, 0, requested)
                if (count < 0) throw EOFException("APK input ended prematurely")
                if (count == 0) continue
                remoteOutput.write(buffer, 0, count)
                transferred += count
                onProgress(transferred, size)
            }
            remoteOutput.flush()
            val response = ByteArrayOutputStream()
            val responseBuffer = ByteArray(4096)
            while (true) {
                ensureOpen()
                val count = try { remoteInput.read(responseBuffer) } catch (e: IOException) { if (response.size() > 0) break else throw e }
                if (count < 0) break
                if (count == 0) continue
                if (response.size() > MAX_INSTALL_RESPONSE - count) throw AdbCommandException("Installation response exceeds limit")
                response.write(responseBuffer, 0, count)
                val text = response.toString(Charsets.UTF_8.name()).replace("\r\n", "\n")
                if (text.lineSequence().any { val l = it.trim(); l == "Success" || l.startsWith("Failure [") || l.startsWith("Error:") }) break
            }
            ensureOpen()
            return response.toString(Charsets.UTF_8.name()).trim()
        } finally {
            runCatching { stream.close() }
        }
    }

    override fun readStream(service: String, output: OutputStream, expectedSize: Long, onProgress: TransferCallback): Long {
        ensureOpen()
        require(expectedSize > 0L)
        val stream = manager.openStream(service)
        try {
            val input = stream.openInputStream()
            val buffer = ByteArray(BUFFER_SIZE)
            var transferred = 0L
            onProgress(0L, expectedSize)
            while (transferred < expectedSize) {
                ensureOpen()
                val requested = minOf(expectedSize - transferred, buffer.size.toLong()).toInt()
                val count = input.read(buffer, 0, requested)
                if (count < 0) throw EOFException("Remote file ended prematurely")
                if (count == 0) continue
                output.write(buffer, 0, count)
                transferred += count
                onProgress(transferred, expectedSize)
            }
            ensureOpen()
            return transferred
        } finally {
            runCatching { stream.close() }
        }
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) runCatching { manager.close() }
    }
}
