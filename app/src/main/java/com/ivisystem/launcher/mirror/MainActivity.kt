package com.ivisystem.launcher.mirror

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveCockpit()

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.TAIWAN
                ttsReady = true
            }
        }

        LocalMediaAndRadarService.onAlert = { msg ->
            if (ttsReady) {
                runOnUiThread {
                    tts?.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "ivi_local_radar")
                }
            }
        }

        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            LocalMediaAndRadarService.startGps(this)
        }

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF0B0D10),
                    surface = Color(0xFF13161B),
                    primary = Color(0xFFF59E0B),
                    onPrimary = Color(0xFF0B0D10),
                    onBackground = Color(0xFFF4F5F7),
                    onSurface = Color(0xFFF4F5F7)
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    SinglePhoneCockpitScreen(resumeTick = resumeTick.intValue)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveCockpit()
        resumeTick.intValue += 1
        LocalMediaAndRadarService.refreshMusicSession(this)
    }

    override fun onDestroy() {
        LocalMediaAndRadarService.onAlert = null
        LocalMediaAndRadarService.stopGps()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    private fun enableImmersiveCockpit() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}

private fun isNotificationAccessGranted(context: Context): Boolean {
    val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
    return flat.contains(context.packageName)
}

private fun launchFirstInstalled(context: Context, packages: List<String>, splitHint: Boolean = false) {
    val pm = context.packageManager
    for (pkg in packages) {
        val intent = pm.getLaunchIntentForPackage(pkg)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (splitHint && BuildConfig.ENABLE_SPLIT_SCREEN) {
                intent.addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
            }
            context.startActivity(intent)
            return
        }
    }
    Toast.makeText(context, "找不到對應 App：${packages.firstOrNull()}", Toast.LENGTH_SHORT).show()
}

private fun openGoogleMapsWithOverlay(context: Context, splitHint: Boolean = false) {
    if (Settings.canDrawOverlays(context)) {
        context.startService(Intent(context, FloatingRadarOverlayService::class.java))
    }
    val navIntent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=&mode=d")).apply {
        setPackage(BuildConfig.MAPS_PKG)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (splitHint && BuildConfig.ENABLE_SPLIT_SCREEN) {
            addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
        }
    }
    if (navIntent.resolveActivity(context.packageManager) != null) {
        context.startActivity(navIntent)
    } else {
        launchFirstInstalled(context, listOf(BuildConfig.MAPS_PKG), splitHint)
    }
}

