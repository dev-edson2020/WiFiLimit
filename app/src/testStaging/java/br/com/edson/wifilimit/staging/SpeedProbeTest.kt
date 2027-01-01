package br.com.edson.wifilimit.staging

import java.net.ServerSocket
import kotlin.concurrent.thread
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test

class SpeedProbeTest {
    private fun server(mode: String, test: (SpeedProbe, AtomicInteger) -> Unit) {
        val http = ServerSocket().apply { bind(InetSocketAddress("127.0.0.1", 0)) }
        val count = AtomicInteger()
        val worker = thread(isDaemon = true) {
            try {
                while (!http.isClosed) http.accept().use { socket ->
                    socket.soTimeout = 3000
                    val input = java.io.DataInputStream(socket.getInputStream().buffered())
                    @Suppress("DEPRECATION")
                    fun line() = input.readLine() ?: throw java.io.EOFException()
                    val request = line()
                    var size = 0
                    while (true) {
                        val header = line()
                        if (header.isEmpty()) break
                        if (header.startsWith("Content-Length:", true)) size = header.substringAfter(':').trim().toInt()
                    }
                    require(size in 0..262144)
                    input.readFully(ByteArray(size))
                    count.incrementAndGet()
                    val download = request.startsWith("GET /download ")
                    val upload = request.startsWith("POST /upload ")
                    if (mode == "slow") Thread.sleep(150)
                    val bytes = ByteArray(if (!download) 0 else if (mode == "short") 100 else 1048576)
                    val status = when {
                        mode == "redirect" -> "302 Found\r\nLocation: /download"
                        download -> "200 OK"
                        else -> "204 No Content"
                    }
                    val ack = if (upload && mode != "missing") "X-Received-Bytes: $size\r\n" else ""
                    val response = "HTTP/1.1 $status\r\nConnection: close\r\n${ack}Content-Length: ${bytes.size}\r\n\r\n"
                    socket.getOutputStream().apply { write(response.toByteArray()); write(bytes); flush() }
                }
            } catch (e: java.io.IOException) { if (!http.isClosed && mode != "slow") throw e }
        }
        try { test(SpeedProbe(http.localPort, if (mode == "slow") 40 else 3000), count) }
        finally { http.close(); worker.join(3500) }
    }

    @Test fun lostRouteWhileOpeningNeverSendsRequest() {
        var permitted = true
        var requests = 0
        var released = false
        val probe = SpeedProbe.https("https://example.invalid", { permitted }) { url ->
            permitted = false
            object : javax.net.ssl.HttpsURLConnection(url) {
                override fun connect() { requests++ }
                override fun getResponseCode(): Int { requests++; return 204 }
                override fun disconnect() { released = true }
                override fun usingProxy() = false
                override fun getCipherSuite() = "fixture"
                override fun getLocalCertificates() = null
                override fun getServerCertificates() = emptyArray<java.security.cert.Certificate>()
            }
        }
        assertThrows(IllegalStateException::class.java) { probe.measure() }
        assertTrue(released)
        assertEquals(0, requests)
    }

    @Test fun forbiddenRouteAndInvalidOriginsNeverOpen() {
        val open: (java.net.URL) -> javax.net.ssl.HttpsURLConnection = { throw AssertionError() }
        for (origin in listOf("http://example.invalid","https://example.invalid/path","https://example.invalid?q")) {
            assertThrows(IllegalArgumentException::class.java) { SpeedProbe.https(origin, { true }, open) }
        }
        assertThrows(IllegalStateException::class.java) {
            SpeedProbe.https("https://example.invalid", { false }, open).measure()
        }
    }

    @Test fun measuresOnlyCompleteTransfers() = server("ok") { probe, calls ->
        val result = probe.measure()
        assertTrue(result.download > 0 && result.upload > 0 && result.ping >= 0)
        assertEquals(5, calls.get())
    }
    @Test fun rejectsPartialResponsesAndTimeouts() {
        for (mode in listOf("redirect","short","missing","slow")) server(mode) { probe, calls ->
            assertTrue(mode, runCatching { probe.measure() }.isFailure)
            if (mode == "redirect") assertEquals(1, calls.get())
        }
    }
    @Test fun cancellationDoesNotStartTransfer() = server("ok") { probe, calls ->
        assertTrue(runCatching { probe.measure { true } }.isFailure)
        assertEquals(0,calls.get())
    }
}
