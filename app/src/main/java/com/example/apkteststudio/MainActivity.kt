package com.example.apkteststudio

import android.app.Activity
import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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

data class PermissionAuditResult(
    val packageName: String,
    val installed: Boolean,
    val requestedCount: Int,
    val grantedCount: Int,
    val missingPermissions: List<String>
)

data class DeviceMetrics(
    val androidVersion: String,
    val sdkInt: Int,
    val deviceModel: String,
    val resolutionDpi: String,
    val refreshRateHz: Int,
    val fontScale: String,
    val supportedAbis: String,
    val networkType: String,
    val hasValidatedInternet: Boolean,
    val locationEnabled: Boolean,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val isPowerSaveMode: Boolean,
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
    val activity = remember(context) { context as? Activity }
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
    var landscapeLocked by remember { mutableStateOf(false) }

    var apkReport by remember { mutableStateOf<ApkInspectionReport?>(null) }
    var compareApkReport by remember { mutableStateOf<ApkInspectionReport?>(null) }
    var isAnalyzingApk by remember { mutableStateOf(false) }
    var geminiSecurityReport by remember { mutableStateOf<String?>(null) }
    var isAuditingSecurity by remember { mutableStateOf(false) }
    var historyItems by remember { mutableStateOf(loadReportHistory(prefs)) }

    var targetPackage by remember { mutableStateOf("com.example.aihublauncher") }
    var shareTestText by remember { mutableStateOf("Test metni: APK Test Studio v2.3 & AIHubLauncher doğrulaması.") }
    var uriTestInput by remember { mutableStateOf("https://github.com") }
    var extraKey by remember { mutableStateOf("test_source") }
    var extraValue by remember { mutableStateOf("apk_test_studio_v2_3") }
    var intentLogs by remember { mutableStateOf<List<IntentTestLog>>(emptyList()) }
    var onlyFailedLogs by remember { mutableStateOf(false) }

    var installedApps by remember { mutableStateOf<List<InstalledAppSummary>>(emptyList()) }
    var appSearch by remember { mutableStateOf("") }
    var permFilter by remember { mutableStateOf("ALL") }

    var deviceMetrics by remember { mutableStateOf(collectDeviceMetrics(context)) }
    var permAudit by remember { mutableStateOf(auditTargetPackagePermissions(context, "com.example.aihublauncher")) }

    LaunchedEffect(Unit) {
        deviceMetrics = collectDeviceMetrics(context)
        permAudit = auditTargetPackagePermissions(context, targetPackage)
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
        try {
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText("APK Test Studio", txt))
            Toast.makeText(context, "Panoya kopyalandı", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
        }
    }

    fun shareText(title: String, txt: String) {
        try {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, txt)
            }
            context.startActivity(Intent.createChooser(send, title))
        } catch (_: Exception) {
        }
    }

    fun openSystemSetting(action: String, label: String) {
        try {
            val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "$label ekranı açılamadı", Toast.LENGTH_SHORT).show()
        }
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
                        Text("🧪 APK Test & Analiz Studio v2.3", color = textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Cihaz Tanılama • Ağ/Pil • Ayar Kısayolları", color = textSecondary, fontSize = 11.sp)
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            val act = activity ?: return@TextButton
                            landscapeLocked = !landscapeLocked
                            act.requestedOrientation = if (landscapeLocked) {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            }
                            Toast.makeText(
                                context,
                                if (landscapeLocked) "Yatay yön kilitlendi" else "Otomatik yön açıldı",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp)
                    ) {
                        Text(
                            if (landscapeLocked) "Yatay" else "Dikey",
                            fontSize = 11.sp,
                            color = if (landscapeLocked) Color(0xFF16A34A) else textSecondary
                        )
                    }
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
                    onClick = {
                        deviceMetrics = collectDeviceMetrics(context)
                        permAudit = auditTargetPackagePermissions(context, targetPackage)
                        selectedTab = 3
                    },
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
                                        onClick = {
                                            targetPackage = "com.example.aihublauncher"
                                            permAudit = auditTargetPackagePermissions(context, targetPackage)
                                        },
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
                                onValueChange = {
                                    targetPackage = it
                                    permAudit = auditTargetPackagePermissions(context, it.trim())
                                },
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
                                        try {
                                            context.packageManager.getLaunchIntentForPackage(app.packageName)?.let { context.startActivity(it) }
                                        } catch (_: Exception) {
                                        }
                                    }) {
                                        Icon(Icons.Default.PlayArrow, "Başlat", tint = Color(0xFF16A34A))
                                    }
                                    IconButton(onClick = {
                                        try {
                                            val detailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = Uri.parse("package:${app.packageName}")
                                            }
                                            context.startActivity(detailsIntent)
                                        } catch (_: Exception) {
                                        }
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
                        color = cardColor,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("📱 Canlı Cihaz, Ağ & Pil Tanılama", color = textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                IconButton(
                                    onClick = {
                                        deviceMetrics = collectDeviceMetrics(context)
                                        permAudit = auditTargetPackagePermissions(context, targetPackage)
                                        Toast.makeText(context, "Cihaz verileri güncellendi", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Yenile", tint = Color(0xFF0A84FF))
                                }
                            }
                            Text("Model: ${deviceMetrics.deviceModel}", color = textPrimary, fontSize = 13.sp)
                            Text("Android: ${deviceMetrics.androidVersion} (API ${deviceMetrics.sdkInt})", color = Color(0xFF0A84FF), fontSize = 13.sp)
                            Text("CPU / ABI: ${deviceMetrics.supportedAbis}", color = textPrimary, fontSize = 13.sp)
                            Text("Ekran: ${deviceMetrics.resolutionDpi} • ${deviceMetrics.refreshRateHz} Hz • Yazı: ${deviceMetrics.fontScale}", color = textPrimary, fontSize = 12.sp)
                            Text(
                                "Ağ: ${deviceMetrics.networkType} (${if (deviceMetrics.hasValidatedInternet) "İnternet Aktif" else "İnternet Doğrulanmadı"}) • Konum: ${if (deviceMetrics.locationEnabled) "Açık" else "Kapalı"}",
                                color = if (deviceMetrics.hasValidatedInternet) Color(0xFF16A34A) else Color(0xFFD97706),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "Pil: %${deviceMetrics.batteryPercent} • ${if (deviceMetrics.isCharging) "Şarj Oluyor" else "Pilde"} • Tasarruf: ${if (deviceMetrics.isPowerSaveMode) "Açık" else "Kapalı"}",
                                color = Color(0xFF16A34A),
                                fontSize = 12.sp
                            )
                            Text("RAM: ${deviceMetrics.availMemMb} MB boş / ${deviceMetrics.totalMemMb} MB toplam", color = Color(0xFFD97706), fontSize = 13.sp)
                            Text("Depolama: ${deviceMetrics.availStorageGb} GB boş / ${deviceMetrics.totalStorageGb} GB toplam", color = textPrimary, fontSize = 13.sp)
                        }
                    }

                    Surface(
                        color = cardColor,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("🛡️ Hedef Paket İzin Durumu (${permAudit.packageName})", color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            if (!permAudit.installed) {
                                Text("Paket cihazda yüklü değil.", color = textSecondary, fontSize = 12.sp)
                            } else {
                                Text(
                                    "İstenen: ${permAudit.requestedCount} • Verilmiş: ${permAudit.grantedCount}",
                                    color = Color(0xFF0A84FF),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val missingPreview = if (permAudit.missingPermissions.isEmpty()) {
                                    "Eksik izin yok"
                                } else {
                                    permAudit.missingPermissions.joinToString(", ") { it.substringAfterLast('.') }
                                }
                                Text("Henüz Verilmemiş / Özel İzinler: $missingPreview", color = textSecondary, fontSize = 11.sp)
                            }
                        }
                    }

                    Surface(
                        color = cardColor,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("⚙️ Hızlı Sistem Ayarları Kısayolları", color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { openSystemSetting(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "Geliştirici Seçenekleri") },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Geliştirici", fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val s = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES
                                        } else {
                                            Settings.ACTION_SECURITY_SETTINGS
                                        }
                                        openSystemSetting(s, "Bilinmeyen Kaynaklar")
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("APK Kurulum", fontSize = 11.sp)
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { openSystemSetting(Settings.ACTION_HOME_SETTINGS, "Ana Ekran Ayarları") },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Ana Ekran", fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = { openSystemSetting(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi Ayarları") },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Wi-Fi / Ağ", fontSize = 11.sp)
                                }
                            }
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
            title = { Text("⚙️ Gemini API Ayarı (v2.3)", color = textPrimary) },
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

