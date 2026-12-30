package com.ivisystem.launcher.mirror

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class LocalRadarState(
    val speedKmh: Int = 0,
    val limitKmh: Int = 60,
    val cameraLabel: String = "監聽神盾中",
    val cameraType: String = "fixed",
    val distanceM: Int = 0,
    val gpsActive: Boolean = false,
    val hasAlert: Boolean = false,
    val alertSeq: Int = 0
)

data class LocalMediaState(
    val title: String = "尚未偵測到播放內容",
    val artist: String = "開啟 YT Music ReVanced 播放即可控制",
    val isPlaying: Boolean = false,
    val sourcePackage: String = ""
)

class LocalMediaAndRadarService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        refreshMusicSession(this)
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        val extras = sbn.notification.extras

        // 1. 直接解析本機神盾測速照相通知
        if (pkg == BuildConfig.SPEEDCAM_PKG ||
            pkg.contains("aegis", ignoreCase = true) ||
            pkg.contains("speedcam", ignoreCase = true)
        ) {
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            val merged = "$title $text".trim()
            if (merged.isNotEmpty()) {
                val limit = Regex("限速\\s*(\\d{2,3})").find(merged)?.groupValues?.get(1)?.toIntOrNull() ?: 60
                val dist = Regex("(\\d{2,4})\\s*(公尺|m)").find(merged)?.groupValues?.get(1)?.toIntOrNull() ?: 250
                val camType = when {
                    merged.contains("區間") -> "section"
                    merged.contains("科技") -> "tech"
                    merged.contains("移動") -> "mobile"
                    else -> "fixed"
                }
                val label = title.ifBlank { "神盾測速提醒" }
                val current = _radarState.value
                _radarState.value = current.copy(
                    limitKmh = limit,
                    distanceM = dist,
                    cameraLabel = label,
                    cameraType = camType,
                    hasAlert = true,
                    alertSeq = current.alertSeq + 1
                )
                onAlert?.invoke(merged)
            }
        }

        // 2. YT Music ReVanced / RVX / 官方 / Spotify 曲目即時更新
        if (pkg in musicPackages || pkg == "com.spotify.music") {
            refreshMusicSession(this)
        }
    }

    companion object {
        val musicPackages = setOf(
            BuildConfig.YTMUSIC_PKG,
            "app.revanced.android.apps.youtube.music",
            "app.rvx.android.apps.youtube.music",
            "com.google.android.apps.youtube.music"
        )

        var instance: LocalMediaAndRadarService? = null
        var onAlert: ((String) -> Unit)? = null

        private var activeController: MediaController? = null
        private var locationManager: LocationManager? = null
        private var gpsListener: LocationListener? = null

        private val _radarState = MutableStateFlow(LocalRadarState())
        val radarState: StateFlow<LocalRadarState> = _radarState

        private val _mediaState = MutableStateFlow(LocalMediaState())
        val mediaState: StateFlow<LocalMediaState> = _mediaState

        fun refreshMusicSession(context: Context) {
            try {
                val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
                val component = ComponentName(context, LocalMediaAndRadarService::class.java)
                val sessions = manager.getActiveSessions(component)
                val controller = sessions.firstOrNull { it.packageName in musicPackages }
                    ?: sessions.firstOrNull()
                    ?: return
                activeController = controller

                val meta = controller.metadata
                val playback = controller.playbackState
                _mediaState.value = LocalMediaState(
                    title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "YT Music 播放中",
                    artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: controller.packageName,
                    isPlaying = playback?.state == PlaybackState.STATE_PLAYING,
                    sourcePackage = controller.packageName
                )
            } catch (_: SecurityException) {
                // 使用者尚未授權通知存取權限
            }
        }

        fun togglePlayPause(context: Context) {
            if (activeController == null) refreshMusicSession(context)
            val ctrl = activeController ?: return
            val playing = ctrl.playbackState?.state == PlaybackState.STATE_PLAYING
            if (playing) ctrl.transportControls.pause() else ctrl.transportControls.play()
            _mediaState.value = _mediaState.value.copy(isPlaying = !playing)
        }

        fun skipNext(context: Context) {
            if (activeController == null) refreshMusicSession(context)
            activeController?.transportControls?.skipToNext()
        }

        fun skipPrevious(context: Context) {
            if (activeController == null) refreshMusicSession(context)
            activeController?.transportControls?.skipToPrevious()
        }

        fun triggerTestAlert() {
            val current = _radarState.value
            val msg = "前方 250 公尺，固定測速照相，限速 60 公里"
            _radarState.value = current.copy(
                limitKmh = 60,
                distanceM = 250,
                cameraLabel = "固定測速（測試）",
                cameraType = "fixed",
                hasAlert = true,
                alertSeq = current.alertSeq + 1
            )
            onAlert?.invoke(msg)
        }

        @SuppressLint("MissingPermission")
        fun startGps(context: Context): Boolean {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false

            val mgr = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            locationManager = mgr
            stopGps()

            val listener = LocationListener { location: Location ->
                val speed = if (location.hasSpeed()) {
                    (location.speed * 3.6f).toInt().coerceAtLeast(0)
                } else {
                    0
                }
                _radarState.value = _radarState.value.copy(speedKmh = speed, gpsActive = true)
            }
            gpsListener = listener

            return try {
                if (mgr.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    mgr.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 1f, listener, Looper.getMainLooper())
                }
                if (mgr.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    mgr.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2000L, 5f, listener, Looper.getMainLooper())
                }
                _radarState.value = _radarState.value.copy(gpsActive = true)
                true
            } catch (_: Exception) {
                false
            }
        }

        fun stopGps() {
            gpsListener?.let { listener ->
                try {
                    locationManager?.removeUpdates(listener)
                } catch (_: Exception) {
                    // 忽略
                }
            }
            gpsListener = null
            _radarState.value = _radarState.value.copy(gpsActive = false)
        }
    }
}
