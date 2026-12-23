package com.adbappcontrol.mobile.adb

import com.adbappcontrol.mobile.DeviceAddress
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream

typealias TransferCallback = (Long, Long) -> Unit

interface AdbTransport : Closeable {
    fun connect(address: DeviceAddress)
    fun pair(address: DeviceAddress, code: String)
    fun shell(command: String): String
    fun readBinary(service: String, maximumBytes: Int): ByteArray
    fun writeStream(service: String, input: InputStream, size: Long): String = writeStream(service, input, size) { _, _ -> }
    fun writeStream(service: String, input: InputStream, size: Long, onProgress: TransferCallback): String
    fun readStream(service: String, output: OutputStream, expectedSize: Long, onProgress: TransferCallback): Long
}

class AdbCommandException(message: String) : Exception(message)
class AdbConnectionException(message: String) : Exception(message)
