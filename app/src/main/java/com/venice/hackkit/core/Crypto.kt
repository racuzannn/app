package com.venice.hackkit.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

object Crypto {

    val BUILTIN = """
        password 123456 12345678 qwerty abc123 monkey letmein dragon 111111 baseball iloveyou
        trustno1 sunshine master welcome shadow ashley football jesus michael ninja mustang
        password1 admin administrator root toor pass passw0rd p@ssw0rd p@ssword secret
        qwerty123 qwertyuiop 1q2w3e4r 1qaz2wsx zaq12wsx 123456789 1234567890 1234567 12345 1234
        qazwsx 000000 654321 121212 131313 666666 777777 888888 999999 555555 123123
        superman batman starwars whatever computer internet samsung huawei xiaomi android
        google facebook instagram twitter tiktok youtube netflix spotify telegram whatsapp
        moscow russia london paris berlin summer winter spring autumn january december
        chelsea arsenal liverpool barcelona realmadrid juventus mumbai chennai delhi
        matrix hacker cyber linux ubuntu debian kali parrot exploit shell bash python
        changeme default guest temp test testing demo sample example
        qwerty1 password123 admin123 root123 test123 abc12345 welcome1 iloveyou1
        myspace princess flower lovely angel baby honey killer golfer cookie
        michael1 jordan23 harley davidson ferrari porsche mercedes toyota honda
        computer1 internet1 starwars1 matrix1 linux1
    """.trimIndent().split(Regex("\\s+")).filter { it.isNotBlank() }

    fun hash(text: String, algo: String): String {
        val md = MessageDigest.getInstance(algo)
        return md.digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    private fun variants(words: List<String>): List<String> {
        val out = ArrayList<String>(words.size * 16)
        for (w in words) {
            out.add(w)
            out.add(w.replaceFirstChar { it.uppercase() })
            out.add(w.uppercase())
            for (d in 0..9) out.add("$w$d")
            for (d in listOf("00", "01", "07", "11", "12", "13", "21", "23", "69", "99", "123", "1234"))
                out.add("$w$d")
            for (s in listOf("!", "@", "#", "!!", "1!", "_")) out.add("$w$s")
            for (y in listOf("2020", "2021", "2022", "2023", "2024", "2025", "2026")) out.add("$w$y")
        }
        return out
    }

    suspend fun crack(
        target: String,
        algo: String,
        words: List<String>,
        onProgress: (Int) -> Unit
    ): String? {
        val t = target.trim().lowercase()
        val found = AtomicReference<String?>(null)
        val counter = AtomicInteger()
        val all = variants(words)
        withContext(Dispatchers.Default) {
            all.chunked(500).map { chunk ->
                async {
                    for (v in chunk) {
                        if (found.get() != null) return@async
                        if (hash(v, algo) == t) {
                            found.set(v)
                            return@async
                        }
                        counter.incrementAndGet()
                    }
                }
            }.awaitAll()
            onProgress(counter.get())
        }
        return found.get()
    }
}
