package dev.daveenguyen.orbit

import org.junit.Assert.*
import org.junit.Test

class WorkspaceUrlsTest {
    @Test fun acceptsPairingFragmentsWithoutTreatingThemAsTheOrigin() {
        assertEquals("https://host.example", WorkspaceUrls.origin("https://host.example/pair?mode=remote#secret"))
        assertEquals("http://100.64.0.2:3773", WorkspaceUrls.origin("http://100.64.0.2:3773/"))
    }

    @Test fun refusesPrivilegedSchemesCredentialsAndInvalidPorts() {
        listOf("javascript:alert(1)", "file:///etc/passwd", "https://user:pass@host.example", "https://host:99999", "not a url")
            .forEach { assertNull(it, WorkspaceUrls.parse(it)) }
    }

    @Test fun normalizesOriginsWithoutLosingNondefaultPorts() {
        assertEquals("https://host.example", WorkspaceUrls.origin("HTTPS://HOST.EXAMPLE:443/path"))
        assertEquals("https://host.example:8443", WorkspaceUrls.origin("https://host.example:8443/path"))
        assertNotEquals(WorkspaceUrls.origin("https://host.example"), WorkspaceUrls.origin("http://host.example"))
    }
}
