package com.nuvio.app.features.livetv

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPInputStream

internal actual fun gunzip(bytes: ByteArray, maxBytes: Int): ByteArray? = try {
    GZIPInputStream(bytes.inputStream()).use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (output.size() + count > maxBytes) return null
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    }
} catch (_: IOException) {
    null
}
