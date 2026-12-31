package br.com.edson.wifilimit.staging

import java.io.File
import java.net.Proxy
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.util.Base64
import javax.net.ssl.*
import org.junit.Assert.*
import org.junit.Test

class HttpsProbeTest {
    @Test fun noNetworkWhenDenied() {
        var opened = false
        val probe = SpeedProbe.https("https://127.0.0.1", { false }) { opened = true; error("unexpected") }
        assertThrows(IllegalStateException::class.java) { probe.measure() }
        assertFalse(opened)
        assertThrows(IllegalArgumentException::class.java) {
            SpeedProbe.https("http://127.0.0.1", { true }) { error("unexpected") }
        }
    }

    @Test fun trustedLoopbackOnly() {
        val lab = sequenceOf("../backend/speed/lab.mjs","backend/speed/lab.mjs").map(::File).first { it.isFile }
        val process = ProcessBuilder("node",lab.absolutePath).start()
        try {
            val (port, publicCert) = process.inputStream.bufferedReader().readLine().split(' ')
            val cert = CertificateFactory.getInstance("X.509")
                .generateCertificate(Base64.getDecoder().decode(publicCert).inputStream())
            val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
                load(null,null)
                setCertificateEntry("loopback",cert)
            }
            val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
            val ssl = SSLContext.getInstance("TLS").apply { init(null,trust.trustManagers,null) }
            val probe = SpeedProbe.https("https://127.0.0.1:$port", { true }) { url ->
                (url.openConnection(Proxy.NO_PROXY) as HttpsURLConnection).apply { sslSocketFactory = ssl.socketFactory }
            }
            val r = probe.measure()
            assertTrue(r.download > 0 && r.upload > 0 && r.ping >= 0)
            var checks = 0
            assertThrows(IllegalStateException::class.java) { probe.measure { ++checks > 3 } }
        } finally { process.destroy() }
    }
}
