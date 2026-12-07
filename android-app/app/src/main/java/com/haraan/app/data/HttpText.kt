package com.haraan.app.data

import java.net.HttpURLConnection
import java.net.URL

/**
 * `URL.readText()` with time limits. The plain call has none, so on a weak connection
 * the screen waiting on it never leaves its spinner.
 */
internal fun URL.readTextTimed(timeoutMs: Int = 10_000): String {
    val conn = (openConnection() as HttpURLConnection).apply {
        connectTimeout = timeoutMs
        readTimeout = timeoutMs
        setRequestProperty("Accept", "application/json")
    }
    return try {
        conn.inputStream.bufferedReader().use { it.readText() }
    } finally {
        conn.disconnect()
    }
}
