package com.venice.hackkit.core

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

object Net {

    fun localIp(): String? = runCatching {
        val ifaces = NetworkInterface.getNetworkInterfaces()
        while (ifaces.hasMoreElements()) {
            val iface = ifaces.nextElement()
            if (!iface.isUp || iface.isLoopback) continue
            val addrs = iface.inetAddresses
            while (addrs.hasMoreElements()) {
                val a = addrs.nextElement()
                if (a is Inet4Address && !a.isLoopbackAddress && !a.isLinkLocalAddress) {
                    return@runCatching a.hostAddress
                }
            }
        }
        null
    }.getOrNull()

    fun ifaceName(): String = runCatching {
        val ifaces = NetworkInterface.getNetworkInterfaces()
        while (ifaces.hasMoreElements()) {
            val i = ifaces.nextElement()
            if (i.isUp && !i.isLoopback) return@runCatching i.name
        }
        "?"
    }.getOrDefault("?")

    fun ipFromLong(v: Long): String =
        "${(v shr 24) and 0xFF}.${(v shr 16) and 0xFF}.${(v shr 8) and 0xFF}.${v and 0xFF}"

    fun ipFromInt(v: Int): String {
        val l = v.toLong() and 0xFFFFFFFFL
        return "${l and 0xFF}.${(l shr 8) and 0xFF}.${(l shr 16) and 0xFF}.${(l shr 24) and 0xFF}"
    }

    /** Парсит CIDR в список адресов (без сети и broadcast, максимум 4096). */
    fun parseCidr(cidr: String): List<String> {
        val parts = cidr.trim().split("/")
        require(parts.size == 2) { "формат: 192.168.1.0/24" }
        val base = InetAddress.getByName(parts[0]).address
            .fold(0L) { acc, b -> (acc shl 8) or (b.toLong() and 0xFF) }
        val bits = parts[1].toIntOrNull() ?: throw IllegalArgumentException("маска не число")
        require(bits in 16..32) { "маска должна быть 16..32" }
        val mask = if (bits == 0) 0L else (0xFFFFFFFFL shl (32 - bits)) and 0xFFFFFFFFL
        val network = base and mask
        val total = 1L shl (32 - bits)
        val out = ArrayList<String>()
        var i = if (total > 2) network + 1 else network
        val last = if (total > 2) network + total - 2 else network
        while (i <= last && out.size < 4096) {
            out.add(ipFromLong(i))
            i++
        }
        return out
    }

    fun portSpec(spec: String): List<Int> {
        val out = sortedSetOf<Int>()
        spec.split(',', ' ', ';').filter { it.isNotBlank() }.forEach { part ->
            val p = part.trim()
            if (p.contains('-')) {
                val a = p.substringBefore('-').trim().toIntOrNull()
                val b = p.substringAfter('-').trim().toIntOrNull()
                if (a != null && b != null && a <= b) for (i in a..b) if (i in 1..65535) out.add(i)
            } else {
                p.toIntOrNull()?.let { if (it in 1..65535) out.add(it) }
            }
        }
        return out.take(3000)
    }
}
