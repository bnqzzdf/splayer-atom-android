package org.splayer.atom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerAddressTest {
    @Test fun lan() {
        assertEquals("http://192.168.1.2:8080", serverAddress(" 192.168.1.2:8080 "))
        assertEquals("http://[::1]:80", serverAddress("[::1]:80"))
        assertEquals("http://atom", serverAddress("atom"))
    }

    @Test fun preservesRoute() {
        assertEquals("https://atom.local:8443/app?q=1#/home",
            serverAddress("HTTPS://atom.local:8443/app?q=1#/home"))
    }

    @Test fun rejectsInvalid() {
        listOf("", "https://", "file:///tmp", "ftp://atom", "javascript:alert(1)",
            "user:pwd@host", "host:", "host:0", "host:65536", "a b", "http://:80")
            .forEach { assertNull(it, serverAddress(it)) }
    }
}
