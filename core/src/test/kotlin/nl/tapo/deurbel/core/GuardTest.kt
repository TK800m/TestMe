package nl.tapo.deurbel.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger

class GuardTest {
    @Test fun lockoutBlocksAndUserCannotClearIt() {
        val h = "10.0.0.1"
        Guard.lockout(h, 600)
        try { Guard.check(h); fail() } catch (e: TapoException) { assertEquals(-40404, e.code); assertTrue(e.message!!.contains("Opnieuw proberen na")) }
        Guard.clear(h)
        assertNotNull(Guard.blockedUntil(h)) // device block stays
    }

    @Test fun authPauseCanBeClearedByUser() {
        val h = "10.0.0.2"
        Guard.authRefused(h)
        assertNotNull(Guard.blockedUntil(h))
        Guard.clear(h)
        assertNull(Guard.blockedUntil(h))
    }

    private fun readUntil(i: InputStream, d: String): String {
        val b = ByteArrayOutputStream()
        while (!b.toString().endsWith(d)) { val c = i.read(); if (c < 0) return b.toString(); b.write(c) }
        return b.toString()
    }

    /** A refused media login is tried once, then the app leaves the device alone. */
    @Test fun mediaPortTriesOnceThenPauses() {
        val server = ServerSocket(0)
        val connections = AtomicInteger()
        Thread {
            while (true) {
                val s = try { server.accept() } catch (e: Exception) { break }
                connections.incrementAndGet()
                s.use {
                    val i = BufferedInputStream(it.getInputStream())
                    readUntil(i, "\r\n\r\n")
                    it.getOutputStream().write(("HTTP/1.1 401 Unauthorized\r\nWWW-Authenticate: Digest realm=\"TP-Link IP-Camera\", " +
                        "qop=\"auth\", nonce=\"n\", opaque=\"o\", encrypt_type=\"3\"\r\nConnection: close\r\n\r\n").toByteArray())
                    // keep answering 401 if the client authenticates on the same socket
                    readUntil(i, "\r\n\r\n")
                    it.getOutputStream().write("HTTP/1.1 401 Unauthorized\r\n\r\n".toByteArray())
                }
            }
        }.apply { isDaemon = true; start() }
        Guard.clear("127.0.0.1")
        val m = MediaSession("127.0.0.1", "pw", preferSha256 = true, port = server.localPort)
        try { m.start(); fail() } catch (e: Exception) { assertTrue(e.message!!.contains("401")) }
        val afterFirst = connections.get()
        val m2 = MediaSession("127.0.0.1", "pw", preferSha256 = true, port = server.localPort)
        try { m2.start(); fail() } catch (e: TapoException) { assertEquals(-40404, e.code) }
        assertEquals(afterFirst, connections.get())
        assertTrue(afterFirst <= 2)
        Guard.clear("127.0.0.1")
        server.close()
    }
}