fun auditTargetPackagePermissions(context: Context, packageName: String): PermissionAuditResult {
    val cleanPkg = packageName.trim()
    if (cleanPkg.isBlank()) {
        return PermissionAuditResult("-", installed = false, requestedCount = 0, grantedCount = 0, missingPermissions = emptyList())
    }
    return try {
        val pm = context.packageManager
        val pi = getPackageInfoCompat(pm, cleanPkg, PackageManager.GET_PERMISSIONS)
        val requested = pi.requestedPermissions?.toList() ?: emptyList()
        val granted = requested.filter { perm ->
            try {
                pm.checkPermission(perm, cleanPkg) == PackageManager.PERMISSION_GRANTED
            } catch (_: Exception) {
                false
            }
        }
        val missing = requested.filterNot { granted.contains(it) }
        PermissionAuditResult(
            packageName = cleanPkg,
            installed = true,
            requestedCount = requested.size,
            grantedCount = granted.size,
            missingPermissions = missing
        )
    } catch (_: Exception) {
        PermissionAuditResult(
            packageName = cleanPkg,
            installed = false,
            requestedCount = 0,
            grantedCount = 0,
            missingPermissions = emptyList()
        )
    }
}

fun loadReportHistory(prefs: SharedPreferences): List<String> {
    val raw = prefs.getString("apk_history_json", "[]") ?: "[]"
    return try {
        val arr = JSONArray(raw)
        List(arr.length()) { idx -> arr.getString(idx) }
    } catch (_: Exception) {
        emptyList()
    }
}

