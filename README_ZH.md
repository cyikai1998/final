# IVI 單機整合版（免同步 · 直接投影至 Honda ZR-V / 車機）

只需安裝 **1 個 APK** 在手機上，直接本機整合：
- **Google Maps 導航** + **可拖曳懸浮神盾測速小窗**
- **神盾測速照相**（`com.aegislab.speedcam`）通知解析 + **本機 GPS 時速** + 台灣中文語音播報
- **YT Music ReVanced / RVX**（`app.rvx.android.apps.youtube.music`）本機 MediaSession 即時歌名與上下首控制
- **不會接管手機主畫面**（刻意不註冊 `CATEGORY_HOME`），日常手機安裝完全安全

## 打包與使用步驟
1. 將此 ZIP 解壓縮後的全部檔案上傳到 GitHub 新 Repository（包含 `.github/workflows/build-apk.yml`）。
2. 到 **Actions** 下載 **IVI-SinglePhone-Mirror-APK**，解壓取出 `app-debug.apk` 裝在手機。
3. 打開 App，依序點畫面上的三個小按鈕：
   - **① 授權通知**（讀取神盾與 YT Music ReVanced）
   - **② 開啟 GPS**（即時顯示時速與超速紅框）
   - **③ 允許懸浮**（開啟 Google Maps 時把神盾小窗蓋在上方）
4. 點 **「開啟 Google Maps（含懸浮神盾）」**，搭配 **Screen2Auto** 投影至 **Honda ZR-V** 螢幕（或直接橫放手機當儀表）即可使用！
