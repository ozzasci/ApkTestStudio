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
import android.os.Environment
import android.os.StatFs
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipFile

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
    val md5Cert: String,
    val sha1Cert: String,
    val sha256Cert: String,
    val zipEntryCount: Int,
    val dexCount: Int,
    val nativeLibCount: Int,
    val activityCount: Int,
    val serviceCount: Int,
    val receiverCount: Int,
    val providerCount: Int,
    val localApkFile: File?
)

data class InstalledAppSummary(
    val label: String,
    val packageName: String,
    val versionName: String,
    val targetSdk: Int,
    val apkSizeBytes: Long,
    val permissions: List<String>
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
    val refreshRateHz: Int,
    val supportedAbis: String,
    val batteryPercent: Int,
    val availMemMb: Long,
    val totalMemMb: Long,
    val availStorageGb: String,
    val totalStorageGb: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val prefs = remember { getSharedPreferences("ApkTestStudioPrefs", Context.MODE_PRIVATE) }
            var isLightTheme by remember { mutableStateOf(prefs.getBoolean("light_theme", false)) }

            val scheme = if (isLightTheme) {
                lightColorScheme(
                    primary = Color(0xFF0A84FF),
                    secondary = Color(0xFF16A34A),
                    background = Color(0xFFF1F5F9),
                    surface = Color(0xFFFFFFFF)
                )
            } else {
                darkColorScheme(
                    primary = Color(0xFF0A84FF),
                    secondary = Color(0xFF30D158),
                    background = Color(0xFF0B0D12),
                    surface = Color(0xFF151922)
                )
            }

            MaterialTheme(colorScheme = scheme) {
                ApkTesterStudioApp(
                    isLightTheme = isLightTheme,
                    onToggleTheme = {
                        isLightTheme = !isLightTheme
                        prefs.edit().putBoolean("light_theme", isLightTheme).apply()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApkTesterStudioApp(
    isLightTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ApkTestStudioPrefs", Context.MODE_PRIVATE) }
    val coroutineScope = rememberCoroutineScope()

    val bgColor = if (isLightTheme) Color(0xFFF1F5F9) else Color(0xFF0B0D12)
    val barColor = if (isLightTheme) Color(0xFFFFFFFF) else Color(0xFF121620)
    val cardColor = if (isLightTheme) Color(0xFFFFFFFF) else Color(0xFF151922)
    val altCardColor = if (isLightTheme) Color(0xFFE0F2FE) else Color(0xFF172033)
    val borderColor = if (isLightTheme) Color(0xFFCBD5E1) else Color(0xFF252B3B)
    val textPrimary = if (isLightTheme) Color(0xFF0F172A) else Color.White
    val textSecondary = if (isLightTheme) Color(0xFF475569) else Color(0xFF9EA6B8)

    var selectedTab by remember { mutableIntStateOf(0) }
    var apiKey by remember { mutableStateOf(prefs.getString("gemini_api_key", "") ?: "") }
    var showSettings by remember { mutableStateOf(false) }

    var apkReport by remember { mutableStateOf<ApkInspectionReport?>(null) }
    var compareApkReport by remember { mutableStateOf<ApkInspectionReport?>(null) }
    var isAnalyzingApk by remember { mutableStateOf(false) }
    var geminiSecurityReport by remember { mutableStateOf<String?>(null) }
    var isAuditingSecurity by remember { mutableStateOf(false) }
    var historyItems by remember { mutableStateOf(loadReportHistory(prefs)) }

    var targetPackage by remember { mutableStateOf("com.example.aihublauncher") }
    var shareTestText by remember { mutableStateOf("Test metni: APK Test Studio v2.2 & AIHubLauncher doğrulaması.") }
    var uriTestInput by remember { mutableStateOf("https://github.com") }
    var extraKey by remember { mutableStateOf("test_source") }
    var extraValue by remember { mutableStateOf("apk_test_studio_v2_2") }
    var intentLogs by remember { mutableStateOf<List<IntentTestLog>>(emptyList()) }
    var onlyFailedLogs by remember { mutableStateOf(false) }

    var installedApps by remember { mutableStateOf<List<InstalledAppSummary>>(emptyList()) }
    var appSearch by remember { mutableStateOf("") }
    var permFilter by remember { mutableStateOf("ALL") }

    val deviceMetrics = remember { collectDeviceMetrics(context) }

    LaunchedEffect(Unit) {
        installedApps = loadInstalledAppSummaries(context)
    }

    val apkPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            isAnalyzingApk = true
            geminiSecurityReport = null
            coroutineScope.launch {
                val rep = inspectApkUri(context, uri, "inspected_primary.apk")
                apkReport = rep
                if (rep != null) {
                    val stamp = SimpleDateFormat("dd.MM HH:mm", Locale("tr")).format(Date())
                    val entry = "$stamp • ${rep.appLabel} (${rep.packageName}) v${rep.versionName} (${rep.versionCode}) • ${rep.permissions.size} izin"
                    val updated = (listOf(entry) + historyItems.filterNot { it.contains(rep.packageName) && it.contains("v${rep.versionName}") }).take(8)
                    historyItems = updated
                    saveReportHistory(prefs, updated)
                }
                isAnalyzingApk = false
            }
        }
    }

    val compareApkPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            isAnalyzingApk = true
            coroutineScope.launch {
                compareApkReport = inspectApkUri(context, uri, "inspected_compare.apk")
                isAnalyzingApk = false
            }
        }
    }

    fun copyText(txt: String) {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("APK Test Studio", txt))
        Toast.makeText(context, "Panoya kopyalandı", Toast.LENGTH_SHORT).show()
    }

    fun shareText(title: String, txt: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, txt)
        }
        context.startActivity(Intent.createChooser(send, title))
    }

    fun runIntentTest(title: String, block: () -> String) {
        try {
            val detail = block()
            intentLogs = listOf(IntentTestLog(title, detail, true)) + intentLogs.take(39)
        } catch (e: Exception) {
            intentLogs = listOf(IntentTestLog(title, e.localizedMessage ?: "Intent başlatılamadı", false)) + intentLogs.take(39)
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
        containerColor = bgColor,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("🧪 APK Test & Analiz Studio v2.2", color = textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Diff • MD5/SHA1/256 • Bileşenler • Extra • Geçmiş", color = textSecondary, fontSize = 11.sp)
                    }
                },
                actions = {
                    IconButton(onClick = onToggleTheme) {
                        Icon(Icons.Default.LightMode, contentDescription = "Tema", tint = Color(0xFFF59E0B))
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Ayarlar", tint = Color(0xFF0A84FF))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = barColor)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = barColor) {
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
                        color = cardColor,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("📦 APK Dosya Analizörü & Sürüm Karşılaştırma", color = textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("Ana APK dosyasını inceleyin; sertifika parmak izlerini (MD5/SHA-1/SHA-256) ve manifest bileşenlerini görün.", color = textSecondary, fontSize = 12.sp)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { apkPickerLauncher.launch("application/vnd.android.package-archive") },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("📂 Ana APK Seç", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { compareApkPickerLauncher.launch("application/vnd.android.package-archive") },
                                    enabled = apkReport != null,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.CompareArrows, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("2. APK (Diff)", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    if (isAnalyzingApk) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    apkReport?.let { rep ->
                        val summaryText = "Uygulama: ${rep.appLabel}\nPaket: ${rep.packageName}\nSürüm: ${rep.versionName} (${rep.versionCode})\nSDK: min ${rep.minSdk} / target ${rep.targetSdk}\nBileşenler: ${rep.activityCount} Activity, ${rep.serviceCount} Service, ${rep.receiverCount} Receiver, ${rep.providerCount} Provider\nZIP: ${rep.zipEntryCount} dosya, ${rep.dexCount} DEX, ${rep.nativeLibCount} native lib\nMD5: ${rep.md5Cert}\nSHA-1: ${rep.sha1Cert}\nSHA-256: ${rep.sha256Cert}\nİzinler: ${rep.permissions.joinToString(", ")}"
                        Surface(
                            color = cardColor,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, RoundedCornerShape(16.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("📋 ${rep.appLabel} (${rep.fileName})", color = textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Icon(Icons.Default.Share, "Paylaş", tint = Color(0xFF0A84FF), modifier = Modifier.size(20.dp).clickable { shareText("APK Raporu: ${rep.appLabel}", summaryText) })
                                        Icon(Icons.Default.ContentCopy, "Raporu Kopyala", tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp).clickable { copyText(summaryText) })
                                    }
                                }
                                Text("Paket: ${rep.packageName}", color = Color(0xFF0A84FF), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Text("Sürüm: ${rep.versionName} (${rep.versionCode}) • Boyut: ${formatBytes(rep.sizeBytes)}", color = textPrimary, fontSize = 12.sp)
                                Text("SDK: minSdk ${rep.minSdk} / targetSdk ${rep.targetSdk}", color = textPrimary, fontSize = 12.sp)
                                Text("Bileşenler: ${rep.activityCount} Activity • ${rep.serviceCount} Service • ${rep.receiverCount} Receiver • ${rep.providerCount} Provider", color = textSecondary, fontSize = 11.sp)
                                Text("ZIP İçeriği: ${rep.zipEntryCount} dosya • ${rep.dexCount} DEX • ${rep.nativeLibCount} Native (.so)", color = Color(0xFF16A34A), fontSize = 12.sp)
                                Text("MD5: ${rep.md5Cert}", color = textSecondary, fontSize = 10.sp)
                                Text("SHA-1: ${rep.sha1Cert}", color = textSecondary, fontSize = 10.sp)
                                Text("SHA-256: ${rep.sha256Cert}", color = textSecondary, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("İzin Sayısı: ${rep.permissions.size}", color = Color(0xFFD97706), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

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
                                    HorizontalDivider(color = borderColor, modifier = Modifier.padding(vertical = 4.dp))
                                    Text("İstenen İzinler:", color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    rep.permissions.forEach { perm ->
                                        Text("• ${perm.substringAfterLast('.')}", color = textSecondary, fontSize = 11.sp)
                                    }
                                }
                            }
                        }

                        compareApkReport?.let { cmp ->
                            val addedPerms = cmp.permissions.filterNot { rep.permissions.contains(it) }
                            val removedPerms = rep.permissions.filterNot { cmp.permissions.contains(it) }
                            val sameCert = rep.sha256Cert == cmp.sha256Cert
                            val diffBytes = cmp.sizeBytes - rep.sizeBytes
                            val diffSign = if (diffBytes >= 0) "+${formatBytes(diffBytes)}" else "-${formatBytes(-diffBytes)}"

                            Surface(
                                color = altCardColor,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF0A84FF), RoundedCornerShape(16.dp))
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("⚖️ APK Karşılaştırma (Diff)", color = Color(0xFF0A84FF), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                        TextButton(onClick = { compareApkReport = null }, contentPadding = PaddingValues(0.dp)) {
                                            Text("Kapat", fontSize = 11.sp, color = textSecondary)
                                        }
                                    }
                                    Text("1. APK: ${rep.fileName} (v${rep.versionName} / ${rep.versionCode})", color = textPrimary, fontSize = 12.sp)
                                    Text("2. APK: ${cmp.fileName} (v${cmp.versionName} / ${cmp.versionCode})", color = textPrimary, fontSize = 12.sp)
                                    Text("Boyut Farkı: $diffSign (${formatBytes(rep.sizeBytes)} → ${formatBytes(cmp.sizeBytes)})", color = textPrimary, fontSize = 12.sp)
                                    Text(
                                        text = if (sameCert) "İmza (SHA-256): Aynı (Güncelleme uyumlu)" else "İmza (SHA-256): FARKLI (Doğrudan üstüne kurulamaz!)",
                                        color = if (sameCert) Color(0xFF16A34A) else Color(0xFFDC2626),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text("Eklenen İzinler (${addedPerms.size}): ${if (addedPerms.isEmpty()) "Yok" else addedPerms.joinToString(", ") { it.substringAfterLast('.') }}", color = Color(0xFFD97706), fontSize = 11.sp)
                                    Text("Kaldırılan İzinler (${removedPerms.size}): ${if (removedPerms.isEmpty()) "Yok" else removedPerms.joinToString(", ") { it.substringAfterLast('.') }}", color = textSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    if (isAuditingSecurity) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    geminiSecurityReport?.let { audit ->
                        Surface(
                            color = altCardColor,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF0A84FF), RoundedCornerShape(16.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("✨ Gemini İzin & Güvenlik Raporu", color = Color(0xFF0A84FF), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Icon(Icons.Default.ContentCopy, null, tint = textPrimary, modifier = Modifier.size(18.dp).clickable { copyText(audit) })
                                }
                                Text(audit, color = textPrimary, fontSize = 12.sp)
                            }
                        }
                    }

                    if (historyItems.isNotEmpty()) {
                        Surface(
                            color = cardColor,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, RoundedCornerShape(16.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.History, null, tint = Color(0xFF0A84FF), modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Son İncelenen APK Geçmişi (${historyItems.size})", color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                    TextButton(
                                        onClick = {
                                            historyItems = emptyList()
                                            saveReportHistory(prefs, emptyList())
                                        },
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Text("Temizle", fontSize = 11.sp, color = textSecondary)
                                    }
                                }
                                historyItems.forEach { item ->
                                    Text("• $item", color = textSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                1 -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = cardColor,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("🔗 Intent, Extra & Deep Link Konsolu", color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    TextButton(
                                        onClick = { targetPackage = "com.example.aihublauncher" },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Text("AIHub", fontSize = 11.sp, color = Color(0xFF0A84FF))
                                    }
                                    TextButton(
                                        onClick = {
                                            runIntentTest("Arama Ekranı (ACTION_DIAL)") {
                                                context.startActivity(Intent(Intent.ACTION_DIAL))
                                                "Sistem arama ekranı açıldı"
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Text("DIAL", fontSize = 11.sp, color = Color(0xFF16A34A))
                                    }
                                    TextButton(
                                        onClick = {
                                            runIntentTest("Konum Intent (geo:)") {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:39.9334,32.8597?q=Ankara")))
                                                "Harita intent gönderildi"
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Text("GEO", fontSize = 11.sp, color = Color(0xFFD97706))
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = targetPackage,
                                onValueChange = { targetPackage = it },
                                label = { Text("Hedef Paket Adı") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = extraKey,
                                    onValueChange = { extraKey = it },
                                    label = { Text("Extra Anahtar") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = extraValue,
                                    onValueChange = { extraValue = it },
                                    label = { Text("Extra Değer") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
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
                                            if (extraKey.isNotBlank()) launch.putExtra(extraKey.trim(), extraValue)
                                            context.startActivity(launch)
                                            "Başlatıldı: ${targetPackage.trim()} (${extraKey.trim()}=$extraValue)"
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("🚀 Aç", fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        runIntentTest("Metin Paylaşımı (ACTION_SEND)") {
                                            val send = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, shareTestText)
                                                if (extraKey.isNotBlank()) putExtra(extraKey.trim(), extraValue)
                                                if (targetPackage.isNotBlank()) setPackage(targetPackage.trim())
                                            }
                                            context.startActivity(Intent.createChooser(send, "Test Paylaşımı"))
                                            "ACTION_SEND gönderildi"
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("📤 Paylaş", fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        runIntentTest("URI Açma: $uriTestInput") {
                                            val fixed = if (!uriTestInput.contains("://")) "https://$uriTestInput" else uriTestInput
                                            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(fixed)).apply {
                                                if (extraKey.isNotBlank()) putExtra(extraKey.trim(), extraValue)
                                            }
                                            context.startActivity(viewIntent)
                                            "Açıldı: $fixed"
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("🌐 URI", fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Test Logları (${intentLogs.size})", color = textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { onlyFailedLogs = !onlyFailedLogs }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                Text(if (onlyFailedLogs) "Sadece Hatalar" else "Tümü", fontSize = 11.sp, color = Color(0xFF0A84FF))
                            }
                            if (intentLogs.isNotEmpty()) {
                                val allLogsTxt = intentLogs.joinToString("\n") { "${if (it.success) "[OK]" else "[ERR]"} ${it.title}: ${it.detail}" }
                                IconButton(
                                    onClick = { shareText("APK Test Studio Intent Logları", allLogsTxt) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Share, "Logları Dışa Aktar", tint = textSecondary, modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = { copyText(allLogsTxt) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, "Logları Kopyala", tint = textSecondary, modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { intentLogs = emptyList() }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Delete, "Logları Temizle", tint = textSecondary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    val shownLogs = if (onlyFailedLogs) intentLogs.filter { !it.success } else intentLogs
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(shownLogs) { log ->
                            Surface(
                                color = cardColor,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().border(1.dp, if (log.success) Color(0xFF16A34A).copy(alpha = 0.45f) else Color(0xFFDC2626).copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            ) {
                                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (log.success) Icons.Default.CheckCircle else Icons.Default.Error,
                                        contentDescription = null,
                                        tint = if (log.success) Color(0xFF16A34A) else Color(0xFFDC2626),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(log.title, color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text(log.detail, color = textSecondary, fontSize = 11.sp)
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
                        placeholder = { Text("Yüklü uygulama veya paket adı ara...", color = textSecondary, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = textSecondary) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ALL" to "Tümü", "INTERNET" to "İnternet", "CAMERA" to "Kamera", "INSTALL" to "APK Kur").forEach { (key, title) ->
                            FilterChip(
                                selected = permFilter == key,
                                onClick = { permFilter = key },
                                label = { Text(title, fontSize = 11.sp) }
                            )
                        }
                    }
                    val filtered = remember(installedApps, appSearch, permFilter) {
                        installedApps.filter { app ->
                            val matchesQuery = appSearch.isBlank() ||
                                app.label.contains(appSearch, true) ||
                                app.packageName.contains(appSearch, true)
                            val matchesPerm = when (permFilter) {
                                "INTERNET" -> app.permissions.any { it.endsWith(".INTERNET") }
                                "CAMERA" -> app.permissions.any { it.endsWith(".CAMERA") }
                                "INSTALL" -> app.permissions.any { it.contains("REQUEST_INSTALL_PACKAGES") }
                                else -> true
                            }
                            matchesQuery && matchesPerm
                        }
                    }
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered, key = { it.packageName }) { app ->
                            Surface(
                                color = cardColor,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, RoundedCornerShape(12.dp))
                            ) {
                                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(app.label, color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(app.packageName, color = Color(0xFF0A84FF), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("v${app.versionName} • targetSdk ${app.targetSdk} • ${formatBytes(app.apkSizeBytes)} • ${app.permissions.size} izin", color = textSecondary, fontSize = 10.sp)
                                    }
                                    IconButton(onClick = {
                                        context.packageManager.getLaunchIntentForPackage(app.packageName)?.let { context.startActivity(it) }
                                    }) {
                                        Icon(Icons.Default.PlayArrow, "Başlat", tint = Color(0xFF16A34A))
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
                    val hubInstalled = installedApps.any { it.packageName == "com.example.aihublauncher" }
                    Surface(
                        color = cardColor,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("📱 Canlı Cihaz & Donanım Test Kartı", color = textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("Model: ${deviceMetrics.deviceModel}", color = textPrimary, fontSize = 13.sp)
                            Text("Android: ${deviceMetrics.androidVersion} (API ${deviceMetrics.sdkInt})", color = Color(0xFF0A84FF), fontSize = 13.sp)
                            Text("CPU / ABI: ${deviceMetrics.supportedAbis}", color = textPrimary, fontSize = 13.sp)
                            Text("Ekran: ${deviceMetrics.resolutionDpi} • ${deviceMetrics.refreshRateHz} Hz", color = textPrimary, fontSize = 13.sp)
                            Text("Pil Seviyesi: %${deviceMetrics.batteryPercent}", color = Color(0xFF16A34A), fontSize = 13.sp)
                            Text("Bellek (RAM): ${deviceMetrics.availMemMb} MB boş / ${deviceMetrics.totalMemMb} MB toplam", color = Color(0xFFD97706), fontSize = 13.sp)
                            Text("Depolama: ${deviceMetrics.availStorageGb} GB boş / ${deviceMetrics.totalStorageGb} GB toplam", color = textPrimary, fontSize = 13.sp)
                            HorizontalDivider(color = borderColor)
                            Text(
                                text = if (hubInstalled) "AIHubLauncher Durumu: Yüklü (com.example.aihublauncher)" else "AIHubLauncher Durumu: Yüklü değil veya listelenmedi",
                                color = if (hubInstalled) Color(0xFF16A34A) else textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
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
            containerColor = cardColor,
            title = { Text("⚙️ Gemini API Ayarı (v2.2)", color = textPrimary) },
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
                TextButton(onClick = { showSettings = false }) { Text("İptal", color = textSecondary) }
            }
        )
    }
}

fun loadReportHistory(prefs: android.content.SharedPreferences): List<String> {
    val raw = prefs.getString("apk_history_json", "[]") ?: "[]"
    return try {
        val arr = JSONArray(raw)
        List(arr.length()) { idx -> arr.getString(idx) }
    } catch (_: Exception) {
        emptyList()
    }
}

fun saveReportHistory(prefs: android.content.SharedPreferences, items: List<String>) {
    val arr = JSONArray()
    items.forEach { arr.put(it) }
    prefs.edit().putString("apk_history_json", arr.toString()).apply()
}

fun digestHex(bytes: ByteArray, algorithm: String): String {
    val digest = MessageDigest.getInstance(algorithm).digest(bytes)
    return digest.joinToString(":") { b -> String.format(Locale.US, "%02X", b) }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) "${DecimalFormat("0.0").format(mb)} MB" else "${bytes / 1024} KB"
}

fun collectDeviceMetrics(context: Context): DeviceMetrics {
    val dm = context.resources.displayMetrics
    val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    @Suppress("DEPRECATION")
    val refreshHz = wm.defaultDisplay?.refreshRate?.toInt() ?: 60
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    val batt = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mi = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mi)

    val stat = StatFs(Environment.getDataDirectory().path)
    val availGb = DecimalFormat("0.0").format(stat.availableBytes / (1024.0 * 1024.0 * 1024.0))
    val totalGb = DecimalFormat("0.0").format(stat.totalBytes / (1024.0 * 1024.0 * 1024.0))

    return DeviceMetrics(
        androidVersion = Build.VERSION.RELEASE ?: "Android",
        sdkInt = Build.VERSION.SDK_INT,
        deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
        resolutionDpi = "${dm.widthPixels}x${dm.heightPixels} (${dm.densityDpi} dpi)",
        refreshRateHz = refreshHz,
        supportedAbis = Build.SUPPORTED_ABIS.joinToString(", "),
        batteryPercent = batt,
        availMemMb = mi.availMem / (1024 * 1024),
        totalMemMb = mi.totalMem / (1024 * 1024),
        availStorageGb = availGb,
        totalStorageGb = totalGb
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
                permissions = pi.requestedPermissions?.toList() ?: emptyList()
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

suspend fun inspectApkUri(context: Context, uri: Uri, cacheFileName: String): ApkInspectionReport? = withContext(Dispatchers.IO) {
    try {
        var fileName = "inspect_target.apk"
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (c.moveToFirst() && idx >= 0) fileName = c.getString(idx) ?: fileName
        }
        val outFile = File(context.cacheDir, cacheFileName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
        }
        if (!outFile.exists() || outFile.length() == 0L) return@withContext null

        var zipCount = 0
        var dexFiles = 0
        var nativeLibs = 0
        ZipFile(outFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val name = entries.nextElement().name
                zipCount++
                if (name.endsWith(".dex")) dexFiles++
                if (name.startsWith("lib/") && name.endsWith(".so")) nativeLibs++
            }
        }

        val pm = context.packageManager
        val signFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val combinedFlags = PackageManager.GET_PERMISSIONS or
            PackageManager.GET_ACTIVITIES or
            PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS or
            PackageManager.GET_PROVIDERS or
            signFlag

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
        val md5 = certBytes?.let { digestHex(it, "MD5") } ?: "Bilinmiyor"
        val sha1 = certBytes?.let { digestHex(it, "SHA-1") } ?: "Bilinmiyor"
        val sha256 = certBytes?.let { digestHex(it, "SHA-256") } ?: "Bilinmiyor"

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
            md5Cert = md5,
            sha1Cert = sha1,
            sha256Cert = sha256,
            zipEntryCount = zipCount,
            dexCount = dexFiles,
            nativeLibCount = nativeLibs,
            activityCount = pi.activities?.size ?: 0,
            serviceCount = pi.services?.size ?: 0,
            receiverCount = pi.receivers?.size ?: 0,
            providerCount = pi.providers?.size ?: 0,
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
            - Bileşenler: ${report.activityCount} Activity, ${report.serviceCount} Service, ${report.receiverCount} Receiver, ${report.providerCount} Provider
            - ZIP: ${report.zipEntryCount} dosya, ${report.dexCount} DEX, ${report.nativeLibCount} native lib
            - İzinler (${report.permissions.size}): $permPreview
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
