package com.kejipad.app

import com.kejipad.app.model.AppSettings
import com.kejipad.app.remotecam.SecureLanBootstrap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteCameraClientTest {
    @Test
    fun defaultWifiModeDoesNotHaveAnAutomaticallyTrustedPeer() {
        val defaults = AppSettings()
        assertEquals("wifi", defaults.remoteCameraMode)
        assertEquals("", defaults.remoteCameraBtAddress)
        assertNull(SecureLanBootstrap.fromBondedBluetooth(null))
    }
}
