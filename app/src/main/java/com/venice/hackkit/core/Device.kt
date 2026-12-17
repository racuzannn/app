package com.venice.hackkit.core

import android.app.ActivityManager
import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import java.io.File

object Device {

    @Suppress("DEPRECATION")
    fun wifi(ctx: Context): List<String> {
        val out = mutableListOf<String>()
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wm == null) return listOf("WifiManager недоступен")
        runCatching {
            val ci = wm.connectionInfo
            out.add("SSID: ${ci.ssid?.trim('"') ?: "?"}")
            out.add("BSSID: ${ci.bssid ?: "?"}")
            out.add("RSSI: ${ci.rssi} dBm")
            out.add("СКОРОСТЬ: ${ci.linkSpeed} Mbps")
            out.add("ЧАСТОТА: ${ci.frequency} MHz")
            out.add("IP: ${Net.ipFromInt(ci.ipAddress)}")
            val dh = wm.dhcpInfo
            out.add("ШЛЮЗ: ${Net.ipFromInt(dh.gateway)}")
            out.add("DNS1: ${Net.ipFromInt(dh.dns1)}")
            out.add("DNS2: ${Net.ipFromInt(dh.dns2)}")
            out.add("МАСКА: ${Net.ipFromInt(dh.netmask)}")
        }.onFailure { out.add("ошибка чтения (нужен доступ к геолокации): ${it.message}") }
        return out
    }

    fun hw(ctx: Context): List<String> {
        val out = mutableListOf<String>()
        out.add("МОДЕЛЬ: ${Build.MANUFACTURER} ${Build.MODEL}")
        out.add("УСТРОЙСТВО: ${Build.DEVICE} / ${Build.PRODUCT}")
        out.add("ANDROID: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        out.add("СБОРКА: ${Build.DISPLAY}")
        out.add("ABI: ${Build.SUPPORTED_ABIS.joinToString(", ")}")
        out.add("ЯДРО: ${System.getProperty("os.version")}")
        out.add("ИНТЕРФЕЙС: ${Net.ifaceName()}")
        runCatching {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            out.add("ОЗУ свободно: ${mi.availMem / 1048576} МБ из ${mi.totalMem / 1048576} МБ")
        }
        runCatching {
            val st = StatFs(Environment.getDataDirectory().path)
            out.add("Диск свободно: ${st.availableBytes / 1048576} МБ из ${st.totalBytes / 1048576} МБ")
        }
        runCatching {
            val cpu = File("/proc/cpuinfo").readLines()
                .filter { it.startsWith("Hardware") || it.startsWith("Processor") || it.startsWith("model name") }
                .distinct().take(4)
            if (cpu.isNotEmpty()) out.addAll(cpu)
        }
        runCatching {
            out.add("ЯДРА: ${Runtime.getRuntime().availableProcessors()}")
            out.add("UPTIME: ${android.os.SystemClock.elapsedRealtime() / 60000} мин")
        }
        return out
    }
}
