package br.com.edson.wifilimit.staging

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test

class SpeedProbeTest {
    private fun server(mode: String, test: (SpeedProbe, AtomicInteger) -> Unit) {
        val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val count = AtomicInteger()
        http.createContext("/") { req ->
            req.use {
                count.incrementAndGet()
                when (req.requestURI.path) {
                    "/ping" -> {
                        if (mode == "slow") Thread.sleep(150)
                        if (mode == "redirect") req.responseHeaders.add("Location", "/download")
                        req.sendResponseHeaders(if (mode == "redirect") 302 else 204, -1)
                    }
                    "/download" -> {
                        val bytes = ByteArray(if (mode == "short") 100 else 1024 * 1024)
                        req.sendResponseHeaders(200, bytes.size.toLong())
                        req.responseBody.write(bytes)
                    }
                    "/upload" -> {
                        val size = req.requestBody.readBytes().size
                        if (req.requestMethod == "POST" && mode != "missing") {
                            req.responseHeaders.add("X-Received-Bytes", size.toString())
                        }
                        req.sendResponseHeaders(204, -1)
                    }
                    else -> req.sendResponseHeaders(404, -1)
                }
            }
        }
        http.start()
        try { test(SpeedProbe(http.address.port, if (mode == "slow") 40 else 3000), count) }
        finally { http.stop(0) }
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
