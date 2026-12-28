package com.sirk.vpn

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

private val Navy = Color(0xFF0B1220)
private val Panel = Color(0xFF172338)
private val Blue = Color(0xFF4F9CFB)
private val Muted = Color(0xFF9BAAC0)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = LocalStore(this)
        setContent { SirkApp(store) }
    }
}

data class Server(val name: String, val country: String, val protocol: String, val address: String, val ping: String = "—")
data class SavedConfig(val id: String, val label: String, val uri: String)

class LocalStore(private val activity: ComponentActivity) {
    private val prefs = activity.getSharedPreferences("sirk_settings", 0)
    fun adminUrl() = prefs.getString("public_servers_url", "") ?: ""
    fun setAdminUrl(v: String) = prefs.edit().putString("public_servers_url", v.trim()).apply()
    fun configs(): List<SavedConfig> = prefs.getString("configs", "")!!.split("\n").filter { it.contains("|") }.mapNotNull {
        val p = it.split("|", limit = 3)
        if (p.size == 3) SavedConfig(p[0], p[1], p[2]) else null
    }
    fun addConfig(label: String, value: String) {
        val all = (configs() + SavedConfig(UUID.randomUUID().toString(), label, value))
        prefs.edit().putString("configs", all.joinToString("\n") { "${it.id}|${it.label}|${it.uri}" }).apply()
    }
    fun removeConfig(id: String) {
        prefs.edit().putString("configs", configs().filterNot { it.id == id }.joinToString("\n") { "${it.id}|${it.label}|${it.uri}" }).apply()
    }
}

