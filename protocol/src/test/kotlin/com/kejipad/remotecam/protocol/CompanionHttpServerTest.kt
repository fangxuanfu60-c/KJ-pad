package com.kejipad.remotecam.protocol

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

class CompanionHttpServerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun lateCameraResultsCannotReviveOrOverwriteRequests() {
        var now = 100L
        val store = RemoteCaptureSessionStore(pinProvider = { "5678" }, clockMillis = { now }, ttlMillis = 1000)
        fun request() = store.createRequest("5678", "pad", "math", "").getOrThrow().requestId
        fun photo() = tempFolder.newFile().apply { writeText("image") }
        val first = request()
        assertNull(store.completeWithImageFile(first, photo(), now))
        store.approveRequest(first)
        now += 1001
        assertNull(store.completeWithImageFile(first, photo(), now))
        assertEquals(RemoteCaptureState.EXPIRED, store.getSession(first)?.state)
        val second = request()
        store.approveRequest(second)
        store.cancelFromClient(second, "5678")
        assertNull(store.completeWithImageFile(second, photo(), now))
        assertEquals(RemoteCaptureState.CANCELLED, store.failRequest(second, "late")?.state)
        val third = request()
        store.approveRequest(third)
        val file = photo()
        assertEquals(RemoteCaptureState.READY, store.completeWithImageFile(third, file, now)?.state)
        assertNull(store.completeWithImageFile(third, file, now))
        assertTrue(file.exists())
        assertEquals(RemoteCaptureState.READY, store.failRequest(third, "late")?.state)
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    @Test
    fun pairingUriRoundTripAndBeaconParsing() {
        val uri = RemoteCameraProtocol.formatPairingUri("192.168.43.1", 37891, "4829")
        assertEquals("kejipad-cam://192.168.43.1:37891#4829", uri)

        val parsed = RemoteCameraProtocol.parsePairingInput(uri)
        assertNotNull(parsed)
        assertEquals("192.168.43.1", parsed!!.host)
        assertEquals(37891, parsed.port)
        assertEquals("4829", parsed.pin)

        val beacon = RemoteCameraProtocol.buildBeaconPayload("Xiaomi 14", 37891)
        val discovered = RemoteCameraProtocol.parseBeaconPayload(beacon, "192.168.1.25", "UDP组播")
        assertNotNull(discovered)
        assertEquals("192.168.1.25", discovered!!.host)
        assertEquals(37891, discovered.port)
        assertEquals("Xiaomi 14", discovered.deviceName)
    }

