package com.kejipad.remotecam.protocol

import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Shared LAN / hotspot protocol constants and JSON codecs between KeJiPad tablet (:app)
 * and KeJiPad Camera Companion phone app (:companion).
 */
object RemoteCameraProtocol {
    const val APP_ID = "kejipad-companion"
    const val PROTOCOL_VERSION = 1

    const val DEFAULT_HTTP_PORT = 37891
    const val NSD_SERVICE_TYPE = "_kejipadcam._tcp."
    const val NSD_SERVICE_NAME_PREFIX = "KeJiCam-"
    const val UDP_DISCOVERY_PORT = 53319
    const val UDP_MULTICAST_GROUP = "224.0.0.167"
    const val BLUETOOTH_SERVICE_UUID = "9b2a4f10-7c3d-4e5a-9a11-4b8c7d2e0101"
    const val BLUETOOTH_SERVICE_NAME = "KeJiPadCameraCompanion"
    const val DEFAULT_PIN_LENGTH = 4

    const val ACTION_PING = "ping"
    const val ACTION_VERIFY_PIN = "verify_pin"
    const val ACTION_CAPTURE_REQUEST = "capture_request"
    const val ACTION_CAPTURE_STATUS = "capture_status"
    const val ACTION_CAPTURE_CANCEL = "capture_cancel"
    const val ACTION_CAPTURE_IMAGE = "capture_image"
    const val ACTION_CAPTURE_ACK = "capture_ack"

    const val PATH_PING = "/ping"
    const val PATH_VERIFY_PIN = "/api/v1/verify-pin"
    const val PATH_CAPTURE_REQUEST = "/api/v1/capture/request"
    const val PATH_CAPTURE_STATUS = "/api/v1/capture/status"
    const val PATH_CAPTURE_CANCEL = "/api/v1/capture/cancel"
    const val PATH_CAPTURE_IMAGE = "/api/v1/capture/image"
    const val PATH_CAPTURE_ACK = "/api/v1/capture/ack"

    const val HEADER_TAKEN_MILLIS = "X-Capture-Taken-Millis"
    const val HEADER_ORIGINAL_FILENAME = "X-Capture-Filename"
    const val HEADER_DEVICE_NAME = "X-Companion-Device"

    const val DEFAULT_REQUEST_TTL_MS = 180_000L

    fun formatPairingUri(host: String, port: Int, pin: String): String {
        val h = host.trim()
        val p = pin.trim()
        return if (p.isBlank()) "kejipad-cam://$h:$port" else "kejipad-cam://$h:$port#$p"
    }

    fun parsePairingInput(rawInput: String): ParsedPairingTarget? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null

        var body = trimmed
        var pin = ""

        val hashIdx = body.indexOf('#')
        if (hashIdx >= 0) {
            pin = body.substring(hashIdx + 1).trim()
            body = body.substring(0, hashIdx).trim()
        }

        val schemeSep = body.indexOf("://")
        if (schemeSep >= 0) {
            body = body.substring(schemeSep + 3)
        }
        body = body.substringBefore('/').trim()
        if (body.isBlank()) return null

        val lastColon = body.lastIndexOf(':')
        val host: String
        val port: Int
        if (lastColon > 0 && body.indexOf(':') == lastColon) {
            host = body.substring(0, lastColon).trim()
            port = body.substring(lastColon + 1).trim().toIntOrNull()?.takeIf { it in 1..65535 }
                ?: DEFAULT_HTTP_PORT
        } else {
            host = body
            port = DEFAULT_HTTP_PORT
        }
        if (host.isBlank() || host.any { it.isWhitespace() }) return null
        return ParsedPairingTarget(host = host, port = port, pin = pin)
    }

    fun buildBeaconPayload(deviceName: String, httpPort: Int, deviceId: String = ""): String {
        return JSONObject().apply {
            put("app", APP_ID)
            put("version", PROTOCOL_VERSION)
            put("deviceName", deviceName.trim().ifBlank { "手机副摄" })
            put("port", httpPort)
            if (deviceId.isNotBlank()) put("deviceId", deviceId)
        }.toString()
    }

    fun parseBeaconPayload(rawJson: String, senderIp: String, viaLabel: String = "局域网广播"): DiscoveredRemoteCamera? {
        return runCatching {
            val obj = JSONObject(rawJson)
            if (obj.optString("app") != APP_ID) return null
            val port = obj.optInt("port", DEFAULT_HTTP_PORT)
            if (port !in 1..65535) return null
            val name = obj.optString("deviceName", "手机副摄").trim().ifBlank { "手机副摄" }
            val host = senderIp.trim()
            if (host.isBlank()) return null
            DiscoveredRemoteCamera(
                host = host,
                port = port,
                deviceName = name,
                viaLabel = viaLabel
            )
        }.getOrNull()
    }

    fun urlEncode(v: String): String = URLEncoder.encode(v, StandardCharsets.UTF_8.name())

    fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        rawQuery.split('&').forEach { pair ->
            if (pair.isBlank()) return@forEach
            val idx = pair.indexOf('=')
            val key = if (idx >= 0) pair.substring(0, idx) else pair
            val rawVal = if (idx >= 0) pair.substring(idx + 1) else ""
            val decodedKey = runCatching { URLDecoder.decode(key, StandardCharsets.UTF_8.name()) }.getOrDefault(key)
            val decodedVal = runCatching { URLDecoder.decode(rawVal, StandardCharsets.UTF_8.name()) }.getOrDefault(rawVal)
            if (decodedKey.isNotBlank()) out[decodedKey] = decodedVal
        }
        return out
    }
}

enum class RemoteCaptureState(val wireValue: String) {
    PENDING_CONFIRM("pending_confirm"),
    CAPTURING("capturing"),
    READY("ready"),
    REJECTED("rejected"),
    CANCELLED("cancelled"),
    FAILED("failed"),
    EXPIRED("expired");

    companion object {
        fun fromWire(raw: String): RemoteCaptureState =
            entries.firstOrNull { it.wireValue.equals(raw.trim(), ignoreCase = true) } ?: FAILED
    }
}

data class ParsedPairingTarget(
    val host: String,
    val port: Int,
    val pin: String
)

data class DiscoveredRemoteCamera(
    val host: String,
    val port: Int,
    val deviceName: String,
    val viaLabel: String
)
