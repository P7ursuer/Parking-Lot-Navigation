package com.example.parkinglotnavigation.util

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.parkinglotnavigation.data.Beacon
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/** 室内定位结果（楼层平面图坐标，单位：米） */
data class IndoorPosition(val floorId: String, val x: Float, val y: Float)

/**
 * 蓝牙 iBeacon 室内定位：扫描周边信标，按 RSSI 换算距离后加权质心估算位置。
 * 需要 BLUETOOTH_SCAN（Android 12+）或 ACCESS_FINE_LOCATION（Android 11 及以下）权限。
 */
class BeaconPositioningService(context: Context) {

    private val appContext = context.applicationContext
    private var knownBeacons: List<Beacon> = emptyList()
    private val discovered = mutableMapOf<String, Double>() // beaconId -> 距离（米）
    private var activeScanner: BluetoothLeScanner? = null

    private val _position = MutableStateFlow<IndoorPosition?>(null)
    val position: StateFlow<IndoorPosition?> = _position.asStateFlow()

    private val _hasSignal = MutableStateFlow(false)
    val hasSignal: StateFlow<Boolean> = _hasSignal.asStateFlow()

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handleScanResult(result)
        }

        override fun onScanFailed(errorCode: Int) {
            _hasSignal.value = false
        }
    }

    @SuppressLint("MissingPermission")
    fun start(beacons: List<Beacon>) {
        if (activeScanner != null) return
        knownBeacons = beacons
        val manager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val scanner = manager?.adapter?.bluetoothLeScanner ?: return
        try {
            scanner.startScan(scanCallback)
            activeScanner = scanner
        } catch (e: SecurityException) {
            _hasSignal.value = false
        }
    }

    fun stop() {
        val scanner = activeScanner ?: return
        try {
            scanner.stopScan(scanCallback)
        } catch (_: SecurityException) {
        }
        activeScanner = null
        discovered.clear()
        _position.value = null
        _hasSignal.value = false
    }

    private fun handleScanResult(result: ScanResult) {
        val parsed = parseIBeacon(result) ?: return
        val known = knownBeacons.firstOrNull {
            it.uuid.equals(parsed.uuid, ignoreCase = true) &&
                it.major == parsed.major && it.minor == parsed.minor
        } ?: return
        discovered[known.id] = rssiToDistance(parsed.rssi, parsed.txPower)
        recomputePosition()
    }

    private fun recomputePosition() {
        if (discovered.isEmpty()) {
            _hasSignal.value = false
            _position.value = null
            return
        }
        _hasSignal.value = true
        var wx = 0.0
        var wy = 0.0
        var wSum = 0.0
        discovered.forEach { (id, distance) ->
            val beacon = knownBeacons.firstOrNull { it.id == id } ?: return@forEach
            val w = 1.0 / (distance * distance).coerceAtLeast(0.09) // 最小距离按 0.3m 处理
            wx += beacon.x * w
            wy += beacon.y * w
            wSum += w
        }
        if (wSum <= 0.0) return
        val floorId = knownBeacons.firstOrNull()?.floorId ?: return
        _position.value = IndoorPosition(floorId, (wx / wSum).toFloat(), (wy / wSum).toFloat())
    }

    private fun parseIBeacon(result: ScanResult): ParsedBeacon? {
        val record = result.scanRecord ?: return null
        val data = record.getManufacturerSpecificData(0x004C) ?: return null
        if (data.size < 23) return null
        if (data[0].toInt() != 0x02 || data[1].toInt() != 0x15) return null
        val uuid = formatUuid(data.copyOfRange(2, 18))
        val major = ((data[18].toInt() and 0xFF) shl 8) or (data[19].toInt() and 0xFF)
        val minor = ((data[20].toInt() and 0xFF) shl 8) or (data[21].toInt() and 0xFF)
        val txPower = data[22].toInt() // 有符号字节，iBeacon 的 1 米参考 RSSI
        return ParsedBeacon(uuid, major, minor, txPower, result.rssi)
    }

    private fun formatUuid(bytes: ByteArray): String {
        val hex = bytes.joinToString("") { String.format(Locale.US, "%02X", it.toInt() and 0xFF) }
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-" +
            "${hex.substring(16, 20)}-${hex.substring(20)}"
    }

    /** 对数路径损耗模型，室内路径损耗系数取 2.5 */
    private fun rssiToDistance(rssi: Int, txPower: Int): Double =
        Math.pow(10.0, (txPower - rssi) / (10.0 * 2.5))

    private data class ParsedBeacon(
        val uuid: String,
        val major: Int,
        val minor: Int,
        val txPower: Int,
        val rssi: Int
    )
}

@Composable
fun rememberBeaconPositioningService(): BeaconPositioningService {
    val context = LocalContext.current
    val service = remember { BeaconPositioningService(context) }
    DisposableEffect(service) {
        onDispose { service.stop() }
    }
    return service
}
