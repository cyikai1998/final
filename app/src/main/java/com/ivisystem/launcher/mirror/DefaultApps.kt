package com.ivisystem.launcher.mirror

data class LauncherAppItem(
    val id: String,
    val label: String,
    val packageName: String,
    val category: String,
    val pinned: Boolean,
    val splitScreen: Boolean
)

object DefaultApps {
    val items: List<LauncherAppItem> = listOf(
        LauncherAppItem(
            id = "google-maps",
            label = "Google Maps",
            packageName = "com.google.android.apps.maps",
            category = "navigation",
            pinned = true,
            splitScreen = true
        ),
        LauncherAppItem(
            id = "aegis-radar",
            label = "神盾測速照相",
            packageName = "com.aegislab.speedcam",
            category = "safety",
            pinned = true,
            splitScreen = true
        ),
        LauncherAppItem(
            id = "spotify",
            label = "Spotify",
            packageName = "com.spotify.music",
            category = "music",
            pinned = true,
            splitScreen = true
        ),
        LauncherAppItem(
            id = "yt-music-advanced",
            label = "YT Music Advanced",
            packageName = "app.rvx.android.apps.youtube.music",
            category = "music",
            pinned = true,
            splitScreen = true
        ),
        LauncherAppItem(
            id = "yt-music",
            label = "YouTube Music",
            packageName = "com.google.android.apps.youtube.music",
            category = "music",
            pinned = false,
            splitScreen = true
        ),
        LauncherAppItem(
            id = "line",
            label = "LINE",
            packageName = "jp.naver.line.android",
            category = "social",
            pinned = true,
            splitScreen = false
        ),
        LauncherAppItem(
            id = "parking-lot",
            label = "停車大聲公",
            packageName = "tw.com.findparking",
            category = "navigation",
            pinned = true,
            splitScreen = true
        ),
        LauncherAppItem(
            id = "waze",
            label = "Waze 導航",
            packageName = "com.waze",
            category = "navigation",
            pinned = false,
            splitScreen = true
        ),
        LauncherAppItem(
            id = "kkbox",
            label = "KKBOX",
            packageName = "com.skysoft.kkbox.android",
            category = "music",
            pinned = false,
            splitScreen = true
        ),
        LauncherAppItem(
            id = "youtube",
            label = "YouTube",
            packageName = "com.google.android.youtube",
            category = "video",
            pinned = false,
            splitScreen = true
        ),
        LauncherAppItem(
            id = "phone-dialer",
            label = "藍牙電話",
            packageName = "com.android.dialer",
            category = "social",
            pinned = false,
            splitScreen = true
        ),
        LauncherAppItem(
            id = "android-settings",
            label = "車機設定",
            packageName = "com.android.settings",
            category = "system",
            pinned = false,
            splitScreen = false
        )
    )
}