    @Test
    fun fullAuthorizedCaptureFlowStreamsBitExactBytesWithoutRecompression() {
        val incoming = mutableListOf<RemoteCaptureSession>()
        val store = RemoteCaptureSessionStore(
            pinProvider = { "7391" },
            onIncomingRequest = { incoming += it }
        )
        val server = CompanionHttpServer(
            requestedPort = 0,
            deviceNameProvider = { "测试小米手机" },
            store = store
        )
        val port = server.start()
        try {
            val base = "http://127.0.0.1:$port"

            // 1. Ping works without PIN
            client.newCall(Request.Builder().url("$base${RemoteCameraProtocol.PATH_PING}").build()).execute().use { resp ->
                assertEquals(200, resp.code)
                val obj = JSONObject(resp.body!!.string())
                assertEquals(RemoteCameraProtocol.APP_ID, obj.getString("app"))
                assertEquals("测试小米手机", obj.getString("deviceName"))
            }

            // 2. Wrong PIN rejected with 401
            val wrongPinReq = Request.Builder()
                .url("$base${RemoteCameraProtocol.PATH_VERIFY_PIN}")
                .post("""{"pin":"0000"}""".toRequestBody(jsonMedia))
                .build()
            client.newCall(wrongPinReq).execute().use { resp ->
                assertEquals(401, resp.code)
            }

            // 3. Correct PIN accepted
            val okPinReq = Request.Builder()
                .url("$base${RemoteCameraProtocol.PATH_VERIFY_PIN}")
                .post("""{"pin":"7391"}""".toRequestBody(jsonMedia))
                .build()
            client.newCall(okPinReq).execute().use { resp ->
                assertEquals(200, resp.code)
                assertTrue(JSONObject(resp.body!!.string()).getBoolean("ok"))
            }

            // 4. Create capture request -> starts strictly in pending_confirm
            store.phoneLocked = { true }
            val reqBody = JSONObject()
                .put("pin", "7391")
                .put("requesterName", "联想平板 TB371FC")
                .put("courseName", "高等数学")
                .put("note", "黑板右侧推导")
                .toString()
            val requestId: String
            client.newCall(
                Request.Builder()
                    .url("$base${RemoteCameraProtocol.PATH_CAPTURE_REQUEST}")
                    .post(reqBody.toRequestBody(jsonMedia))
                    .build()
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                val obj = JSONObject(resp.body!!.string())
                assertTrue(obj.getBoolean("phoneLocked"))
                assertEquals("pending_confirm", obj.getString("state"))
                requestId = obj.getString("requestId")
            }
            assertEquals(1, incoming.size)

            // 5. Image endpoint rejects early fetch with 409 before user approval
            client.newCall(
                Request.Builder()
                    .url("$base${RemoteCameraProtocol.PATH_CAPTURE_IMAGE}?requestId=$requestId&pin=7391")
                    .build()
            ).execute().use { resp ->
                assertEquals(409, resp.code)
            }

            // 6. Phone user approves -> capturing, then system camera writes raw JPEG file
            store.phoneLocked = { false }
            store.approveRequest(requestId)
            client.newCall(
                Request.Builder()
                    .url("$base${RemoteCameraProtocol.PATH_CAPTURE_STATUS}?requestId=$requestId&pin=7391")
                    .build()
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                val state = JSONObject(resp.body!!.string())
                assertFalse(state.getBoolean("phoneLocked"))
                assertEquals("capturing", state.getString("state"))
            }

            val rawJpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) +
                ByteArray(8192) { idx -> (idx % 251).toByte() } +
                byteArrayOf(0xFF.toByte(), 0xD9.toByte())
            val rawPhotoFile: File = tempFolder.newFile("IMG_classroom.jpg").apply {
                writeBytes(rawJpegBytes)
            }
            val takenWall = 1796270178000L
            store.completeWithImageFile(requestId, rawPhotoFile, takenWallMillis = takenWall)

            // 7. Tablet downloads raw JPEG bit-for-bit without re-compression
            client.newCall(
                Request.Builder()
                    .url("$base${RemoteCameraProtocol.PATH_CAPTURE_IMAGE}?requestId=$requestId&pin=7391")
                    .build()
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                assertEquals("image/jpeg", resp.header("Content-Type"))
                assertEquals(takenWall.toString(), resp.header(RemoteCameraProtocol.HEADER_TAKEN_MILLIS))
                val received = resp.body!!.bytes()
                assertArrayEquals(rawJpegBytes, received)
            }

            // 8. Ack cleans up temp file
            client.newCall(
                Request.Builder()
                    .url("$base${RemoteCameraProtocol.PATH_CAPTURE_ACK}")
                    .post(JSONObject().put("requestId", requestId).put("pin", "7391").toString().toRequestBody(jsonMedia))
                    .build()
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                assertTrue(JSONObject(resp.body!!.string()).getBoolean("ok"))
            }
            assertFalse(rawPhotoFile.exists())
        } finally {
            server.stop()
        }
    }

    @Test
    fun rejectedRequestCleansUpAndTransitionsCleanly() {
        val store = RemoteCaptureSessionStore(pinProvider = { "1234" })
        val session = store.createRequest("1234", "KeJiPad", "线代", "").getOrThrow()
        val rejected = store.rejectRequest(session.requestId)
        assertNotNull(rejected)
        assertEquals(RemoteCaptureState.REJECTED, rejected!!.state)
        assertNull(store.getSession("missing_id"))
    }

    @Test
    fun framedBluetoothRpcStreamsImageBytesToFileCleanly() {
        val store = RemoteCaptureSessionStore(pinProvider = { "5678" })
        val dispatcher = CompanionRpcDispatcher(
            deviceNameProvider = { "蓝牙测试手机" },
            store = store
        )

        fun rpc(meta: JSONObject, outTargetFile: File? = null): JSONObject {
            val reqBuf = java.io.ByteArrayOutputStream()
            FramedRpcCodec.writeFrame(reqBuf, meta)
            val parsedReq = FramedRpcCodec.readFrame(java.io.ByteArrayInputStream(reqBuf.toByteArray()))!!
            val respBuf = java.io.ByteArrayOutputStream()
            dispatcher.handleFrame(parsedReq.meta, respBuf)
            val respInp = java.io.ByteArrayInputStream(respBuf.toByteArray())
            return if (outTargetFile != null) {
                FramedRpcCodec.readFrameToFile(respInp, outTargetFile)!!
            } else {
                FramedRpcCodec.readFrame(respInp)!!.meta
            }
        }

        val ping = rpc(JSONObject().put("action", RemoteCameraProtocol.ACTION_PING))
        assertEquals(200, ping.getInt("status"))
        assertEquals("蓝牙测试手机", ping.getString("deviceName"))

        val created = rpc(
            JSONObject()
                .put("action", RemoteCameraProtocol.ACTION_CAPTURE_REQUEST)
                .put("pin", "5678")
                .put("courseName", "概率论")
        )
        assertEquals("pending_confirm", created.getString("state"))
        val requestId = created.getString("requestId")

        store.approveRequest(requestId)
        val payload = ByteArray(4096) { idx -> (idx * 7 % 253).toByte() }
        val srcFile = tempFolder.newFile("bt_raw.jpg").apply { writeBytes(payload) }
        store.completeWithImageFile(requestId, srcFile, takenWallMillis = 1796270999000L)

        val downloadedFile = tempFolder.newFile("bt_downloaded.jpg")
        val imgMeta = rpc(
            JSONObject()
                .put("action", RemoteCameraProtocol.ACTION_CAPTURE_IMAGE)
                .put("pin", "5678")
                .put("requestId", requestId),
            outTargetFile = downloadedFile
        )
        assertEquals(200, imgMeta.getInt("status"))
        assertEquals(1796270999000L, imgMeta.getLong("takenWallMillis"))
        assertArrayEquals(payload, downloadedFile.readBytes())

        val ack = rpc(
            JSONObject()
                .put("action", RemoteCameraProtocol.ACTION_CAPTURE_ACK)
                .put("pin", "5678")
                .put("requestId", requestId)
        )
        assertTrue(ack.getBoolean("ok"))
        assertFalse(srcFile.exists())
    }

    @Test
    fun pinRateLimitLocksAfterFiveFailuresAndRecoversAfterCooldown() {
        var now = 1_000_000L
        val store = RemoteCaptureSessionStore(
            pinProvider = { "A7K9M2" },
            clockMillis = { now }
        )
        repeat(4) {
            assertFalse(store.verifyPin("WRONG1"))
            assertEquals(0L, store.remainingPinLockSeconds())
        }
        assertFalse(store.verifyPin("WRONG1"))
        assertTrue(store.remainingPinLockSeconds() > 0L)

        // Even the correct PIN is rejected during lockout
        assertFalse(store.verifyPin("A7K9M2"))

        // Advance clock past 60s lockout
        now += RemoteCaptureSessionStore.PIN_LOCK_DURATION_MS + 1L
        assertEquals(0L, store.remainingPinLockSeconds())
        assertTrue(store.verifyPin("A7K9M2"))
    }
}
