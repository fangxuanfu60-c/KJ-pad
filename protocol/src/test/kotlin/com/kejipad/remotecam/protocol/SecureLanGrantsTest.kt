package com.kejipad.remotecam.protocol

import org.junit.Assert.*
import org.junit.Test

class SecureLanGrantsTest {
    @Test fun distinctBondedPeersReceiveDistinctScopedRotatableCredentials() {
        var now = 0L
        val grants = SecureLanGrants { now }
        val first = grants.issueForBondedPeer("synthetic-peer-a")
        val other = grants.issueForBondedPeer("synthetic-peer-b")
        assertNotEquals(first, other)
        assertTrue(first.matches(Regex("[0-9a-f]{64}")))
        assertEquals(first, grants.issueForBondedPeer("synthetic-peer-a"))
        assertNull(grants.authorizeHeader("Bearer 0000"))
        assertNull(grants.authorizeHeader(first))
        val grant = grants.authorizeHeader("Bearer $first")
        assertNotNull(grant)
        assertFalse(grant!!.owns("unissued"))
        now = 15L * 60L * 1_000_000_000L
        assertNull(grants.authorizeHeader("Bearer $first"))
        val replacement = grants.issueForBondedPeer("synthetic-peer-a")
        assertNotEquals(first, replacement)
        assertNotNull(grants.authorizeHeader("Bearer $replacement"))
        grants.revokeAll()
        assertNull(grants.authorizeHeader("Bearer $replacement"))
    }
}
