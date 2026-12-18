package com.kejipad.companion

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import androidx.core.content.ContextCompat
import com.kejipad.remotecam.protocol.CompanionRpcDispatcher
import com.kejipad.remotecam.protocol.FramedRpcCodec
import com.kejipad.remotecam.protocol.RemoteCameraProtocol
import com.kejipad.remotecam.protocol.RemoteCaptureSessionStore
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class BluetoothServerStatus(
    val listening: Boolean,
    val adapterEnabled: Boolean,
    val missingPermission: Boolean,
    val error: String = ""
)

/**
 * Classic Bluetooth RFCOMM companion listener.
 * Allows tablet to reach the phone even when Campus Wi-Fi isolates clients or blocks mDNS.
 */
class BluetoothCompanionServer(
    private val context: Context,
    private val deviceNameProvider: () -> String,
    private val store: RemoteCaptureSessionStore,
    private val onStatusChanged: (BluetoothServerStatus) -> Unit,
    private val lanBootstrap: (String) -> org.json.JSONObject? = { null }
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: BluetoothServerSocket? = null
    private var acceptThread: Thread? = null
    private var clientPool: ExecutorService? = null

    private val dispatcher = CompanionRpcDispatcher(
        deviceNameProvider = deviceNameProvider,
        store = store,
        imagePreparer = { rawFile -> prepareBluetoothTransferFile(rawFile) },
        lanBootstrap = lanBootstrap
    )

    fun start(): BluetoothServerStatus {
        stop()
        val adapter = getBluetoothAdapter(context)
        if (adapter == null) {
            return BluetoothServerStatus(listening = false, adapterEnabled = false, missingPermission = false, error = "设备无蓝牙硬件")
                .also(onStatusChanged)
        }
        if (!hasBluetoothConnectPermission(context)) {
            return BluetoothServerStatus(listening = false, adapterEnabled = adapter.isEnabled, missingPermission = true)
                .also(onStatusChanged)
        }
        if (!adapter.isEnabled) {
            return BluetoothServerStatus(listening = false, adapterEnabled = false, missingPermission = false, error = "手机蓝牙未开启")
                .also(onStatusChanged)
        }

        return try {
            val uuid = UUID.fromString(RemoteCameraProtocol.BLUETOOTH_SERVICE_UUID)
            @Suppress("MissingPermission")
            val ss = adapter.listenUsingRfcommWithServiceRecord(RemoteCameraProtocol.BLUETOOTH_SERVICE_NAME, uuid)
            serverSocket = ss
            running.set(true)
            val pool = Executors.newCachedThreadPool { r ->
                Thread(r, "KeJiCam-BtClient").apply { isDaemon = true }
            }
            clientPool = pool
            acceptThread = Thread({
                var activeSs: BluetoothServerSocket = ss
                while (running.get()) {
                    val sock: BluetoothSocket = try {
                        activeSs.accept()
                    } catch (acceptErr: Throwable) {
                        if (!running.get()) break
                        runCatching { activeSs.close() }
                        try {
                            Thread.sleep(1000L)
                        } catch (_: InterruptedException) {
                            break
                        }
                        if (!running.get()) break
                        val currentAdapter = getBluetoothAdapter(context)
                        if (currentAdapter == null || !currentAdapter.isEnabled || !hasBluetoothConnectPermission(context)) {
                            onStatusChanged(
                                BluetoothServerStatus(
                                    listening = false,
                                    adapterEnabled = currentAdapter?.isEnabled == true,
                                    missingPermission = currentAdapter != null && !hasBluetoothConnectPermission(context),
                                    error = acceptErr.message ?: "蓝牙监听已中断"
                                )
                            )
                            break
                        }
                        val reopened = try {
                            @Suppress("MissingPermission")
                            currentAdapter.listenUsingRfcommWithServiceRecord(
                                RemoteCameraProtocol.BLUETOOTH_SERVICE_NAME,
                                uuid
                            )
                        } catch (reopenErr: Throwable) {
                            onStatusChanged(
                                BluetoothServerStatus(
                                    listening = false,
                                    adapterEnabled = currentAdapter.isEnabled,
                                    missingPermission = false,
                                    error = reopenErr.message ?: "蓝牙监听重建失败"
                                )
                            )
                            break
                        }
                        serverSocket = reopened
                        activeSs = reopened
                        onStatusChanged(BluetoothServerStatus(listening = true, adapterEnabled = true, missingPermission = false))
                        continue
                    }
                    pool.execute { handleBluetoothClient(sock) }
                }
            }, "KeJiCam-BtAccept").apply {
                isDaemon = true
                start()
            }
            BluetoothServerStatus(listening = true, adapterEnabled = true, missingPermission = false)
                .also(onStatusChanged)
        } catch (t: Throwable) {
            stop()
            BluetoothServerStatus(
                listening = false,
                adapterEnabled = adapter.isEnabled,
                missingPermission = false,
                error = t.message ?: "蓝牙监听启动失败"
            ).also(onStatusChanged)
        }
    }

    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { acceptThread?.interrupt() }
        acceptThread = null
        runCatching { clientPool?.shutdownNow() }
        clientPool = null
    }

    @Suppress("MissingPermission")
    private fun handleBluetoothClient(socket: BluetoothSocket) {
        socket.use { sock ->
            if (sock.remoteDevice.bondState != android.bluetooth.BluetoothDevice.BOND_BONDED) return
            val bondedPeerId = sock.remoteDevice.address
            val inp = BufferedInputStream(sock.inputStream, 16 * 1024)
            val out = BufferedOutputStream(sock.outputStream, 16 * 1024)
            while (running.get()) {
                val frame = try {
                    FramedRpcCodec.readFrame(inp) ?: break
                } catch (_: Throwable) {
                    break
                }
                try {
                    dispatcher.handleFrame(frame.meta, out, bondedPeerId)
                } catch (_: Throwable) {
                    break
                }
            }
        }
    }

    /**
     * Only triggered over Classic Bluetooth when fast mode is enabled AND original file is > 1.4 MB.
     * Scales to max 2400px @ JPEG q90 (~0.8-1.2 MB) so Bluetooth transfers in ~4-6s instead of ~25s
     * without sacrificing VLM OCR readability. Wi-Fi/Hotspot HTTP always streams raw original file.
     */
    private fun prepareBluetoothTransferFile(rawFile: File): File {
        if (!CompanionPrefs.isBluetoothFastMode(context)) return rawFile
        if (!rawFile.exists() || rawFile.length() <= 1_400_000L) return rawFile

        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(rawFile.absolutePath, bounds)
            val maxSide = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            val orientation = runCatching {
                ExifInterface(rawFile.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            if (maxSide <= 2400 && orientation == ExifInterface.ORIENTATION_NORMAL && rawFile.length() <= 1_800_000L) {
                return rawFile
            }

            var sample = 1
            while (maxSide / (sample * 2) >= 2400) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val rawBmp = BitmapFactory.decodeFile(rawFile.absolutePath, decodeOpts) ?: return rawFile
            val oriented = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> rotateBitmap(rawBmp, 90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> rotateBitmap(rawBmp, 180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> rotateBitmap(rawBmp, 270f)
                else -> rawBmp
            }
            val scaled = if (maxOf(oriented.width, oriented.height) > 2400) {
                val scale = 2400f / maxOf(oriented.width, oriented.height).toFloat()
                Bitmap.createScaledBitmap(
                    oriented,
                    (oriented.width * scale).toInt().coerceAtLeast(1),
                    (oriented.height * scale).toInt().coerceAtLeast(1),
                    true
                ).also { if (it !== oriented) oriented.recycle() }
            } else {
                oriented
            }

            val outDir = File(context.cacheDir, "bt_fast_tmp").apply { mkdirs() }
            val outFile = File(outDir, "bt_${rawFile.nameWithoutExtension}.jpg")
            try {
                FileOutputStream(outFile).use { fos ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                }
            } finally {
                scaled.recycle()
            }
            if (outFile.exists() && outFile.length() in 1024L until rawFile.length()) outFile else {
                runCatching { outFile.delete() }
                rawFile
            }
        }.getOrDefault(rawFile)
    }

    private fun rotateBitmap(bmp: Bitmap, degrees: Float): Bitmap {
        val m = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true).also {
            if (it !== bmp) bmp.recycle()
        }
    }

    companion object {
        fun hasBluetoothConnectPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun getBluetoothAdapter(context: Context): BluetoothAdapter? {
            val mgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            return mgr?.adapter
        }
    }
}
