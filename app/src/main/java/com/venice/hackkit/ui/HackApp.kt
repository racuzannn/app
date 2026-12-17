package com.venice.hackkit.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.venice.hackkit.core.Crypto
import com.venice.hackkit.core.Device
import com.venice.hackkit.core.Level
import com.venice.hackkit.core.Line
import com.venice.hackkit.core.Log
import com.venice.hackkit.core.Net
import com.venice.hackkit.core.Recon
import com.venice.hackkit.core.Scanner
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Random

private val TABS = listOf("СЕТЬ", "ПОРТЫ", "РЕКОН", "ХЭШ", "ИНФО")
private val GLYPHS = listOf("◈", "⌘", "◉", "◐", "▣")

@Composable
fun Root() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lines by Log.lines.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    var tab by remember { mutableIntStateOf(0) }
    var job by remember { mutableStateOf<Job?>(null) }
    var busy by remember { mutableStateOf(false) }

    var cidr by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var found by remember { mutableStateListOf<String>() }
    var portSpec by remember { mutableStateOf("21,22,23,25,53,80,110,139,143,443,445,3306,3389,5432,5900,6379,8080,8443") }
    var domain by remember { mutableStateOf("") }
    var hashValue by remember { mutableStateOf("") }
    var algo by remember { mutableStateOf("MD5") }
    var wordlist by remember { mutableStateOf(Crypto.BUILTIN.joinToString(" ")) }

    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        job = scope.launch {
            try {
                block()
            } catch (e: Throwable) {
                if (e !is kotlinx.coroutines.CancellationException) Log.err("СБОЙ: ${e.message}")
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) {
        perm.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.NEARBY_WIFI_DEVICES
            )
        )
        Log.sys("HACKKIT 1.0 // загрузка ядра")
        delay(150)
        val ip = Net.localIp()
        if (ip != null) {
            Log.ok("локальный адрес: $ip")
            Log.ok("интерфейс: ${Net.ifaceName()}")
            cidr = ip.substringBeforeLast(".") + ".0/24"
            target = ip.substringBeforeLast(".") + ".1"
            Log.sys("подсеть вычислена: $cidr")
            Log.sys("шлюз по умолчанию: $target")
        } else {
            Log.warn("сеть не обнаружена, введи параметры вручную")
        }
        Log.sys("модули готовы. выбери сектор внизу")
    }

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.lastIndex)
    }

    Scaffold(
        containerColor = Bg,
        topBar = { Header(Net.localIp()) },
        bottomBar = {
            NavigationBar(containerColor = Panel, tonalElevation = 0.dp) {
                TABS.forEachIndexed { i, name ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = {
                            Text(GLYPHS[i], color = if (tab == i) Matrix else MatrixDim, fontSize = 15.sp)
                        },
                        label = {
                            Text(name, fontSize = 9.sp, color = if (tab == i) Matrix else MatrixDim)
                        },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = Bg,
                            selectedTextColor = Matrix,
                            unselectedTextColor = MatrixDim
                        )
                    )
                }
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                when (tab) {
                    0 -> NetTab(cidr, { cidr = it }, found.toList(), { target = it; tab = 1 }, busy,
                        {
                            run {
                                found.clear()
                                Log.sys("свип $cidr")
                                val n = Scanner.sweep(cidr,
                                    { h -> found.add(h); Log.ok("ХОСТ ЖИВ: $h") },
                                    { d, t -> if (d % 24 == 0 || d == t) Log.data("прогресс $d/$t") })
                                Log.sys("свип завершён, живых: $n")
                            }
                        },
                        { job?.cancel(); Log.warn("остановлено") })

                    1 -> PortsTab(target, { target = it }, portSpec, { portSpec = it }, busy,
                        {
                            run {
                                val ports = Net.portSpec(portSpec)
                                if (target.isBlank()) { Log.err("цель не задана"); return@run }
                                if (ports.isEmpty()) { Log.err("порты не заданы"); return@run }
                                Log.sys("скан $target //${ports.size} портов")
                                val open = mutableListOf<Int>()
                                Scanner.scanPorts(target, ports,
                                    { p, banner ->
                                        open.add(p)
                                        val svc = Scanner.SERVICES[p] ?: "?"
                                        Log.ok("ОТКРЫТ $p/$svc" + (banner?.let { " :: $it" } ?: ""))
                                    },
                                    { d, t -> if (d % 50 == 0 || d == t) Log.data("прогресс $d/$t") })
                                Log.sys("готово, открыто: ${open.size}")
                            }
                        },
                        { job?.cancel(); Log.warn("остановлено") })

                    2 -> ReconTab(domain, { domain = it }, busy,
                        { run {
                            if (domain.isBlank()) { Log.err("домен не задан"); return@run }
                            Log.sys("DNS $domain")
                            runCatching { Recon.dns(domain) }
                                .onSuccess { it.forEach { r -> Log.ok("A/AAAA: $r") } }
                                .onFailure { Log.err("NXDOMAIN или ошибка: ${it.message}") }
                        } },
                        { run {
                            if (domain.isBlank()) { Log.err("домен не задан"); return@run }
                            Log.sys("перебор сабдоменов $domain")
                            var n = 0
                            Recon.subdomains(domain, { hit -> n++; Log.ok("НАЙДЕНО $hit") },
                                { d, t -> if (d % 40 == 0 || d == t) Log.data("прогресс $d/$t") })
                            Log.sys("готово, найдено: $n")
                        } },
                        { run {
                            if (domain.isBlank()) { Log.err("домен не задан"); return@run }
                            Log.sys("HTTP-заголовки $domain")
                            Recon.headers(domain).forEach { Log.data(it) }
                        } },
                        { run {
                            if (domain.isBlank()) { Log.err("домен не задан"); return@run }
                            Log.sys("RDAP $domain")
                            Recon.rdap(domain).forEach { Log.data(it) }
                        } })

                    3 -> HashTab(hashValue, { hashValue = it }, algo, { algo = it }, wordlist, { wordlist = it }, busy,
                        {
                            run {
                                val words = wordlist.split(Regex("\\s+")).filter { it.isNotBlank() }
                                if (hashValue.isBlank()) { Log.err("хеш не задан"); return@run }
                                Log.sys("взлом $algo //${words.size} базовых слов")
                                val t0 = System.currentTimeMillis()
                                val res = Crypto.crack(hashValue, algo, words) { c -> Log.data("проверено вариантов: $c") }
                                val dt = System.currentTimeMillis() - t0
                                if (res != null) Log.ok("ВЗЛОМАНО: \"$res\" за ${dt}мс")
                                else Log.err("не найдено за ${dt}мс")
                            }
                        },
                        { job?.cancel(); Log.warn("остановлено") })

                    4 -> InfoTab(ctx, { run { Device.wifi(ctx).forEach { Log.data(it) } } },
                        { run { Device.hw(ctx).forEach { Log.data(it) } } })
                }
            }

            LogPanel(lines, listState,
                onCopy = {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("hackkit", Log.dump()))
                    Log.sys("журнал скопирован")
                },
                onClear = { Log.clear() })
        }
    }
}

