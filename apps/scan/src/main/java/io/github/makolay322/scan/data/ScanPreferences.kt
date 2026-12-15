package io.github.makolay322.scan.data

import android.content.Context
import io.github.makolay322.scan.edge.DeviceEdgeCapability
import io.github.makolay322.scan.ocr.OcrQualityMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ScanSettingsState(
    val aiEdgeEnabled: Boolean,
    val isWeakDevice: Boolean,
    val autoCaptureEnabled: Boolean,
    val autoCropEnabled: Boolean,
    val ocrQualityMode: OcrQualityMode = OcrQualityMode.AUTO,
)

class ScanPreferences(context: Context) {
    private val appCtx = context.applicationContext
    private val prefs = appCtx.getSharedPreferences("kolay_scan_prefs", Context.MODE_PRIVATE)
    private val weakDevice = DeviceEdgeCapability.isWeakDevice(appCtx)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<ScanSettingsState> = _state.asStateFlow()

    private fun load(): ScanSettingsState {
        val aiDefault = !weakDevice
        return ScanSettingsState(
            aiEdgeEnabled = prefs.getBoolean(KEY_AI_EDGE, aiDefault),
            isWeakDevice = weakDevice,
            autoCaptureEnabled = prefs.getBoolean(KEY_AUTO_CAPTURE, true),
            autoCropEnabled = prefs.getBoolean(KEY_AUTO_CROP, true),
            ocrQualityMode = OcrQualityMode.fromId(prefs.getString(KEY_OCR_QUALITY_MODE, null)),
        )
    }

    fun setAiEdgeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AI_EDGE, enabled).apply()
        _state.value = _state.value.copy(aiEdgeEnabled = enabled)
    }

    fun setAutoCaptureEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CAPTURE, enabled).apply()
        _state.value = _state.value.copy(autoCaptureEnabled = enabled)
    }

    fun setAutoCropEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CROP, enabled).apply()
        _state.value = _state.value.copy(autoCropEnabled = enabled)
    }

    fun setOcrQualityMode(mode: OcrQualityMode) {
        prefs.edit().putString(KEY_OCR_QUALITY_MODE, mode.id).apply()
        _state.value = _state.value.copy(ocrQualityMode = mode)
    }

    companion object {
        private const val KEY_AUTO_CROP = "auto_crop_enabled"
        private const val KEY_AI_EDGE = "ai_edge_enabled"
        private const val KEY_AUTO_CAPTURE = "auto_capture_enabled"
        internal const val KEY_OCR_QUALITY_MODE = "ocr_quality_mode"
    }
}