@Composable
fun SirkApp(store: LocalStore) {
    var tab by remember { mutableStateOf(0) }
    var selectedServer by remember { mutableStateOf("Auto / Best available") }
    var status by remember { mutableStateOf("Disconnected") }
    var message by remember { mutableStateOf("برای اتصال واقعی، موتور VPN و سرور معتبر باید پیکربندی شوند.") }
    var servers by remember { mutableStateOf<List<Server>>(emptyList()) }
    var configText by remember { mutableStateOf("") }
    var configLabel by remember { mutableStateOf("My configuration") }
    var subUrl by remember { mutableStateOf("") }
    var adminUrl by remember { mutableStateOf(store.adminUrl()) }
    var speedText by remember { mutableStateOf("برای شروع تست، دکمه زیر را بزنید.") }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val configs = remember { mutableStateListOf<SavedConfig>().apply { addAll(store.configs()) } }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Blue, background = Navy, surface = Panel,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Scaffold(
            containerColor = Navy,
            bottomBar = {
                NavigationBar(containerColor = Panel) {
                    val labels = listOf("خانه", "سرورها", "کانفیگ", "سرعت", "تنظیمات")
                    val icons = listOf(Icons.Default.Home, Icons.Default.Public, Icons.Default.Code, Icons.Default.Speed, Icons.Default.Settings)
                    labels.forEachIndexed { i, label ->
                        NavigationBarItem(
                            selected = tab == i, onClick = { tab = i },
                            icon = { Icon(icons[i], contentDescription = label) },
                            label = { Text(label, fontSize = 10.sp) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = Blue, indicatorColor = Blue.copy(alpha = .16f), unselectedIconColor = Muted, selectedTextColor = Color.White, unselectedTextColor = Muted)
                        )
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(18.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("SIRK VPN", fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        Text("Secure • Simple • Fast", color = Muted, fontSize = 11.sp)
                    }
                    Text("MOHAMMAD YOUSEFI", color = Blue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(18.dp))
                when (tab) {
                    0 -> HomeScreen(status, selectedServer, message, onConnect = {
                        status = "Not configured"
                        message = "این نسخه هنوز موتور تونل VPN ندارد. انتخاب کانفیگ به‌تنهایی اتصال واقعی ایجاد نمی‌کند."
                    }, onServers = { tab = 1 })
                    1 -> ServersScreen(servers, adminUrl, onUrl = { adminUrl = it }, onLoad = {
                        scope.launch {
                            message = "در حال دریافت فهرست عمومی سرورها..."
                            val result = fetchServers(adminUrl)
                            servers = result.first
                            message = result.second
                        }
                    }, onSelect = { selectedServer = it; tab = 0 })
                    2 -> ConfigScreen(configText, configLabel, configs,
                        onText = { configText = it }, onLabel = { configLabel = it },
                        onSave = {
                            val v = configText.trim()
                            if (v.isNotEmpty()) {
                                store.addConfig(configLabel.ifBlank { "Imported config" }, v)
                                configs.clear(); configs.addAll(store.configs())
                                configText = ""
                            }
                        },
                        onDelete = { store.removeConfig(it); configs.clear(); configs.addAll(store.configs()) },
                        onImportSub = {
                            scope.launch {
                                val lines = fetchSubscription(subUrl)
                                lines.forEachIndexed { i, line -> store.addConfig("Subscription ${i + 1}", line) }
                                configs.clear(); configs.addAll(store.configs())
                                message = "تعداد ${lines.size} کانفیگ از اشتراک دریافت شد."
                            }
                        },
                        subUrl = subUrl, onSubUrl = { subUrl = it }, message = message)
                    3 -> SpeedScreen(speedText, testing, onTest = {
                        scope.launch {
                            testing = true
                            speedText = "در حال اندازه‌گیری دانلود..."
                            speedText = runSpeedTest { speedText = it }
                            testing = false
                        }
                    })
                    else -> SettingsScreen(adminUrl, onUrl = { adminUrl = it; store.setAdminUrl(it) })
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(status: String, server: String, message: String, onConnect: () -> Unit, onServers: () -> Unit) {
    Spacer(Modifier.height(12.dp))
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("VPN CONNECTION", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(18.dp))
            Box(Modifier.size(142.dp).background(Blue.copy(alpha = .12f), CircleShape).clickable { onConnect() }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(112.dp).background(Blue.copy(alpha = .18f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PowerSettingsNew, null, tint = Blue, modifier = Modifier.size(58.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(status.uppercase(), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.height(6.dp))
            Text(server, color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onConnect, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("CONNECT") }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onServers, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("انتخاب سرور عمومی") }
            Spacer(Modifier.height(12.dp))
            Text(message, color = Muted, fontSize = 11.sp)
        }
    }
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricCard("DOWNLOAD", "— Mbps", Modifier.weight(1f))
        MetricCard("UPLOAD", "— Mbps", Modifier.weight(1f))
    }
}

@Composable
private fun MetricCard(title: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(title, color = Muted, fontSize = 10.sp)
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ServersScreen(servers: List<Server>, adminUrl: String, onUrl: (String) -> Unit, onLoad: () -> Unit, onSelect: (String) -> Unit) {
    Text("سرورهای عمومی", fontSize = 21.sp, fontWeight = FontWeight.Bold)
    Text("فهرست از API عمومی مدیریت سرورها دریافت می‌شود.", color = Muted, fontSize = 12.sp)
    Spacer(Modifier.height(12.dp))
    OutlinedTextField(adminUrl, onUrl, label = { Text("Public server API URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    Button(onClick = onLoad, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(6.dp)); Text("دریافت سرورها") }
    if (servers.isEmpty()) Text("هنوز سروری دریافت نشده است. آدرس API را در تنظیمات وارد کنید.", color = Muted, modifier = Modifier.padding(top = 16.dp))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(servers) { s ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth().clickable { onSelect("${s.name} • ${s.country}") }) {
                Row(Modifier.padding(14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column { Text("${s.country} • ${s.name}", fontWeight = FontWeight.Bold); Text("${s.protocol}  ${s.address}", color = Muted, fontSize = 10.sp) }
                    Text(s.ping, color = Blue)
                }
            }
        }
    }
}

@Composable
private fun ConfigScreen(
    configText: String, configLabel: String, configs: List<SavedConfig>,
    onText: (String) -> Unit, onLabel: (String) -> Unit, onSave: () -> Unit,
    onDelete: (String) -> Unit, onImportSub: () -> Unit,
    subUrl: String, onSubUrl: (String) -> Unit, message: String
) {
    Text("کانفیگ و اشتراک", fontSize = 21.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(configLabel, onLabel, label = { Text("نام کانفیگ") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    OutlinedTextField(configText, onText, label = { Text("Paste URI / WireGuard config") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
    Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) { Text("ذخیره کانفیگ") }
    Spacer(Modifier.height(10.dp))
    OutlinedTextField(subUrl, onSubUrl, label = { Text("Subscription URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    OutlinedButton(onClick = onImportSub, modifier = Modifier.fillMaxWidth()) { Text("دریافت کانفیگ‌های اشتراک") }
    Text("کانفیگ‌های ذخیره‌شده (${configs.size})", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(configs) { c ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(c.label, fontWeight = FontWeight.SemiBold); Text(c.uri.take(70), color = Muted, fontSize = 10.sp) }
                    IconButton(onClick = { onDelete(c.id) }) { Icon(Icons.Default.Delete, null, tint = Color(0xFFFF7777)) }
                }
            }
        }
    }
    if (message.isNotBlank()) Text(message, color = Muted, fontSize = 11.sp)
}

@Composable
private fun SpeedScreen(speedText: String, testing: Boolean, onTest: () -> Unit) {
    Text("تست سرعت", fontSize = 22.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(12.dp))
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Speed, tint = Blue, modifier = Modifier.size(60.dp), contentDescription = null)
            Spacer(Modifier.height(12.dp))
            Text(if (testing) "TESTING..." else "SPEED TEST", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.height(12.dp))
            Text(speedText, color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onTest, enabled = !testing, modifier = Modifier.fillMaxWidth()) { Text(if (testing) "در حال تست..." else "شروع تست سرعت") }
        }
    }
    Text("تست فعلی یک اندازه‌گیری اولیه دانلود از یک نقطه تست عمومی است؛ برای دقت حرفه‌ای باید سرور تست اختصاصی نزدیک کاربران اضافه شود.", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp))
}

@Composable
private fun SettingsScreen(adminUrl: String, onUrl: (String) -> Unit) {
    Text("تنظیمات و مدیریت", fontSize = 22.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(12.dp))
    Text("Public Server API", color = Muted, fontSize = 12.sp)
    OutlinedTextField(adminUrl, onUrl, label = { Text("آدرس API عمومی سرورها") }, modifier = Modifier.fillMaxWidth())
    Text("کلید مدیریت سرورها نباید داخل APK قرار بگیرد. پنل مدیر باید روی سرور جداگانه باشد و اپ فقط فهرست عمومی را بخواند.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
    Spacer(Modifier.height(18.dp))
    Text("SIRK VPN  •  v1.0.0", fontWeight = FontWeight.Bold)
    Text("Developer: MOHAMMAD YOUSEFI", color = Muted, fontSize = 12.sp)
}

private suspend fun fetchServers(api: String): Pair<List<Server>, String> = withContext(Dispatchers.IO) {
    if (api.isBlank()) return@withContext emptyList<Server>() to "آدرس API عمومی سرورها تنظیم نشده است."
    try {
        val c = URL(api).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000; c.requestMethod = "GET"
        val body = c.inputStream.bufferedReader().use { it.readText() }; c.disconnect()
        // Expected JSON: [{"name":"Stockholm 01","country":"Sweden","protocol":"WireGuard","address":"host:port","ping":"35 ms"}]
        val arr = org.json.JSONArray(body)
        val list = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Server(o.optString("name", "Server ${i+1}"), o.optString("country", "Unknown"), o.optString("protocol", "Unknown"), o.optString("address", ""), o.optString("ping", "—"))
        }
        list to "تعداد ${list.size} سرور دریافت شد."
    } catch (e: Exception) { emptyList<Server>() to "خطا در دریافت سرورها: ${e.message ?: "unknown"}" }
}

private suspend fun fetchSubscription(url: String): List<String> = withContext(Dispatchers.IO) {
    if (url.isBlank()) return@withContext emptyList()
    try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 15000
        val content = c.inputStream.bufferedReader().use { it.readText() }; c.disconnect()
        val decoded = try { android.util.Base64.decode(content.trim(), android.util.Base64.DEFAULT).toString(Charsets.UTF_8) } catch (_: Exception) { content }
        decoded.lines().map { it.trim() }.filter { it.startsWith("vless://") || it.startsWith("vmess://") || it.startsWith("ss://") || it.startsWith("trojan://") || it.startsWith("[Interface]") }
    } catch (_: Exception) { emptyList() }
}

private suspend fun runSpeedTest(update: (String) -> Unit): String = withContext(Dispatchers.IO) {
    try {
        val start = System.nanoTime()
        val c = URL("https://speed.cloudflare.com/__down?bytes=10000000").openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 30000
        val input = c.inputStream
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) { val n = input.read(buffer); if (n < 0) break; total += n }
        input.close(); c.disconnect()
        val seconds = (System.nanoTime() - start) / 1_000_000_000.0
        val mbps = (total * 8.0 / seconds) / 1_000_000.0
        "Download: %.2f Mbps\nData: %.1f MB\nTime: %.2f s\nUpload: not measured\nPing: not measured".format(mbps, total / 1_000_000.0, seconds)
    } catch (e: Exception) { "تست ناموفق بود: ${e.message ?: "network error"}" }
}