@Composable
private fun Header(ip: String?) {
    Column(Modifier.fillMaxWidth().background(Panel).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("HACKKIT", color = Matrix, fontSize = 16.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
            Text(" v1.0", color = MatrixDim, fontSize = 10.sp, fontFamily = Mono)
            Spacer(Modifier.width(8.dp))
            Text("// ${ip ?: "OFFLINE"}", color = Cyan, fontSize = 10.sp, fontFamily = Mono)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(MatrixDim.copy(alpha = 0.5f)))
    }
}

@Composable
private fun Section(t: String) {
    Text(t, color = MatrixDim, fontSize = 10.sp, fontFamily = Mono, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
}

@Composable
private fun HackField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    type: KeyboardType = KeyboardType.Text,
    single: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(hint, color = MatrixDim.copy(alpha = 0.7f), fontSize = 11.sp, fontFamily = Mono) },
        singleLine = single,
        minLines = if (single) 1 else 3,
        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Mono, fontSize = 12.sp, color = Matrix),
        keyboardOptions = KeyboardOptions(keyboardType = type),
        shape = RoundedCornerShape(4.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Matrix,
            unfocusedBorderColor = MatrixDim.copy(alpha = 0.5f),
            cursorColor = Matrix,
            focusedTextColor = Matrix,
            unfocusedTextColor = Matrix,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent
        ),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    )
}

@Composable
private fun HackBtn(label: String, color: Color = Matrix, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .height(36.dp)
            .border(1.dp, if (enabled) color else color.copy(alpha = 0.25f), RoundedCornerShape(4.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (enabled) color else color.copy(alpha = 0.25f),
            fontSize = 10.sp,
            fontFamily = Mono,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun NetTab(
    cidr: String, onCidr: (String) -> Unit, found: List<String>, onPick: (String) -> Unit,
    busy: Boolean, onScan: () -> Unit, onStop: () -> Unit
) {
    Section("// ОБНАРУЖЕНИЕ ХОСТОВ (ICMP + TCP)")
    HackField(cidr, onCidr, "192.168.1.0/24", KeyboardType.Uri)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HackBtn(if (busy) "ИДЁТ..." else "СВИП", enabled = !busy, onClick = onScan)
        HackBtn("СТОП", Amber, enabled = busy, onClick = onStop)
    }
    if (found.isNotEmpty()) {
        Section("// АКТИВНЫЕ УЗЛЫ: ${found.size}")
        found.forEach { h ->
            Text(
                "▸ $h",
                color = Cyan,
                fontSize = 12.sp,
                fontFamily = Mono,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(h) }
                    .padding(vertical = 4.dp)
            )
        }
        Text("тап по адресу → отправить в сканер портов", color = MatrixDim, fontSize = 9.sp, fontFamily = Mono)
    }
}

@Composable

private fun MatrixRain(modifier: Modifier = Modifier) {
    val chars = remember { "0123456789ABCDEF@#$%&*".toCharArray() }
    val rnd = remember { Random() }
    var widthPx by remember { mutableIntStateOf(1) }
    var heightPx by remember { mutableIntStateOf(1) }
    var tick by remember { mutableIntStateOf(0) }

    val step = 28
    val cols = (widthPx / step).coerceAtLeast(1)
    val drops = remember(cols) { IntArray(cols) { rnd.nextInt(40) } }

    LaunchedEffect(Unit) {
        while (true) {
            delay(85)
            for (i in drops.indices) {
                drops[i]++
                if (drops[i] * step > heightPx && rnd.nextFloat() > 0.92f) {
                    drops[i] = 0
                }
            }
            tick++
        }
    }

    val paint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.argb(38, 0, 255, 102)
            textSize = 22f
            isAntiAlias = true
            typeface = android.graphics.Typeface.MONOSPACE
        }
    }

    Canvas(
        modifier = modifier.onSizeChanged {
            widthPx = it.width
            heightPx = it.height
        }
    ) {
        @Suppress("UNUSED_EXPRESSION")
        tick
        val nc = drawContext.canvas.nativeCanvas
        for (i in drops.indices) {
            val ch = chars[rnd.nextInt(chars.size)].toString()
            val x = (i * step).toFloat()
            val y = (drops[i] * step).toFloat()
            nc.drawText(ch, x, y, paint)
        }
    }
}
