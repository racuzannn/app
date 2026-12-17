package com.venice.hackkit.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

object Recon {

    private const val UA =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36"

    val SUB_WORDS = listOf(
        "www", "mail", "ftp", "webmail", "smtp", "pop", "ns1", "ns2", "dns", "mx",
        "api", "dev", "staging", "stage", "test", "qa", "uat", "beta", "demo", "sandbox",
        "admin", "panel", "cpanel", "whm", "portal", "dashboard", "manage", "manager", "console",
        "vpn", "remote", "rdp", "ssh", "gateway", "gw", "proxy", "socks", "firewall",
        "db", "database", "mysql", "postgres", "mongo", "redis", "elastic", "kibana", "grafana",
        "git", "gitlab", "github", "svn", "jenkins", "ci", "build", "deploy", "registry",
        "docker", "k8s", "kubernetes", "swarm", "cluster", "node1", "node2", "srv1", "srv2",
        "app", "apps", "mobile", "m", "static", "cdn", "assets", "img", "media", "files",
        "download", "uploads", "upload", "backup", "backups", "old", "new", "v2", "v3",
        "shop", "store", "cart", "pay", "payment", "billing", "invoice", "crm", "erp", "hr",
        "blog", "news", "wiki", "docs", "help", "support", "status", "monitor", "metrics", "logs",
        "sso", "auth", "login", "id", "accounts", "oauth", "ldap", "ad", "dc1", "dc2",
        "intranet", "internal", "extranet", "office", "meet", "chat", "im", "voip", "sip", "pbx",
        "camera", "cctv", "iot", "printer", "nas", "storage", "ftp2", "sftp", "smb", "nfs"
    )

    suspend fun dns(host: String): List<String> = withContext(Dispatchers.IO) {
        InetAddress.getAllByName(host).map { "${it.hostAddress} (${it.address.size * 8} bit)" }
    }

    suspend fun reverse(ip: String): String? = withContext(Dispatchers.IO) {
        runCatching { InetAddress.getByName(ip).canonicalHostName }.getOrNull()
    }

    suspend fun subdomains(domain: String, onHit: suspend (String) -> Unit, onProgress: (Int, Int) -> Unit) {
        val sem = Semaphore(32)
        var done = 0
        coroutineScope {
            SUB_WORDS.map { w ->
                async(Dispatchers.IO) {
                    sem.withPermit {
                        val fqdn = "$w.$domain"
                        val hit = runCatching { InetAddress.getAllByName(fqdn) }.getOrNull()
                        if (hit != null && hit.isNotEmpty()) onHit("$fqdn -> ${hit.first().hostAddress}")
                        synchronized(this@coroutineScope) { done++ }
                        onProgress(done, SUB_WORDS.size)
                    }
                }
            }.awaitAll()
        }
    }

    suspend fun headers(host: String): List<String> = withContext(Dispatchers.IO) {
        val target = if (host.startsWith("http")) host else "https://$host"
        val c = URL(target).openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false
            c.connectTimeout = 9000
            c.readTimeout = 9000
            c.setRequestProperty("User-Agent", UA)
            c.requestMethod = "GET"
            val out = mutableListOf("HTTP ${c.responseCode} ${c.responseMessage}")
            c.headerFields.forEach { (k, v) -> if (k != null) out.add("$k: ${v.joinToString(", ")}") }
            out
        } finally {
            c.disconnect()
        }
    }

    suspend fun rdap(domain: String): List<String> = withContext(Dispatchers.IO) {
        val c = URL("https://rdap.org/domain/$domain").openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10000
            c.readTimeout = 10000
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept", "application/rdap+json")
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) return@withContext listOf("HTTP $code", body.take(200))
            val j = JSONObject(body)
            val out = mutableListOf<String>()
            j.optString("ldhName").takeIf { it.isNotBlank() }?.let { out.add("домен: $it") }
            val st = j.optJSONArray("status")
            if (st != null) out.add("статус: " + (0 until st.length()).joinToString(", ") { st.getString(it) })
            val ev = j.optJSONArray("events")
            if (ev != null) for (i in 0 until ev.length()) {
                val e = ev.getJSONObject(i)
                out.add("${e.optString("eventAction")}: ${e.optString("eventDate").take(10)}")
            }
            val ns = j.optJSONArray("nameservers")
            if (ns != null) for (i in 0 until ns.length()) {
                out.add("NS: " + ns.getJSONObject(i).optString("ldhName"))
            }
            val ent = j.optJSONArray("entities")
            if (ent != null) for (i in 0 until ent.length()) {
                val e = ent.getJSONObject(i)
                val roles = e.optJSONArray("roles")?.let { r -> (0 until r.length()).joinToString(",") { r.getString(it) } }
                if (roles?.contains("registrar") == true) {
                    val vc = e.optJSONArray("vcardArray")
                    val name = vc?.optJSONArray(1)?.let { arr ->
                        (0 until arr.length()).mapNotNull { k ->
                            val f = arr.optJSONArray(k)
                            if (f != null && f.optString(0) == "fn") f.optString(3) else null
                        }.firstOrNull()
                    }
                    out.add("регистратор: ${name ?: e.optString("handle")}")
                }
            }
            out.ifEmpty { listOf("данных нет (домен не найден или RDAP недоступен)") }
        } finally {
            c.disconnect()
        }
    }
}
