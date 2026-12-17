package com.venice.hackkit.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Level { SYS, OK, WARN, ERR, DATA }

data class Line(val t: String, val level: Level, val text: String)

object Log {
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    val lines = MutableStateFlow<List<Line>>(emptyList())
    private const val MAX = 4000

    fun add(text: String, level: Level) {
        val l = Line(fmt.format(Date()), level, text)
        lines.update { (it + l).takeLast(MAX) }
    }

    fun sys(t: String) = add(t, Level.SYS)
    fun ok(t: String) = add(t, Level.OK)
    fun warn(t: String) = add(t, Level.WARN)
    fun err(t: String) = add(t, Level.ERR)
    fun data(t: String) = add(t, Level.DATA)

    fun clear() {
        lines.value = emptyList()
    }

    fun dump(): String = lines.value.joinToString("\n") { "${it.t} ${it.text}" }
}
