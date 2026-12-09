package com.kejipad.app

import com.kejipad.app.model.AppSettings
import com.kejipad.app.remotecam.RemoteCameraClient
import com.kejipad.remotecam.protocol.CompanionHttpServer
import com.kejipad.remotecam.protocol.RemoteCameraProtocol
import com.kejipad.remotecam.protocol.RemoteCaptureSessionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteCameraClientTest {

    @Test
    fun appDefaultsSelectExplicitWifiChannel() {
        val defaults = AppSettings()
        assertEquals(RemoteCameraProtocol.DEFAULT_HTTP_PORT, defaults.remoteCameraPort)
        assertEquals("wifi", defaults.remoteCameraMode)
    }

    @Test
    fun pingHttpTargetDiscoversLiveCompanionAndRejectsClosedPort() {
        val store = RemoteCaptureSessionStore(pinProvider = { "2468" })
        val server = CompanionHttpServer(
            requestedPort = 0,
            deviceNameProvider = { "红米测试机" },
            store = store
        )
        val port = server.start()
        try {
            val found = RemoteCameraClient.pingHttpTarget("127.0.0.1", port, "测试探针")
            assertNotNull(found)
            assertEquals("127.0.0.1", found!!.host)
            assertEquals(port, found.port)
            assertEquals("红米测试机", found.deviceName)
        } finally {
            server.stop()
        }

        val afterStop = RemoteCameraClient.pingHttpTarget("127.0.0.1", port, "测试探针")
        assertNull(afterStop)
    }
}
