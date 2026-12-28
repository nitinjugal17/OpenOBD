package com.example.openobd.data.fogvision

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import com.example.openobd.domain.fogvision.FogVisionCameraChoice

/**
 * Enumerates every Camera2 lens available on the device — built-in Back, Front,
 * auxiliary/ultrawide lenses, AND any kernel/HAL-exposed External USB camera
 * (`LENS_FACING_EXTERNAL`).
 */
object FogVisionCameraCatalog {

    fun listCameras(context: Context): List<FogVisionCameraChoice> {
        val manager = context.getSystemService(CameraManager::class.java) ?: return emptyList()
        val ids = runCatching { manager.cameraIdList }.getOrDefault(emptyArray())
        val raw = ids.mapNotNull { id ->
            runCatching {
                val chars = manager.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                val sensorOrient = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
                val isExternal = facing == CameraMetadata.LENS_FACING_EXTERNAL
                val isFront = facing == CameraMetadata.LENS_FACING_FRONT
                val facingLabel = when (facing) {
                    CameraMetadata.LENS_FACING_BACK -> "Back"
                    CameraMetadata.LENS_FACING_FRONT -> "Front"
                    CameraMetadata.LENS_FACING_EXTERNAL -> "External USB"
                    else -> "Camera"
                }
                val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                val flHint = focalLengths?.firstOrNull()?.let { String.format(java.util.Locale.US, "%.1fmm", it) }
                FogVisionCameraChoice(
                    id = id,
                    label = if (flHint != null) "$facingLabel #$id ($flHint)" else "$facingLabel #$id",
                    facingLabel = facingLabel,
                    sensorOrientationDeg = sensorOrient,
                    isExternal = isExternal,
                    isFront = isFront,
                )
            }.getOrNull()
        }
        return raw.sortedWith(
            compareByDescending<FogVisionCameraChoice> { it.isExternal }
                .thenBy { it.isFront }
                .thenBy { it.id },
        )
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun buildSelectorForId(cameraId: String?): CameraSelector? {
        if (cameraId.isNullOrBlank()) return null
        return CameraSelector.Builder()
            .addCameraFilter { infos ->
                infos.filter { info ->
                    runCatching { Camera2CameraInfo.from(info).cameraId == cameraId }.getOrDefault(false)
                }
            }
            .build()
    }
}
