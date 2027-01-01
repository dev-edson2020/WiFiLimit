package br.com.edson.wifilimit.staging

import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.security.SecureRandom
import kotlin.math.roundToInt

internal data class SpeedReading(val download: Double, val upload: Double, val ping: Int)

internal class SpeedProbe private constructor(
    private val origin: String, private val timeoutMs: Int, private val allowed: () -> Boolean,
    private val open: (URL) -> HttpURLConnection
) {
    constructor(port: Int, timeoutMs: Int = 3000) : this("http://127.0.0.1:$port", timeoutMs, { true },
        { it.openConnection(Proxy.NO_PROXY) as HttpURLConnection }) {
        require(port in 1024..65535 && timeoutMs in 1..5000)
    }
    companion object {
        fun https(origin: String, allowed: () -> Boolean, open: (URL) -> javax.net.ssl.HttpsURLConnection): SpeedProbe {
            val uri = java.net.URI(origin)
            require(uri.scheme == "https" && uri.host != null && uri.userInfo == null &&
                uri.rawPath == "" && uri.query == null && uri.fragment == null)
            return SpeedProbe(origin, 5000, allowed, open)
        }
    }

    private fun exchange(path: String, payload: ByteArray?, expected: Int, cancelled: () -> Boolean): Long {
        check(!cancelled() && allowed())
        val connection = open(URL("$origin/$path"))
        val start = System.nanoTime()
        fun checkTime() {
            check(!cancelled() && !Thread.currentThread().isInterrupted)
            check(System.nanoTime() - start < timeoutMs * 1_000_000L)
        }
        val invalid = java.util.concurrent.atomic.AtomicBoolean()
        val guard = java.util.Timer(true)
        guard.schedule(object : java.util.TimerTask() {
            override fun run() {
                if (cancelled() || !runCatching { allowed() }.getOrDefault(false) ||
                    System.nanoTime()-start >= timeoutMs*1_000_000L) {
                    invalid.set(true)
                    connection.disconnect()
                    cancel()
                }
            }
        },100,100)
        try {
            checkTime()
            check(allowed())
            connection.instanceFollowRedirects = false
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            connection.useCaches = false
            connection.setRequestProperty("Accept-Encoding", "identity")
            connection.setRequestProperty("Cache-Control", "no-store")
            if (payload != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(payload.size)
                connection.setRequestProperty("Content-Type", "application/octet-stream")
                connection.outputStream.use { output ->
                    for (offset in payload.indices step 8192) {
                        checkTime()
                        output.write(payload, offset, minOf(8192, payload.size - offset))
                    }
                }
            }
            check(connection.responseCode == if (expected == 0) 204 else 200)
            check(connection.contentEncoding == null)
            if (expected > 0) {
                check(connection.contentLengthLong == expected.toLong())
                connection.inputStream.use { input ->
                    val buffer = ByteArray(8192)
                    var remaining = expected
                    while (remaining > 0) {
                        checkTime()
                        val count = input.read(buffer, 0, minOf(remaining, buffer.size))
                        check(count > 0)
                        remaining -= count
                    }
                }
            }
            if (payload != null) check(connection.getHeaderField("X-Received-Bytes") == payload.size.toString())
            checkTime()
            val elapsed = System.nanoTime() - start
            check(allowed() && !invalid.get() && elapsed > 0)
            return elapsed
        } finally { guard.cancel(); connection.disconnect() }
    }

    fun measure(cancelled: () -> Boolean = { false }): SpeedReading {
        val payload = ByteArray(256 * 1024).also { SecureRandom().nextBytes(it) }
        val started = System.nanoTime()
        val stop = { cancelled() || System.nanoTime()-started >= 15_000_000_000L }
        val median = List(3) { exchange("ping", null, 0, stop) }.sorted()[1]
        val down = exchange("download", null, 1024 * 1024, stop)
        val up = exchange("upload", payload, 0, stop)
        // Decimal Mbps over the complete HTTP exchange, including protocol latency.
        return SpeedReading(1024 * 1024 * 8000.0 / down, payload.size * 8000.0 / up,
            (median / 1_000_000.0).roundToInt())
    }
}