@Composable
private fun SinglePhoneCockpitScreen(resumeTick: Int) {
    val context = LocalContext.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val radar by LocalMediaAndRadarService.radarState.collectAsState()
    val media by LocalMediaAndRadarService.mediaState.collectAsState()
    val overlayRunning by FloatingRadarOverlayService.isRunning.collectAsState()

    val notifGranted = remember(resumeTick) { isNotificationAccessGranted(context) }
    val overlayGranted = remember(resumeTick) { Settings.canDrawOverlays(context) }
    val gpsGranted = remember(resumeTick, radar.gpsActive) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    val gpsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) LocalMediaAndRadarService.startGps(context)
    }

    var showDrawer by remember { mutableStateOf(false) }
    var mediaVol by remember {
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        mutableIntStateOf(((cur.toFloat() / max.toFloat()) * 100f).roundToInt())
    }

    val isOverspeed = radar.speedKmh > radar.limitKmh && radar.speedKmh > 0
    val timeString = remember(resumeTick) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    }

    val ytCandidates = listOf(
        BuildConfig.YTMUSIC_PKG,
        "app.revanced.android.apps.youtube.music",
        "app.rvx.android.apps.youtube.music",
        "com.google.android.apps.youtube.music"
    ).distinct()

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D10))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left Driver Rail
        Column(
            modifier = Modifier
                .width(72.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF13161B))
                .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(18.dp))
                .padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(timeString, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)

            Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = { showDrawer = false }) {
                    Icon(Icons.Default.Dashboard, contentDescription = "主畫面", tint = Color(0xFFF59E0B))
                }
                IconButton(onClick = { openGoogleMapsWithOverlay(context) }) {
                    Icon(Icons.Default.Navigation, contentDescription = "Google Maps", tint = Color.White)
                }
                IconButton(onClick = { launchFirstInstalled(context, listOf(BuildConfig.SPEEDCAM_PKG)) }) {
                    Icon(Icons.Default.Speed, contentDescription = "神盾測速", tint = Color.White)
                }
                IconButton(onClick = { launchFirstInstalled(context, ytCandidates) }) {
                    Icon(Icons.Default.MusicNote, contentDescription = "YT Music ReVanced", tint = Color.White)
                }
                IconButton(onClick = { showDrawer = !showDrawer }) {
                    Icon(Icons.Default.Apps, contentDescription = "全部 App", tint = Color.White)
                }
            }

            IconButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }) {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = "授權設定",
                    tint = if (notifGranted && overlayGranted && gpsGranted) Color(0xFF34D399) else Color(0xFFFBBF24)
                )
            }
        }

        // Main Area
        if (showDrawer) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF13161B))
                    .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(20.dp))
                    .padding(18.dp)
            ) {
                Text("快捷 App 啟動清單", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Spacer(Modifier.height(14.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(DefaultApps.items) { app ->
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF1A1F27))
                                .clickable {
                                    if (app.packageName == BuildConfig.MAPS_PKG) {
                                        openGoogleMapsWithOverlay(context, app.splitScreen)
                                    } else {
                                        launchFirstInstalled(context, listOf(app.packageName), app.splitScreen)
                                    }
                                }
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, tint = Color(0xFFF59E0B))
                            Spacer(Modifier.height(6.dp))
                            Text(app.label, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White)
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Left Big Card: Google Maps + Floating Aegis Overlay Control
                    Box(
                        modifier = Modifier
                            .weight(1.8f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF13161B))
                            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(18.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.fillMaxWidth(0.58f)) {
                                Text(
                                    "Google Maps + 神盾懸浮",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "單機直接整合（免熱點 / 免同步），適合投影至 Honda ZR-V 螢幕使用",
                                    fontSize = 12.sp,
                                    color = Color(0xFF94A3B8)
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                // One-tap Permission Chips
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AssistChip(
                                        onClick = {
                                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                        },
                                        label = { Text(if (notifGranted) "通知已授權" else "① 授權通知", fontSize = 11.sp) }
                                    )
                                    AssistChip(
                                        onClick = {
                                            if (gpsGranted) {
                                                LocalMediaAndRadarService.startGps(context)
                                            } else {
                                                gpsLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                                            }
                                        },
                                        label = { Text(if (gpsGranted && radar.gpsActive) "GPS 運行中" else "② 開啟 GPS", fontSize = 11.sp) }
                                    )
                                    AssistChip(
                                        onClick = {
                                            if (!overlayGranted) {
                                                context.startActivity(
                                                    Intent(
                                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                        Uri.parse("package:${context.packageName}")
                                                    )
                                                )
                                            } else if (overlayRunning) {
                                                context.stopService(Intent(context, FloatingRadarOverlayService::class.java))
                                            } else {
                                                context.startService(Intent(context, FloatingRadarOverlayService::class.java))
                                            }
                                        },
                                        label = {
                                            Text(
                                                when {
                                                    !overlayGranted -> "③ 允許懸浮"
                                                    overlayRunning -> "懸浮顯示中"
                                                    else -> "顯示懸浮"
                                                },
                                                fontSize = 11.sp
                                            )
                                        }
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { openGoogleMapsWithOverlay(context) }) {
                                        Text("開啟 Google Maps（含懸浮神盾）", fontSize = 13.sp)
                                    }
                                    OutlinedButton(onClick = { LocalMediaAndRadarService.triggerTestAlert() }) {
                                        Text("測試語音警示", fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        // Compact Live Aegis Preview (top-right)
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(14.dp)
                                .clickable { launchFirstInstalled(context, listOf(BuildConfig.SPEEDCAM_PKG)) },
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xE612161C)
                        ) {
                            Row(
                                modifier = Modifier
                                    .border(
                                        1.5.dp,
                                        if (isOverspeed) Color(0xFFEF4444) else Color(0x66F59E0B),
                                        RoundedCornerShape(16.dp)
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color.White)
                                        .border(3.5.dp, Color(0xFFDC2626), RoundedCornerShape(20.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("${radar.limitKmh}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                                }
                                Column {
                                    Text(
                                        "${radar.speedKmh} km/h",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isOverspeed) Color(0xFFF87171) else Color(0xFFFBBF24)
                                    )
                                    Text(
                                        if (radar.distanceM > 0) "${radar.cameraLabel} · ${radar.distanceM}m" else radar.cameraLabel,
                                        fontSize = 11.sp,
                                        color = Color(0xCCFFFFFF),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Right Card: Direct YT Music ReVanced / RVX Control
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF13161B))
                            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(20.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("YT Music ReVanced 本機控制", fontSize = 11.sp, color = Color(0xFFF43F5E))
                            Text(media.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White)
                            Text(media.artist, fontSize = 12.sp, color = Color(0xFF94A3B8), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            IconButton(onClick = { LocalMediaAndRadarService.skipPrevious(context) }) {
                                Icon(Icons.Default.SkipPrevious, contentDescription = "上一首", tint = Color.White)
                            }
                            IconButton(onClick = { LocalMediaAndRadarService.togglePlayPause(context) }) {
                                Icon(
                                    if (media.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "播放/暫停",
                                    tint = Color(0xFFF59E0B)
                                )
                            }
                            IconButton(onClick = { LocalMediaAndRadarService.skipNext(context) }) {
                                Icon(Icons.Default.SkipNext, contentDescription = "下一首", tint = Color.White)
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Slider(
                                value = mediaVol.toFloat(),
                                onValueChange = {
                                    mediaVol = it.toInt()
                                    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                    val target = ((mediaVol / 100f) * max).roundToInt()
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                                },
                                valueRange = 0f..100f
                            )
                            OutlinedButton(
                                onClick = { launchFirstInstalled(context, ytCandidates) },
                                modifier = Modifier.fillMaxWidth().height(38.dp)
                            ) {
                                Text("開啟 YT Music ReVanced", fontSize = 12.sp)
                            }
                        }
                    }
                }

                // Bottom Pinned Apps Dock
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF13161B))
                        .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(16.dp))
                        .padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DefaultApps.items.filter { it.pinned }.take(6).forEach { app ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clickable {
                                    if (app.packageName == BuildConfig.MAPS_PKG) {
                                        openGoogleMapsWithOverlay(context, app.splitScreen)
                                    } else {
                                        launchFirstInstalled(context, listOf(app.packageName), app.splitScreen)
                                    }
                                },
                            shape = RoundedCornerShape(11.dp),
                            color = Color(0xFF1E232B)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                Text(app.label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}
