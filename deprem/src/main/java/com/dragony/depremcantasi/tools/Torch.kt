package com.dragony.depremcantasi.tools

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper

/** Kamera flaşını fener olarak açar. Kamera izni gerekmez. */
class Torch(ctx: Context, private val onChange: (Boolean) -> Unit) {
    private val cm = ctx.getSystemService(CameraManager::class.java)
    private val cameraId: String? = try {
        cm?.cameraIdList?.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    } catch (e: Exception) {
        null
    }

    var isOn = false
        private set

    val available: Boolean get() = cameraId != null

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(id: String, enabled: Boolean) {
            if (id == cameraId) {
                isOn = enabled
                onChange(enabled)
            }
        }
    }

    fun start() {
        try { cm?.registerTorchCallback(callback, Handler(Looper.getMainLooper())) } catch (e: Exception) { }
    }

    fun stop() {
        try { cm?.unregisterTorchCallback(callback) } catch (e: Exception) { }
    }

    /** Başarılıysa true döner. */
    fun set(on: Boolean): Boolean {
        val id = cameraId ?: return false
        return try {
            cm?.setTorchMode(id, on)
            isOn = on
            onChange(on)
            true
        } catch (e: Exception) {
            false
        }
    }
}
