package io.github.makolay322.scan.netscan

import android.content.Context

class NetScanStore(context: Context) : EsclClient.PinStore {
    private val prefs = context.applicationContext.getSharedPreferences("netscan_pins", Context.MODE_PRIVATE)

    override fun get(key: String): String? = prefs.getString("pin:$key", null)

    override fun put(key: String, fingerprint: String) {
        prefs.edit().putString("pin:$key", fingerprint).apply()
    }

    override fun clear(key: String) {
        prefs.edit().remove("pin:$key").apply()
    }

    fun manualHosts(): List<ScannerDevice> {
        val raw = prefs.getStringSet("manual_hosts", emptySet()).orEmpty()
        return raw.mapNotNull { ScannerDevice.parseManual(it) }.sortedBy { it.name }
    }

    fun addManualHost(device: ScannerDevice) {
        val cur = prefs.getStringSet("manual_hosts", emptySet()).orEmpty().toMutableSet()
        cur.add(device.spec())
        prefs.edit().putStringSet("manual_hosts", cur).apply()
    }

    fun removeManualHost(device: ScannerDevice) {
        val cur = prefs.getStringSet("manual_hosts", emptySet()).orEmpty().toMutableSet()
        cur.remove(device.spec())
        prefs.edit().putStringSet("manual_hosts", cur).apply()
    }
}
