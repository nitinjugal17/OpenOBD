package com.example.openobd.data.fogvision

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import android.os.Build
import android.view.Surface
import androidx.core.content.ContextCompat
import com.example.openobd.domain.fogvision.UsbCameraCatalog
import com.example.openobd.domain.fogvision.UsbCameraDeviceInfo
import com.example.openobd.domain.fogvision.UsbStreamModeOption
import com.mikimn.droiduvc.StreamFormat
import com.mikimn.droiduvc.StreamMode
import com.mikimn.droiduvc.UvcCamera
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Direct USB OTG UVC camera streaming session backed by `io.github.mikimn:droiduvc` (libuvc,
 * Apache 2.0, 16 KB ELF aligned). Works with USB webcams, dashcams, borescopes/endoscopes,
 * IR night-vision modules, and HDMI-to-USB capture dongles even when the Android kernel/HAL
 * does NOT expose `/dev/video*` to Camera2.
 *
 * Frames render straight into an Android `Surface(surfaceTexture)` backed by
 * `GL_TEXTURE_EXTERNAL_OES`, feeding Fog Vision's GLSL shaders zero-copy on the internal GPU.
 */
class UsbUvcCameraSession(
    private val context: Context,
    private val onDevicesChanged: (List<UsbCameraDeviceInfo>) -> Unit,
    private val onPermissionResult: (UsbCameraDeviceInfo?, Boolean) -> Unit,
) {
    private val usbManager: UsbManager? = context.getSystemService(UsbManager::class.java)
    private var receiverRegistered = false
    private val lock = Any()
    private var activeCamera: UvcCamera? = null
    private var activeConnection: UsbDeviceConnection? = null
    private var activeDeviceName: String? = null
    private var activeSurface: Surface? = null

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            val dev = extractUsbDevice(intent)
            when (intent.action) {
                ACTION_USB_CAM_PERMISSION -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    val info = dev?.let { toDeviceInfo(it) }
                    onDevicesChanged(listUvcDevices())
                    onPermissionResult(info, granted)
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                UsbManager.ACTION_USB_DEVICE_DETACHED, -> {
                    if (intent.action == UsbManager.ACTION_USB_DEVICE_DETACHED &&
                        dev != null && dev.deviceName == activeDeviceName
                    ) {
                        stopImmediate()
                    }
                    onDevicesChanged(listUvcDevices())
                }
            }
        }
    }

    fun register() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_CAM_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(
            context,
            usbReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true
        onDevicesChanged(listUvcDevices())
    }

    fun unregister() {
        stopImmediate()
        if (!receiverRegistered) return
        runCatching { context.unregisterReceiver(usbReceiver) }
        receiverRegistered = false
    }

    fun listUvcDevices(): List<UsbCameraDeviceInfo> {
        val mgr = usbManager ?: return emptyList()
        val list = runCatching { mgr.deviceList.values }.getOrDefault(emptyList())
        return list.mapNotNull { dev ->
            val ifClasses = (0 until dev.interfaceCount).map { dev.getInterface(it).interfaceClass }
            if (!UsbCameraCatalog.isUvcDevice(dev.deviceClass, ifClasses)) return@mapNotNull null
            toDeviceInfo(dev)
        }.sortedBy { it.displayName.lowercase(java.util.Locale.US) }
    }

    fun requestPermission(deviceName: String): Boolean {
        val mgr = usbManager ?: return false
        val dev = mgr.deviceList[deviceName] ?: return false
        if (runCatching { mgr.hasPermission(dev) }.getOrDefault(false)) {
            onPermissionResult(toDeviceInfo(dev), true)
            return true
        }
        // Explicit package required on Android 14+ when using FLAG_MUTABLE PendingIntent.
        val intent = Intent(ACTION_USB_CAM_PERMISSION).setPackage(context.packageName)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pi = PendingIntent.getBroadcast(context, dev.deviceName.hashCode(), intent, flags)
        runCatching { mgr.requestPermission(dev, pi) }
        return false
    }

    data class StartResult(
        val deviceInfo: UsbCameraDeviceInfo,
        val negotiatedMode: UsbStreamModeOption,
        val availableModes: List<UsbStreamModeOption>,
    )

    suspend fun startStream(
        deviceName: String,
        surface: Surface,
        preferredMode: UsbStreamModeOption? = null,
    ): Result<StartResult> = withContext(Dispatchers.IO) {
        stopBlocking()
        val mgr = usbManager
            ?: return@withContext Result.failure(IllegalStateException("USB Host manager unavailable on this device."))
        val dev = mgr.deviceList[deviceName]
            ?: return@withContext Result.failure(IllegalStateException("USB camera disconnected. Replug OTG cable and refresh."))
        if (!runCatching { mgr.hasPermission(dev) }.getOrDefault(false)) {
            return@withContext Result.failure(SecurityException("USB camera permission not granted yet. Tap Grant USB Access."))
        }
        val conn = runCatching { mgr.openDevice(dev) }.getOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Could not open USB device. Check OTG power hub and close other camera apps."))

        try {
            val uvc = UvcCamera.open(conn.fileDescriptor)
            val rawModes = runCatching { uvc.supportedModes() }.getOrDefault(emptyList())
            val renderableRaw = rawModes.filter { it.format.isRenderable }
            val modeOptions = renderableRaw.map { m ->
                UsbStreamModeOption(
                    width = m.width,
                    height = m.height,
                    fps = m.fps,
                    formatLabel = m.format.name,
                )
            }.distinctBy { "${it.width}x${it.height}@${it.fps}:${it.formatLabel}" }

            val chosenOption = preferredMode?.takeIf { pref ->
                modeOptions.any {
                    it.width == pref.width && it.height == pref.height &&
                        it.fps == pref.fps && it.formatLabel == pref.formatLabel
                }
            } ?: UsbCameraCatalog.pickBestMode(modeOptions)
                ?: UsbStreamModeOption(640, 480, 30, "MJPEG")

            val fmt = when (chosenOption.formatLabel.uppercase(java.util.Locale.US)) {
                "YUYV" -> StreamFormat.YUYV
                "MJPEG" -> StreamFormat.MJPEG
                else -> StreamFormat.MJPEG
            }
            val started: StreamMode = try {
                uvc.start(surface, chosenOption.width, chosenOption.height, chosenOption.fps, fmt)
            } catch (firstErr: Throwable) {
                // Fallback to universal 640×480@30 MJPEG/auto for cheap endoscopes & capture cards
                if (chosenOption.width != 640 || chosenOption.height != 480) {
                    uvc.start(surface, 640, 480, 30, null)
                } else {
                    throw firstErr
                }
            }

            val negotiated = UsbStreamModeOption(
                width = started.width,
                height = started.height,
                fps = started.fps,
                formatLabel = started.format.name,
            )
            synchronized(lock) {
                activeCamera = uvc
                activeConnection = conn
                activeDeviceName = deviceName
                activeSurface = surface
            }
            Result.success(
                StartResult(
                    deviceInfo = toDeviceInfo(dev),
                    negotiatedMode = negotiated,
                    availableModes = modeOptions,
                ),
            )
        } catch (ce: kotlinx.coroutines.CancellationException) {
            runCatching { conn.close() }
            throw ce
        } catch (ule: UnsatisfiedLinkError) {
            runCatching { conn.close() }
            Result.failure(
                IllegalStateException(
                    "Direct USB UVC native driver supports arm64-v8a / x86_64 only (${ule.message ?: "ABI unsupported"}). Use Camera2 External or Wi-Fi Camera on 32-bit devices.",
                ),
            )
        } catch (t: Throwable) {
            runCatching { conn.close() }
            Result.failure(
                IllegalStateException(
                    "USB UVC stream failed: ${t.message ?: t.javaClass.simpleName}. Check OTG power and try a lower resolution (640×480).",
                ),
            )
        }
    }

    suspend fun stop() = withContext(Dispatchers.IO) {
        stopBlocking()
    }

    fun stopImmediate() {
        val cam: UvcCamera?
        val conn: UsbDeviceConnection?
        synchronized(lock) {
            cam = activeCamera
            conn = activeConnection
            activeCamera = null
            activeConnection = null
            activeDeviceName = null
            activeSurface = null
        }
        if (cam != null || conn != null) {
            Thread({
                runCatching { cam?.stop() }
                runCatching { cam?.close() }
                runCatching { conn?.close() }
            }, "openobd-uvc-close").start()
        }
    }

    private fun stopBlocking() {
        val cam: UvcCamera?
        val conn: UsbDeviceConnection?
        synchronized(lock) {
            cam = activeCamera
            conn = activeConnection
            activeCamera = null
            activeConnection = null
            activeDeviceName = null
            activeSurface = null
        }
        runCatching { cam?.stop() }
        runCatching { cam?.close() }
        runCatching { conn?.close() }
    }

    private fun toDeviceInfo(dev: UsbDevice): UsbCameraDeviceInfo {
        val mgr = usbManager
        val ifClasses = (0 until dev.interfaceCount).map { dev.getInterface(it).interfaceClass }
        val isUvc = UsbCameraCatalog.isUvcDevice(dev.deviceClass, ifClasses)
        val hasPerm = mgr != null && runCatching { mgr.hasPermission(dev) }.getOrDefault(false)
        val name = UsbCameraCatalog.formatDisplayName(
            productName = runCatching { dev.productName }.getOrNull(),
            manufacturerName = runCatching { dev.manufacturerName }.getOrNull(),
            vendorId = dev.vendorId,
            productId = dev.productId,
        )
        val summary = if (ifClasses.contains(UsbCameraCatalog.USB_CLASS_VIDEO)) {
            "UVC Video Class · ${dev.interfaceCount} if"
        } else {
            "Class ${dev.deviceClass} · ${dev.interfaceCount} if"
        }
        return UsbCameraDeviceInfo(
            deviceName = dev.deviceName,
            displayName = name,
            vendorId = dev.vendorId,
            productId = dev.productId,
            isUvc = isUvc,
            hasPermission = hasPerm,
            interfaceSummary = summary,
        )
    }

    private fun extractUsbDevice(intent: Intent): UsbDevice? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }
    }.getOrNull()

    companion object {
        const val ACTION_USB_CAM_PERMISSION: String = "com.openobd.ai.USB_UVC_PERMISSION"
    }
}
