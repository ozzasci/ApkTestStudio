package com.example.apkteststudio

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.DecimalFormat
import java.util.Locale

data class ApkInspectionReport(
    val fileName: String,
    val sizeBytes: Long,
    val packageName: String,
    val appLabel: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val permissions: List<String>,
    val sha256Cert: String,
    val localApkFile: File?
)

data class InstalledAppSummary(
    val label: String,
    val packageName: String,
    val versionName: String,
    val targetSdk: Int,
    val apkSizeBytes: Long,
    val permissionCount: Int
)

data class IntentTestLog(
    val title: String,
    val detail: String,
    val success: Boolean
)

data class DeviceMetrics(
    val androidVersion: String,
    val sdkInt: Int,
    val deviceModel: String,
    val resolutionDpi: String,
    val batteryPercent: Int,
    val availMemMb: Long,
    val totalMemMb: Long
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF0A84FF),
                    secondary = Color(0xFF30D158),
                    background = Color(0xFF0B0D12),
                    surface = Color(0xFF151922)
                )
            ) {
                ApkTesterStudioApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApkTesterStudioApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ApkTestStudioPrefs", Context.MODE_PRIVATE) }
    val coroutineScope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var apiKey by remember { mutableStateOf(prefs.getString("gemini_api_key", "") ?: "") }
    var showSettings by remember { mutableStateOf(false) }

    var apkReport by remember { mutableStateOf<ApkInspectionReport?>(null) }
    var isAnalyzingApk by remember { mutableStateOf(false) }
    var geminiSecurityReport by remember { mutableStateOf<String?>(null) }
    var isAuditingSecurity by remember { mutableStateOf(false) }

    var targetPackage by remember { mutableStateOf("com.example.aihublauncher") }
    var shareTestText by remember { mutableStateOf("Test metni: Osmanlı modernleşmesi ve Tanzimat özeti.") }
    var uriTestInput by remember { mutableStateOf("https://github.com") }
    var intentLogs by remember { mutableStateOf<List<IntentTestLog>>(emptyList()) }

    var installedApps by remember { mutableStateOf<List<InstalledAppSummary>>(emptyList()) }
    var appSearch by remember { mutableStateOf("") }

    val deviceMetrics = remember { collectDeviceMetrics(context) }

    LaunchedEffect(Unit) {
        installedApps = loadInstalledAppSummaries(context)
    }

    val apkPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            isAnalyzingApk = true
            geminiSecurityReport = null
            coroutineScope.launch {
                apkReport = inspectApkUri(context, uri)
                isAnalyzingApk = false
            }
        }
    }

    fun copyText(txt: String) {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("APK Test Studio", txt))
        Toast.makeText(context, "Panoya kopyalandı", Toast.LENGTH_SHORT).show()
    }

    fun runIntentTest(title: String, block: () -> String) {
        try {
            val detail = block()
            intentLogs = listOf(IntentTestLog(title, detail, true)) + intentLogs.take(29)
        } catch (e: Exception) {
            intentLogs = listOf(IntentTestLog(title, e.localizedMessage ?: "Intent başlatılamadı", false)) + intentLogs.take(29)
        }
    }

    fun auditApkWithGemini(report: ApkInspectionReport) {
        if (apiKey.isBlank()) {
            Toast.makeText(context, "Önce ayarlardan Gemini API anahtarı girin", Toast.LENGTH_SHORT).show()
            showSettings = true
            return
        }
        isAuditingSecurity = true
        geminiSecurityReport = null
        coroutineScope.launch {
            geminiSecurityReport = requestGeminiPermissionAudit(apiKey, report)
            isAuditingSecurity = false
        }
    }

    Scaffold(
        containerColor = Color(0xFF0B0D12),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("🧪 APK Test & Analiz Studio", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("APK Denetçi • Intent • Cihaz • Gemini", color = Color(0xFF8E8E93), fontSize = 11.sp)
                    }
                },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Ayarlar", tint = Color(0xFF0A84FF))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF121620))
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF121620)) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Description, null) },
                    label = { Text("APK", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.AutoMirrored.Filled.Send, null) },
                    label = { Text("Intent", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Apps, null) },
                    label = { Text("Uygulamalar", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.PhoneAndroid, null) },
                    label = { Text("Cihaz", fontSize = 11.sp) }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(12.dp)
        ) {
            when (selectedTab) {
                0 -> Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = Color(0xFF151922),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF252B3B), RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("📦 APK Dosya Analizörü & Kurulum Testi", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("Analiz etmek veya kurulum intent'ini test etmek için bir .apk dosyası seçin.", color = Color(0xFF9EA6B8), fontSize = 12.sp)
                            Button(
                                onClick = { apkPickerLauncher.launch("application/vnd.android.package-archive") },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("📂 .APK Dosyası Seç")
                            }
                        }
                    }

                    if (isAnalyzingApk) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    apkReport?.let { rep ->
                        Surface(
                            color = Color(0xFF151922),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF252B3B), RoundedCornerShape(16.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("📋 ${rep.appLabel} (${rep.fileName})", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text("Paket: ${rep.packageName}", color = Color(0xFF38BDF8), fontSize = 12.sp)
                                Text("Sürüm: ${rep.versionName} (${rep.versionCode}) • Boyut: ${formatBytes(rep.sizeBytes)}", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                                Text("SDK: minSdk ${rep.minSdk} / targetSdk ${rep.targetSdk}", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                                Text("SHA-256: ${rep.sha256Cert}", color = Color(0xFF94A3B8), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("zin Sayısı: ${rep.permissions.size}", color = Color(0xFFFBBF24), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

                                Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            val file = rep.localApkFile
                                            if (file != null && file.exists()) {
                                                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                                                    setDataAndType(Uri.fromFile(file), "application/vnd.android.package-archive")
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                                try {
                                                    context.startActivity(installIntent)
                                                } catch (e: Exception) {
                                                    Toast.makeText(context, "Kurulum başlatılamadı: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("📲 Yükleyiciyi Aç", fontSize = 12.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { auditApkWithGemini(rep) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("✨ Gemini Denetimi", fontSize = 12.sp)
                                    }
                                }

                                if (rep.permissions.isNotEmpty()) {
                                    HorizontalDivider(color = Color(0xFF252B3B), modifier = Modifier.padding(vertical = 4.dp))
                                    Text("stenen zinler:", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    rep.permissions.forEach { perm ->
                                        Text("• ${perm.substringAfterLast('.')}", color = Color(0xFF9EA6B8), fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }

                    if (isAuditingSecurity) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    geminiSecurityReport?.let { audit ->
                        Surface(
                            color = Color(0xFF172033),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF0A84FF), RoundedCornerShape(16.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("✨ Gemini zin & Güvenlik Raporu", color = Color(0xFF38BDF8), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Icon(Icons.Default.ContentCopy, null, tint = Color.White, modifier = Modifier.size(18.dp).clickable { copyText(audit) })
                                }
                                Text(audit, color = Color.White, fontSize = 12.sp)
                            }
                        }
                    }
                }

                1 -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = Color(0xFF151922),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF252B3B), RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("🔗 Intent & Deep Link Test Konsolu", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                value = targetPackage,
                                onValueChange = { targetPackage = it },
                                label = { Text("Hedef Paket Adı") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = shareTestText,
                                onValueChange = { shareTestText = it },
                                label = { Text("Paylaşım (ACTION_SEND) Metni") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = uriTestInput,
                                onValueChange = { uriTestInput = it },
                                label = { Text("URI / Web Bağlantısı") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        runIntentTest("Paket Başlatma: $targetPackage") {
                                            val launch = context.packageManager.getLaunchIntentForPackage(targetPackage.trim())
                                                ?: throw IllegalStateException("Paket bulunamadı veya launcher intent yok")
                                            context.startActivity(launch)
                                            "Başlatıldı: ${targetPackage.trim()}"
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("🚀 Uygulama Aç", fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        runIntentTest("Metin Paylaşımı (ACTION_SEND)") {
                                            val send = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, shareTestText)
                                                if (targetPackage.isNotBlank()) setPackage(targetPackage.trim())
                                            }
                                            context.startActivity(Intent.createChooser(send, "Test Paylaşımı"))
                                            "ACTION_SEND gönderildi"
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("📤 Paylaş Testi", fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        runIntentTest("URI Açma: $uriTestInput") {
                                            val fixed = if (!uriTestInput.contains("://")) "https://$uriTestInput" else uriTestInput
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fixed)))
                                            "Açıldı: $fixed"
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("🌐 URI Testi", fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    Text("Test Logları (${intentLogs.size})", color = Color(0xFF9EA6B8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(intentLogs) { log ->
                            Surface(
                                color = Color(0xFF151922),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().border(1.dp, if (log.success) Color(0xFF30D158).copy(alpha = 0.4f) else Color(0xFFFF453A).copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            ) {
                                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (log.success) Icons.Default.CheckCircle else Icons.Default.Error,
                                        contentDescription = null,
                                        tint = if (log.success) Color(0xFF30D158) else Color(0xFFFF453A),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(log.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text(log.detail, color = Color(0xFF9EA6B8), fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = appSearch,
                        onValueChange = { appSearch = it },
                        placeholder = { Text("Yüklü uygulama veya paket adı ara...", color = Color(0xFF8E8E93), fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = Color(0xFF8E8E93)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
                    val filtered = remember(installedApps, appSearch) {
                        if (appSearch.isBlank()) installedApps
                        else installedApps.filter { it.label.contains(appSearch, true) || it.packageName.contains(appSearch, true) }
                    }
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered, key = { it.packageName }) { app ->
                            Surface(
                                color = Color(0xFF151922),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF252B3B), RoundedCornerShape(12.dp))
                            ) {
                                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(app.label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(app.packageName, color = Color(0xFF38BDF8), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("v${app.versionName} • targetSdk ${app.targetSdk} • ${formatBytes(app.apkSizeBytes)} • ${app.permissionCount} izin", color = Color(0xFF9EA6B8), fontSize = 10.sp)
                                    }
                                    IconButton(onClick = {
                                        context.packageManager.getLaunchIntentForPackage(app.packageName)?.let { context.startActivity(it) }
                                    }) {
                                        Icon(Icons.Default.PlayArrow, "Başlat", tint = Color(0xFF30D158))
                                    }
                                    IconButton(onClick = {
                                        val detailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.parse("package:${app.packageName}")
                                        }
                                        context.startActivity(detailsIntent)
                                    }) {
                                        Icon(Icons.Default.Settings, "Ayarlar", tint = Color(0xFF0A84FF))
                                    }
                                }
                            }
                        }
                    }
                }

                else -> Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = Color(0xFF151922),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF252B3B), RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("📱 Canlı Cihaz & Donanım Test Kartı", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("Model: ${deviceMetrics.deviceModel}", color = Color(0xFFCBD5E1), fontSize = 13.sp)
                            Text("Android: ${deviceMetrics.androidVersion} (API ${deviceMetrics.sdkInt})", color = Color(0xFF38BDF8), fontSize = 13.sp)
                            Text("Ekran: ${deviceMetrics.resolutionDpi}", color = Color(0xFFCBD5E1), fontSize = 13.sp)
                            Text("Pil Seviyesi: %${deviceMetrics.batteryPercent}", color = Color(0xFF30D158), fontSize = 13.sp)
                            Text("Bellek (RAM): ${deviceMetrics.availMemMb} MB boş / ${deviceMetrics.totalMemMb} MB toplam", color = Color(0xFFFBBF24), fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        var tempKey by remember { mutableStateOf(apiKey) }
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = Color(0xFF151922),
            title = { Text("⚙️ Gemini API Ayarı", color = Color.White) },
            text = {
                OutlinedTextField(
                    value = tempKey,
                    onValueChange = { tempKey = it },
                    label = { Text("Gemini API Anahtarı") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    apiKey = tempKey.trim()
                    prefs.edit().putString("gemini_api_key", apiKey).apply()
                    showSettings = false
                    Toast.makeText(context, "API anahtarı kaydedildi", Toast.LENGTH_SHORT).show()
                }) {
                    Text("Kaydet")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSettings = false }) { Text("ptal", color = Color(0xFF9EA6B8)) }
            }
        )
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) "${DecimalFormat("0.0").format(mb)} MB" else "${bytes / 1024} KB"
}

fun collectDeviceMetrics(context: Context): DeviceMetrics {
    val dm = context.resources.displayMetrics
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    val batt = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mi = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mi)
    return DeviceMetrics(
        androidVersion = Build.VERSION.RELEASE ?: "Android",
        sdkInt = Build.VERSION.SDK_INT,
        deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
        resolutionDpi = "${dm.widthPixels}x${dm.heightPixels} (${dm.densityDpi} dpi)",
        batteryPercent = batt,
        availMemMb = mi.availMem / (1024 * 1024),
        totalMemMb = mi.totalMem / (1024 * 1024)
    )
}

suspend fun loadInstalledAppSummaries(context: Context): List<InstalledAppSummary> = withContext(Dispatchers.IO) {
    val pm = context.packageManager
    val mainIntent = Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
    val resolves = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()))
    } else {
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
    }

    resolves.mapNotNull { ri ->
        val pkg = ri.activityInfo.packageName
        try {
            val pi = getPackageInfoCompat(pm, pkg, PackageManager.GET_PERMISSIONS)
            val appInfo = pi.applicationInfo
            val size = appInfo?.sourceDir?.let { File(it).takeIf { f -> f.exists() }?.length() } ?: 0L
            InstalledAppSummary(
                label = ri.loadLabel(pm).toString(),
                packageName = pkg,
                versionName = pi.versionName ?: "-",
                targetSdk = appInfo?.targetSdkVersion ?: 0,
                apkSizeBytes = size,
                permissionCount = pi.requestedPermissions?.size ?: 0
            )
        } catch (_: Exception) {
            null
        }
    }.distinctBy { it.packageName }.sortedBy { it.label.lowercase(Locale("tr")) }
}

fun getPackageInfoCompat(pm: PackageManager, pkg: String, extraFlags: Int): PackageInfo {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(extraFlags.toLong()))
    } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(pkg, extraFlags)
    }
}

suspend fun inspectApkUri(context: Context, uri: Uri): ApkInspectionReport? = withContext(Dispatchers.IO) {
    try {
        var fileName = "inspect_target.apk"
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (c.moveToFirst() && idx >= 0) fileName = c.getString(idx) ?: fileName
        }
        val outFile = File(context.cacheDir, "inspected_latest.apk")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
        }
        if (!outFile.exists() || outFile.length() == 0L) return@withContext null

        val pm = context.packageManager
        val signFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val combinedFlags = PackageManager.GET_PERMISSIONS or signFlag
        val pi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(outFile.absolutePath, PackageManager.PackageInfoFlags.of(combinedFlags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(outFile.absolutePath, combinedFlags)
        } ?: return@withContext null

        val appInfo = pi.applicationInfo
        val label = appInfo?.let { pm.getApplicationLabel(it).toString() } ?: fileName
        val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pi.longVersionCode else {
            @Suppress("DEPRECATION")
            pi.versionCode.toLong()
        }
        val minSdkVal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) appInfo?.minSdkVersion ?: 0 else 0
        val targetSdkVal = appInfo?.targetSdkVersion ?: 0
        val perms = pi.requestedPermissions?.toList() ?: emptyList()

        val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pi.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            pi.signatures?.firstOrNull()?.toByteArray()
        }
        val sha256 = certBytes?.let { bytes ->
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            digest.joinToString(":") { b -> String.format(Locale.US, "%02X", b) }
        } ?: "Bilinmiyor"

        ApkInspectionReport(
            fileName = fileName,
            sizeBytes = outFile.length(),
            packageName = pi.packageName ?: "Bilinmiyor",
            appLabel = label,
            versionName = pi.versionName ?: "-",
            versionCode = vCode,
            minSdk = minSdkVal,
            targetSdk = targetSdkVal,
            permissions = perms,
            sha256Cert = sha256,
            localApkFile = outFile
        )
    } catch (_: Exception) {
        null
    }
}

suspend fun requestGeminiPermissionAudit(apiKey: String, report: ApkInspectionReport): String = withContext(Dispatchers.IO) {
    try {
        val permPreview = report.permissions.take(60).joinToString(", ")
        val prompt = """
            Şu Android APK analiz raporunu incele ve kısa, net Türkçe güvenlik/uyumluluk raporu yaz:
            - Uygulama: ${report.appLabel} (${report.packageName})
            - minSdk: ${report.minSdk}, targetSdk: ${report.targetSdk}
            - zinler (${report.permissions.size}): $permPreview
            Hassas/yüksek riskli izinleri ve önerileri maddeler halinde özetle.
        """.trimIndent()

        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-lite:generateContent?key=$apiKey")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
        }
        val body = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
        }
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val resText = (if (code in 200..299) conn.inputStream else conn.errorStream).bufferedReader().use { it.readText() }
        val json = JSONObject(resText)
        if (code !in 200..299) return@withContext "Hata ($code): ${json.optJSONObject("error")?.optString("message") ?: "API hatası"}"
        json.getJSONArray("candidates")
            .getJSONObject(0)
            .getJSONObject("content")
            .getJSONArray("parts")
            .getJSONObject(0)
            .getString("text")
    } catch (e: Exception) {
        "Bağlantı hatası: ${e.localizedMessage}"
    }
}
