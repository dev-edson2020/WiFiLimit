package br.com.edson.wifilimit.staging

import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.security.SecureRandom
import kotlin.math.roundToInt

/** Lab-only transport. No configurable host, public service or app account. Call off main. */
internal class SpeedProbe(private val port: Int, private val timeoutMs: Int = 3000) {
    init {
        require(port in 1024..65535 && timeoutMs in 1..5000)
    }

    private fun exchange(path: String, payload: ByteArray?, expected: Int, cancelled: () -> Boolean): Long {
        val connection = URL("http://127.0.0.1:$port/$path").openConnection(Proxy.NO_PROXY) as HttpURLConnection
        val start = System.nanoTime()
        fun checkTime() {
            check(!cancelled() && !Thread.currentThread().isInterrupted)
            check(System.nanoTime() - start < timeoutMs * 1_000_000L)
        }
        try {
            checkTime()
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
            return (System.nanoTime() - start).also { check(it > 0) }
        } finally { connection.disconnect() }
    }

    fun measure(cancelled: () -> Boolean = { false }): SpeedReading {
        val payload = ByteArray(256 * 1024).also { SecureRandom().nextBytes(it) }
        val median = List(3) { exchange("ping", null, 0, cancelled) }.sorted()[1]
        val down = exchange("download", null, 1024 * 1024, cancelled)
        val up = exchange("upload", payload, 0, cancelled)
        // Decimal Mbps over the complete HTTP exchange, including protocol latency.
        return SpeedReading(1024 * 1024 * 8000.0 / down, payload.size * 8000.0 / up,
            (median / 1_000_000.0).roundToInt())
    }
}
