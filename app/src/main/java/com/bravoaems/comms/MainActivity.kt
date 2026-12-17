package com.bravoaems.comms

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.lang.ref.WeakReference

/** BRAVO COMMS: the web app in a WebView, plus the native phone features exposed as window.BravoNative. */
class MainActivity : AppCompatActivity() {
    companion object {
        private var current: WeakReference<MainActivity>? = null
        /** Tell the web app a call ended so it can time the call and ask for the outcome. */
        fun sendCallEvent(state: String, number: String, talkSeconds: Long, incoming: Boolean, reason: String = "") {
            val a = current?.get() ?: return
            val js = JSONObject().put("state", state).put("number", number).put("talkSeconds", talkSeconds).put("incoming", incoming).put("reason", reason)
            a.runOnUiThread { a.web.evaluateJavascript("window.onNativeCall && window.onNativeCall($js)", null) }
        }
        fun sendPushToken(token: String) {
            val a = current?.get() ?: return
            a.runOnUiThread { a.web.evaluateJavascript("window.onPushToken && window.onPushToken(${JSONObject.quote(token)})", null) }
        }
    }

    lateinit var web: WebView
    private var pendingWebPerm: PermissionRequest? = null
    private var fileCb: ValueCallback<Array<Uri>>? = null

    private val micPerm = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        pendingWebPerm?.let { r -> val ok = res.values.all { it }; if (ok) r.grant(r.resources) else r.deny() }; pendingWebPerm = null
    }
    val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val callPerm = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    val dialerRole = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    private val pickFile = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        fileCb?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data)); fileCb = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        current = WeakReference(this)
        Notifications.channels(this)
        // Firebase push (only when google-services.json was included in the build)
        try {
            if (com.google.firebase.FirebaseApp.getApps(this).isNotEmpty() || com.google.firebase.FirebaseApp.initializeApp(this) != null)
                com.google.firebase.messaging.FirebaseMessaging.getInstance().token.addOnSuccessListener { t ->
                    getSharedPreferences("bravo", MODE_PRIVATE).edit().putString("fcm", t).apply(); sendPushToken(t) }
        } catch (_: Exception) {}
        web = WebView(this)
        setContentView(web)
        with(web.settings) {
            javaScriptEnabled = true; domStorageEnabled = true; databaseEnabled = true
            setSupportZoom(false); builtInZoomControls = false; displayZoomControls = false; textZoom = 100   // zoom is locked; text size is an app setting
            mediaPlaybackRequiresUserGesture = false
            userAgentString = "$userAgentString BravoComms/1.0"
        }
        web.addJavascriptInterface(NativeBridge(this), "BravoNative")
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest): Boolean {
                val u = req.url
                if (u.scheme == "tel") { NativeBridge(this@MainActivity).placeCall(u.schemeSpecificPart); return true }
                if (u.host != null && u.host != Uri.parse(BuildConfig.APP_URL).host && (u.scheme == "http" || u.scheme == "https")) {
                    startActivity(Intent(this@MainActivity, BrowserActivity::class.java).setData(u)); return true   // outside links open in the in-app browser (drop-down there opens Chrome)
                }
                return false
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    // microphone (voice notes, calls) and camera (video calls, photos)
                    val need = mutableListOf<String>()
                    if (PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources) need.add(Manifest.permission.RECORD_AUDIO)
                    if (PermissionRequest.RESOURCE_VIDEO_CAPTURE in request.resources) need.add(Manifest.permission.CAMERA)
                    if (need.isEmpty()) { request.deny(); return@runOnUiThread }
                    val missing = need.filter { ContextCompat.checkSelfPermission(this@MainActivity, it) != PackageManager.PERMISSION_GRANTED }
                    if (missing.isEmpty()) request.grant(request.resources) else { pendingWebPerm = request; micPerm.launch(missing.toTypedArray()) }
                }
            }
            override fun onShowFileChooser(v: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                fileCb?.onReceiveValue(null); fileCb = cb
                return try { pickFile.launch(p.createIntent().putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p.mode == FileChooserParams.MODE_OPEN_MULTIPLE)); true }
                catch (e: Exception) { fileCb = null; false }
            }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (web.canGoBack()) web.goBack() else { isEnabled = false; onBackPressedDispatcher.onBackPressed() } }
        })
        if (savedInstanceState != null) web.restoreState(savedInstanceState) else web.loadUrl(startUrl(intent))
        // ask for the camera at start-up (needed for the compulsory staff selfie)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) micPerm.launch(arrayOf(Manifest.permission.CAMERA))
        handleDial(intent)
        CallWatch.start(this)
    }

    /** Ask which SIM to call with; the answer is remembered (change it in Call Center). */
    fun chooseSim(onPick: (android.telecom.PhoneAccountHandle) -> Unit) {
        val sims = Sims.list(this)
        val names = sims.map { Sims.label(this, it) }.toTypedArray()
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Call with which SIM?")
            .setItems(names) { _, i -> Sims.save(this, sims[i].id); onPick(sims[i]) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun startUrl(i: Intent?): String {
        val route = i?.getStringExtra("route")
        return if (route.isNullOrBlank()) BuildConfig.APP_URL else BuildConfig.APP_URL + "#" + route
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("route")?.let { r -> web.evaluateJavascript("location.hash=" + JSONObject.quote(r), null) }
        handleDial(intent)
    }

    /** Someone tapped a phone number elsewhere (DIAL / tel: link) — open Call Center with it filled in. */
    private fun handleDial(i: Intent?) {
        if (i == null) return
        if (i.action == Intent.ACTION_DIAL || i.action == Intent.ACTION_VIEW) {
            val num = i.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart ?: return
            val js = JSONObject().put("state", "dial").put("number", num)
            web.postDelayed({ web.evaluateJavascript("window.onNativeCall && window.onNativeCall($js)", null) }, 1200)
        }
    }

    override fun onResume() { super.onResume(); CallWatch.start(this); web.evaluateJavascript("window.rerender && window.rerender()", null) }
    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); web.saveState(outState) }
    override fun onDestroy() { if (current?.get() == this) current = null; super.onDestroy() }

    fun askDialerRole() {
        if (Build.VERSION.SDK_INT >= 29) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm.isRoleAvailable(RoleManager.ROLE_DIALER) && !rm.isRoleHeld(RoleManager.ROLE_DIALER)) dialerRole.launch(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER))
        } else {
            @Suppress("DEPRECATION")
            dialerRole.launch(Intent(android.telecom.TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).putExtra(android.telecom.TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName))
        }
    }
}
