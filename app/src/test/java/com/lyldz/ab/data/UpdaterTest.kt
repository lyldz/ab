package com.lyldz.ab.data

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference

class UpdaterTest {
    @Test fun versionComparison() {
        assertTrue(Updater.isNewer("v0.3.0", "0.2.0"))
        assertTrue(Updater.isNewer("0.2.1", "0.2.0"))
        assertTrue(Updater.isNewer("v1.0.0", "0.9.9"))
        assertFalse(Updater.isNewer("v0.2.0", "0.2.0"))
        assertFalse(Updater.isNewer("0.1.9", "0.2.0"))
        assertTrue(Updater.isNewer("0.10.0", "0.9.0")) // sayısal, metin sırası değil
    }

    @Test fun parsesLatestReleaseAndPicksApk() {
        val json = """{"tag_name":"v0.3.0","body":"## [0.3.0]\n### Added\n- **Yeni:** bir şey\n- ikinci","assets":[
            {"name":"notes.txt","browser_download_url":"https://github.com/lyldz/ab/releases/download/v0.3.0/notes.txt","size":5},
            {"name":"app-release.apk","browser_download_url":"https://github.com/lyldz/ab/releases/download/v0.3.0/app-release.apk","size":8048136}]}"""
        val info = Updater.parseRelease(json)!!
        assertEquals("v0.3.0", info.version)
        assertEquals("https://github.com/lyldz/ab/releases/download/v0.3.0/app-release.apk", info.downloadUrl)
        assertEquals(8048136L, info.sizeBytes)
        assertEquals("• Yeni: bir şey\n• ikinci", info.notes)
    }

    @Test fun picksShaAssetAndRejectsUntrustedHosts() {
        val base = "https://github.com/lyldz/ab/releases/download/v0.3.1/"
        val json = """{"tag_name":"v0.3.1","assets":[
            {"name":"app-release.apk","browser_download_url":"${base}app-release.apk","size":1},
            {"name":"app-release.apk.sha256","browser_download_url":"${base}app-release.apk.sha256","size":90}]}"""
        assertEquals("${base}app-release.apk.sha256", Updater.parseRelease(json)!!.sha256Url)
        val evil = """{"tag_name":"v9","assets":[{"name":"x.apk","browser_download_url":"https://evil.example/x.apk","size":1}]}"""
        assertNull(Updater.parseRelease(evil))
        val evilSha = """{"tag_name":"v1","assets":[
            {"name":"app-release.apk","browser_download_url":"${base}app-release.apk","size":1},
            {"name":"app-release.apk.sha256","browser_download_url":"https://evil.example/app-release.apk.sha256"}]}"""
        assertNull(Updater.parseRelease(evilSha)!!.sha256Url)
        assertTrue(Updater.isTrustedUrl(base + "a.apk"))
        assertTrue(Updater.isTrustedUrl("https://github.com:443/lyldz/ab/releases/download/v1/a.apk"))
        assertFalse(Updater.isTrustedUrl("http://github.com/lyldz/ab/releases/download/v1/a.apk"))
        assertFalse(Updater.isTrustedUrl("https://github.com/other/ab/releases/download/v1/a.apk"))
        assertFalse(Updater.isTrustedUrl(base + "a.apk?x=1"))
        assertFalse(Updater.isTrustedUrl(base + "a.apk#x"))
        assertFalse(Updater.isTrustedUrl("https://github.com.evil/lyldz/ab/releases/download/v1/a.apk"))
        assertFalse(Updater.isTrustedUrl("https://github.com@evil.example/lyldz/ab/releases/download/v1/a.apk"))
        assertFalse(Updater.isTrustedUrl("https://github.com/lyldz/ab/releases/download/v1/../evil.apk"))
        assertFalse(Updater.isTrustedUrl("https://github.com/lyldz/ab/releases/latest"))
        assertFalse(Updater.isTrustedUrl("https://github.com:8443/lyldz/ab/releases/download/v1/a.apk"))
        assertTrue(Updater.isAllowedRedirectHost("github.com"))
        assertTrue(Updater.isAllowedRedirectHost("objects.githubusercontent.com"))
        assertTrue(Updater.isAllowedRedirectHost("release-assets.githubusercontent.com"))
        assertTrue(Updater.isAllowedRedirectHost("api.github.com"))
        assertFalse(Updater.isAllowedRedirectHost("evil.example"))
        assertFalse(Updater.isAllowedRedirectHost(null))
    }

