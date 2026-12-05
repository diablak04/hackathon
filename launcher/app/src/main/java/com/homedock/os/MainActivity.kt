package com.homedock.os

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Executors
import kotlin.math.sqrt

object EmbeddedWebServer {
    @Volatile
    private var started = false
    private var serverSocket: ServerSocket? = null
    private val pool = Executors.newFixedThreadPool(4)

    @Synchronized
    fun start(ctx: Context) {
        if (started) return
        val appCtx = ctx.applicationContext
        val socket = ServerSocket(15676, 50, InetAddress.getByName("127.0.0.1"))
        serverSocket = socket
        started = true
        val nl = "" + Char(13) + Char(10)
        Thread {
            while (!socket.isClosed) {
                try {
                    val client = socket.accept()
                    pool.execute {
                        client.use { s ->
                            val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                            val reqLine = reader.readLine() ?: return@execute
                            while (true) {
                                val h = reader.readLine()
                                if (h.isNullOrEmpty()) break
                            }
                            val parts = reqLine.split(" ")
                            val rawPath = if (parts.size >= 2) parts[1] else "/"
                            val clean = rawPath.substringBefore("?").replace(Regex("^/+"), "")
                            val target = if (clean.isEmpty() || !clean.contains(".")) "web/index.html" else "web/" + clean

                            val resolvedPath = try {
                                appCtx.assets.open(target).close()
                                target
                            } catch (_: Exception) {
                                "web/index.html"
                            }

                            val bytes = appCtx.assets.open(resolvedPath).use { it.readBytes() }
                            val ext = resolvedPath.substringAfterLast(".", "").lowercase()
                            val mime = when (ext) {
                                "html" -> "text/html; charset=utf-8"
                                "js", "mjs" -> "application/javascript; charset=utf-8"
                                "css" -> "text/css; charset=utf-8"
                                "svg" -> "image/svg+xml"
                                "png" -> "image/png"
                                "jpg", "jpeg" -> "image/jpeg"
                                "ico" -> "image/x-icon"
                                "json" -> "application/json"
                                else -> "application/octet-stream"
                            }

                            val header = ("HTTP/1.1 200 OK" + nl +
                                    "Content-Type: " + mime + nl +
                                    "Content-Length: " + bytes.size + nl +
                                    "Connection: close" + nl + nl).toByteArray()
                            val out = s.getOutputStream()
                            out.write(header)
                            out.write(bytes)
                            out.flush()
                        }
                    }
                } catch (_: Exception) {}
            }
        }.start()
    }
}

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var prefs: SharedPreferences

    @Volatile
    private var voiceListening = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        notifyWebState()
    }

    private val roleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (!isDefaultLauncher()) {
            try {
                startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            } catch (_: Exception) {}
        }
        notifyWebState()
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("homedock_prefs", Context.MODE_PRIVATE)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUi()

        EmbeddedWebServer.start(this)

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            webViewClient = WebViewClient()
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest) {
                    runOnUiThread {
                        request.grant(request.resources)
                    }
                }
            }
            addJavascriptInterface(AndroidRootBridge(), "AndroidRoot")
        }
        setContentView(webView)
        webView.loadUrl("http://localhost:15676")
        registerPackageWatcher()
    }

    // ---------------------------------------------------------------- szuflada aplikacji (AppsView)

    private val iconCache = HashMap<String, String>()

    /** Instalacja / odinstalowanie aplikacji -> front odswieza liste. */
    private fun registerPackageWatcher() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                i.data?.schemeSpecificPart?.let { iconCache.remove(it) }
                runOnUiThread {
                    if (::webView.isInitialized) {
                        webView.evaluateJavascript("window.dispatchEvent(new Event('android-packages-changed'))", null)
                    }
                }
            }
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun iconDataUrl(info: android.content.pm.ResolveInfo): String? = iconCache.getOrPut(info.activityInfo.packageName) {
        try {
            val d = info.loadIcon(packageManager)
            val size = 112
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, size, size)
            d.draw(Canvas(bmp))
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (_: Exception) {
            return null
        }
    }

    private fun categoryOf(ai: ApplicationInfo): String = when (ai.category) {
        ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_IMAGE -> "media"
        ApplicationInfo.CATEGORY_SOCIAL, ApplicationInfo.CATEGORY_NEWS -> "social"
        ApplicationInfo.CATEGORY_GAME -> "games"
        ApplicationInfo.CATEGORY_PRODUCTIVITY, ApplicationInfo.CATEGORY_MAPS -> "tools"
        else -> "other"
    }

    private fun installedAppsJson(): String {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val arr = JSONArray()
        packageManager.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .forEach { r ->
                arr.put(JSONObject().apply {
                    put("packageName", r.activityInfo.packageName)
                    put("label", r.loadLabel(packageManager).toString())
                    iconDataUrl(r)?.let { put("icon", it) }
                    put("category", categoryOf(r.activityInfo.applicationInfo))
                })
            }
        return arr.toString()
    }

    override fun onResume() {
        super.onResume()
        hideSystemUi()
        if (::webView.isInitialized) {
            notifyWebState()
        }
    }

    private fun hideSystemUi() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    private fun isDefaultLauncher(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null) {
                return rm.isRoleHeld(RoleManager.ROLE_HOME)
            }
        }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val res = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return res?.activityInfo?.packageName == packageName
    }

    private fun buildStateJson(): String {
        val q = Char(34).toString()
        val onboardingDone = prefs.getBoolean("onboarding_done", false)
        val rootStatus = prefs.getString("root_status", "idle") ?: "idle"
        val hasRoot = (rootStatus == "granted")
        val cam = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val mic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val launcher = isDefaultLauncher()
        return "{" +
                q + "onboardingDone" + q + ":" + onboardingDone + "," +
                q + "hasRoot" + q + ":" + hasRoot + "," +
                q + "rootStatus" + q + ":" + q + rootStatus + q + "," +
                q + "cameraGranted" + q + ":" + cam + "," +
                q + "micGranted" + q + ":" + mic + "," +
                q + "notificationsGranted" + q + ":" + notif + "," +
                q + "isDefaultLauncher" + q + ":" + launcher +
                "}"
    }

    private fun notifyWebState() {
        val q = Char(34).toString()
        val js = "window.dispatchEvent(new CustomEvent(" + q + "android-state-updated" + q + ", { detail: " + buildStateJson() + " }))"
        runOnUiThread {
            webView.evaluateJavascript(js, null)
        }
    }

    private fun emitVoiceEvent(active: Boolean, mode: String, level: Double, reason: String) {
        val q = Char(34).toString()
        val payload = "{" +
                q + "active" + q + ":" + active + "," +
                q + "mode" + q + ":" + q + mode + q + "," +
                q + "level" + q + ":" + level + "," +
                q + "reason" + q + ":" + q + reason + q +
                "}"
        val js = "window.dispatchEvent(new CustomEvent(" + q + "android-voice-event" + q + ", { detail: " + payload + " }))"
        runOnUiThread {
            webView.evaluateJavascript(js, null)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startAudioLoop(mode: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            runOnUiThread {
                permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            }
            emitVoiceEvent(false, "idle", 0.0, "no_permission")
            return
        }

        voiceListening = false
        Thread {
            Thread.sleep(30)
            voiceListening = true
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            var recorder: AudioRecord? = null
            var reason = "stopped"
            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    emitVoiceEvent(false, "idle", 0.0, "error")
                    return@Thread
                }
                recorder.startRecording()

                val buf = ShortArray(1024)
                val startTime = System.currentTimeMillis()
                var lastSoundTime = startTime
                var heardSpeech = false

                while (voiceListening) {
                    val read = recorder.read(buf, 0, buf.size)
                    val now = System.currentTimeMillis()
                    if (now - startTime >= 10000L) {
                        reason = "timeout"
                        break
                    }
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val v = buf[i].toDouble() / 32768.0
                            sumSq += v * v
                        }
                        val rms = sqrt(sumSq / read)
                        val level = (rms * 8.0).coerceIn(0.0, 1.0)
                        emitVoiceEvent(true, mode, level, "listening")

                        if (rms > 0.035) {
                            heardSpeech = true
                            lastSoundTime = now
                        }
                        if (mode == "auto") {
                            if (heardSpeech && (now - lastSoundTime > 1500L)) {
                                reason = "silence"
                                break
                            }
                            if (!heardSpeech && (now - startTime > 4500L)) {
                                reason = "silence"
                                break
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                reason = "error"
            } finally {
                voiceListening = false
                try {
                    recorder?.stop()
                } catch (_: Exception) {}
                try {
                    recorder?.release()
                } catch (_: Exception) {}
                emitVoiceEvent(false, "idle", 0.0, reason)
            }
        }.start()
    }

    private fun launchSystemHomePicker() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME))
                return
            }
        }
        try {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (_: Exception) {}
    }

    inner class AndroidRootBridge {

        @JavascriptInterface
        fun getSystemStateJson(): String {
            return buildStateJson()
        }

        @JavascriptInterface
        fun requestRoot() {
            val current = prefs.getString("root_status", "idle")
            if (current == "granted" || current == "denied" || current == "checking") {
                notifyWebState()
                return
            }
            prefs.edit().putString("root_status", "checking").apply()
            notifyWebState()

            Thread {
                var ok = false
                try {
                    val proc = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
                    val out = proc.inputStream.bufferedReader().readText()
                    val code = proc.waitFor()
                    ok = (code == 0 && out.contains("uid=0"))
                } catch (_: Exception) {}
                prefs.edit()
                    .putBoolean("root_granted", ok)
                    .putString("root_status", if (ok) "granted" else "denied")
                    .apply()
                notifyWebState()
            }.start()
        }

        @JavascriptInterface
        fun requestAppPermissions() {
            runOnUiThread {
                val list = mutableListOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    list.add(Manifest.permission.POST_NOTIFICATIONS)
                }
                permissionLauncher.launch(list.toTypedArray())
            }
        }

        @JavascriptInterface
        fun requestLauncherRole() {
            runOnUiThread {
                if (isDefaultLauncher()) {
                    notifyWebState()
                    return@runOnUiThread
                }
                if (prefs.getString("root_status", "idle") == "granted") {
                    Thread {
                        try {
                            Runtime.getRuntime().exec(
                                arrayOf("su", "-c", "cmd role add-role-holder android.app.role.HOME " + packageName)
                            ).waitFor()
                        } catch (_: Exception) {}
                        runOnUiThread {
                            if (isDefaultLauncher()) {
                                notifyWebState()
                            } else {
                                launchSystemHomePicker()
                            }
                        }
                    }.start()
                } else {
                    launchSystemHomePicker()
                }
            }
        }

        @JavascriptInterface
        fun completeOnboarding() {
            prefs.edit().putBoolean("onboarding_done", true).apply()
            notifyWebState()
        }

        @JavascriptInterface
        fun resetOnboarding() {
            prefs.edit().putBoolean("onboarding_done", false).apply()
            notifyWebState()
        }

        @JavascriptInterface
        fun startVoiceListening(mode: String) {
            startAudioLoop(mode)
        }

        @JavascriptInterface
        fun stopVoiceListening() {
            voiceListening = false
        }

        @JavascriptInterface
        fun setChargeLimit(percent: Int) {}

        @JavascriptInterface
        fun setBrightness(level: Int) {
            runOnUiThread {
                val lp = window.attributes
                lp.screenBrightness = if (level < 0) {
                    WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                } else {
                    level.coerceIn(5, 100) / 100f
                }
                window.attributes = lp
            }
        }

        @JavascriptInterface
        fun wakeScreen() {
            Thread {
                try {
                    Runtime.getRuntime().exec(arrayOf("su", "-c", "input keyevent KEYCODE_WAKEUP")).waitFor()
                } catch (_: Exception) {}
            }.start()
        }

        @JavascriptInterface
        fun playRadio(url: String) {}

        @JavascriptInterface
        fun stopRadio() {}

        @JavascriptInterface
        fun setRadioVolume(percent: Int) {}

        /** Lista aplikacji do szuflady (AppsView): [{packageName, label, icon, category}]. */
        @JavascriptInterface
        fun getInstalledAppsJson(): String = try {
            installedAppsJson()
        } catch (_: Exception) {
            "[]"
        }

        @JavascriptInterface
        fun launchApp(pkg: String): Boolean {
            val intent = packageManager.getLaunchIntentForPackage(pkg) ?: return false
            return try {
                runOnUiThread { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                true
            } catch (_: Exception) {
                false
            }
        }

        /** Kofeina: ekran i tak zostaje wlaczony (FLAG_KEEP_SCREEN_ON od startu) - wygaszacz robi aplikacja. */
        @JavascriptInterface
        fun keepScreenOn(enabled: Boolean) {}
    }
}
