package com.venice.hackkit.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

object Scanner {

    val SERVICES = mapOf(
        21 to "ftp", 22 to "ssh", 23 to "telnet", 25 to "smtp", 53 to "dns", 69 to "tftp",
        80 to "http", 110 to "pop3", 111 to "rpcbind", 135 to "msrpc", 139 to "netbios",
        143 to "imap", 161 to "snmp", 389 to "ldap", 443 to "https", 445 to "smb",
        512 to "rexec", 873 to "rsync", 993 to "imaps", 995 to "pop3s", 1080 to "socks",
        1433 to "mssql", 1521 to "oracle", 2049 to "nfs", 2375 to "docker", 3000 to "http-alt",
        3306 to "mysql", 3389 to "rdp", 4444 to "http-alt", 5000 to "http-alt", 5432 to "postgres",
        5555 to "adb", 5900 to "vnc", 5985 to "winrm", 6379 to "redis", 7001 to "weblogic",
        8000 to "http-alt", 8080 to "http-proxy", 8443 to "https-alt", 8888 to "http-alt",
        9000 to "http-alt", 9200 to "elasticsearch", 11211 to "memcached", 27017 to "mongodb"
    )

    private suspend fun tcp(host: String, port: Int, timeout: Int): Boolean =
        withContext(Dispatchers.IO) {
            runCatching { Socket().use { it.connect(InetSocketAddress(host, port), timeout) } }.isSuccess
        }

    private suspend fun icmp(host: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val p = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", host)
                .redirectErrorStream(true).start()
            val done = p.waitFor(1600, TimeUnit.MILLISECONDS)
            if (!done) { p.destroy(); false } else p.exitValue() == 0
        }.getOrDefault(false)
    }

    suspend fun alive(host: String): Boolean =
        icmp(host) || tcp(host, 80, 400) || tcp(host, 443, 400) ||
            tcp(host, 22, 400) || tcp(host, 53, 400) || tcp(host, 8080, 400)

    suspend fun sweep(
        cidr: String,
        onHost: suspend (String) -> Unit,
        onProgress: (Int, Int) -> Unit
    ): Int {
        val hosts = Net.parseCidr(cidr)
        val sem = Semaphore(48)
        val done = AtomicInteger()
        val hit = AtomicInteger()
        coroutineScope {
            hosts.map { h ->
                async(Dispatchers.IO) {
                    sem.withPermit {
                        if (alive(h)) {
                            hit.incrementAndGet()
                            onHost(h)
                        }
                        onProgress(done.incrementAndGet(), hosts.size)
                    }
                }
            }.awaitAll()
        }
        return hit.get()
    }

    private fun grab(host: String, port: Int): String? = runCatching {
        Socket().use { s ->
            s.connect(InetSocketAddress(host, port), 1600)
            s.soTimeout = 1600
            if (port in listOf(80, 8000, 8080, 8888, 3000, 5000)) {
                runCatching {
                    val req = "HEAD / HTTP/1.0\r\nHost: $host\r\nUser-Agent: Mozilla/5.0\r\n\r\n"
                    s.getOutputStream().write(req.toByteArray())
                    s.getOutputStream().flush()
                }
            }
            val buf = ByteArray(1024)
            val n = s.getInputStream().read(buf)
            if (n <= 0) null
            else String(buf, 0, n).trim().lines().take(3).joinToString(" | ").take(200)
        }
    }.getOrNull()

    suspend fun scanPorts(
        host: String,
        ports: List<Int>,
        onOpen: suspend (Int, String?) -> Unit,
        onProgress: (Int, Int) -> Unit
    ) {
        val sem = Semaphore(160)
        val done = AtomicInteger()
        coroutineScope {
            ports.map { p ->
                async(Dispatchers.IO) {
                    sem.withPermit {
                        val open = runCatching {
                            Socket().use { it.connect(InetSocketAddress(host, p), 800) }
                        }.isSuccess
                        if (open) onOpen(p, grab(host, p))
                        onProgress(done.incrementAndGet(), ports.size)
                    }
                }
            }.awaitAll()
        }
    }
}