    @Test fun parsesSha256Sum() {
        val h = "a".repeat(64)
        assertEquals(h, Updater.parseSha256("$h  app-release.apk\n"))
        assertEquals(h, Updater.parseSha256(h.uppercase()))
        assertNull(Updater.parseSha256("not a hash"))
        assertNull(Updater.parseSha256("abc  file"))
    }

    @Test fun noApkOrBadJsonGivesNull() {
        assertNull(Updater.parseRelease("""{"tag_name":"v1","assets":[]}"""))
        assertNull(Updater.parseRelease("not json"))
    }

    @Test fun signatureValidationFailsForMissingOrMismatchedCertificates() {
        assertFalse(Updater.signingCertificatesMatch(null, setOf("own")))
        assertFalse(Updater.signingCertificatesMatch(emptySet(), setOf("own")))
        assertFalse(Updater.signingCertificatesMatch(setOf("apk"), setOf("own")))
        assertFalse(Updater.signingCertificatesMatch(setOf("apk"), null))
        assertTrue(Updater.signingCertificatesMatch(setOf("same"), setOf("same")))
    }

    @Test fun fetchLatestSendsAcceptHeaderBeforeConnectAndParsesRelease() {
        val seenAccept = AtomicReference<String?>(null)
        val seenUserAgent = AtomicReference<String?>(null)
        val base = "https://github.com/lyldz/ab/releases/download/v0.6.5/"
        val payload = """{"tag_name":"v0.6.5","body":"- **Fix:** updater header order","assets":[
            {"name":"app-release.apk","browser_download_url":"${base}app-release.apk","size":2809155},
            {"name":"app-release.apk.sha256","browser_download_url":"${base}app-release.apk.sha256","size":82}]}"""
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/releases/latest") { exchange ->
            seenAccept.set(exchange.requestHeaders.getFirst("Accept"))
            seenUserAgent.set(exchange.requestHeaders.getFirst("User-Agent"))
            val bytes = payload.toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/releases/latest"
            val info = runBlocking { Updater.fetchLatest(url) }
            assertNotNull(info)
            assertEquals("v0.6.5", info!!.version)
            assertEquals("${base}app-release.apk", info.downloadUrl)
            assertEquals("${base}app-release.apk.sha256", info.sha256Url)
            assertEquals("• Fix: updater header order", info.notes)
            assertEquals("application/vnd.github+json", seenAccept.get())
            assertEquals(Updater.USER_AGENT, seenUserAgent.get())
        } finally {
            server.stop(0)
        }
    }

    @Test fun openAppliesHeadersBeforeConnectAcrossRedirects() {
        val recordedHeaders = CopyOnWriteArrayList<Pair<String?, String?>>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/start") { exchange ->
            recordedHeaders.add(
                exchange.requestHeaders.getFirst("Accept") to exchange.requestHeaders.getFirst("User-Agent"),
            )
            exchange.responseHeaders.add("Location", "/final")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.createContext("/final") { exchange ->
            recordedHeaders.add(
                exchange.requestHeaders.getFirst("Accept") to exchange.requestHeaders.getFirst("User-Agent"),
            )
            val bytes = "ok".toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val port = server.address.port
            val conn = Updater.open(
                url = "http://127.0.0.1:$port/start",
                timeout = 5000,
                headers = mapOf("Accept" to "application/vnd.github+json"),
                isAllowedRedirect = { it.host == "127.0.0.1" && it.port == port },
            )
            try {
                assertEquals(200, conn.responseCode)
                assertEquals("ok", conn.inputStream.bufferedReader().use { it.readText() })
            } finally {
                conn.disconnect()
            }
            assertEquals(
                listOf(
                    "application/vnd.github+json" to Updater.USER_AGENT,
                    "application/vnd.github+json" to Updater.USER_AGENT,
                ),
                recordedHeaders.toList(),
            )
        } finally {
            server.stop(0)
        }
    }

    @Test fun openRejectsUntrustedRedirectByDefault() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/start") { exchange ->
            exchange.responseHeaders.add("Location", "/final")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/start"
            try {
                val conn = Updater.open(url, 5000)
                conn.disconnect()
                fail("Expected IOException for untrusted redirect")
            } catch (e: IOException) {
                assertEquals("Untrusted redirect host", e.message)
            }
        } finally {
            server.stop(0)
        }
    }

    @Test fun fetchLatestRethrowsCancellationException() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/start") { exchange ->
            exchange.responseHeaders.add("Location", "/final")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/start"
            try {
                runBlocking {
                    Updater.fetchLatest(url) { throw CancellationException("cancelled") }
                }
                fail("Expected CancellationException to propagate")
            } catch (e: CancellationException) {
                assertEquals("cancelled", e.message)
            }
        } finally {
            server.stop(0)
        }
    }
}