fun saveReportHistory(prefs: SharedPreferences, items: List<String>) {
    try {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        prefs.edit().putString("apk_history_json", arr.toString()).apply()
    } catch (_: Exception) {
    }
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
    val cfg = context.resources.configuration
    val dm = context.resources.displayMetrics
    val refreshHz = try {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        @Suppress("DEPRECATION")
        wm?.defaultDisplay?.refreshRate?.toInt() ?: 60
    } catch (_: Exception) {
        60
    }

    val batt = try {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 0
    } catch (_: Exception) {
        0
    }

    val charging = try {
        val battIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = battIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    } catch (_: Exception) {
        false
    }

    val powerSave = try {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isPowerSaveMode == true
    } catch (_: Exception) {
        false
    }

    var netType = "Bilinmiyor"
    var validatedInternet = false
    try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNet = cm?.activeNetwork
        val caps = activeNet?.let { cm.getNetworkCapabilities(it) }
        netType = when {
            caps == null -> "Bağlantı Yok"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobil Veri"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Diğer"
        }
        validatedInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    } catch (_: Exception) {
    }

    val locOn = try {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val gps = lm?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
        val net = lm?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true
        gps || net
    } catch (_: Exception) {
        false
    }

    var availMb = 0L
    var totalMb = 0L
    try {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        availMb = mi.availMem / (1024 * 1024)
        totalMb = mi.totalMem / (1024 * 1024)
    } catch (_: Exception) {
    }

    var availGb = "0.0"
    var totalGb = "0.0"
    try {
        val stat = StatFs(Environment.getDataDirectory().path)
        availGb = DecimalFormat("0.0").format(stat.availableBytes / (1024.0 * 1024.0 * 1024.0))
        totalGb = DecimalFormat("0.0").format(stat.totalBytes / (1024.0 * 1024.0 * 1024.0))
    } catch (_: Exception) {
    }

    val abis = try {
        Build.SUPPORTED_ABIS?.joinToString(", ") ?: "-"
    } catch (_: Exception) {
        "-"
    }

    return DeviceMetrics(
        androidVersion = Build.VERSION.RELEASE ?: "Android",
        sdkInt = Build.VERSION.SDK_INT,
        deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
        resolutionDpi = "${dm.widthPixels}x${dm.heightPixels} (${dm.densityDpi} dpi)",
        refreshRateHz = refreshHz,
        fontScale = "${DecimalFormat("0.0#").format(cfg.fontScale)}x",
        supportedAbis = abis,
        networkType = netType,
        hasValidatedInternet = validatedInternet,
        locationEnabled = locOn,
        batteryPercent = batt,
        isCharging = charging,
        isPowerSaveMode = powerSave,
        availMemMb = availMb,
        totalMemMb = totalMb,
        availStorageGb = availGb,
        totalStorageGb = totalGb
    )
}

suspend fun loadInstalledAppSummaries(context: Context): List<InstalledAppSummary> = withContext(Dispatchers.IO) {
    try {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        val resolves = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        }

        resolves.mapNotNull { ri ->
            val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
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
    } catch (_: Exception) {
        emptyList()
    }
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
