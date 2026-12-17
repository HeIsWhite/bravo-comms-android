package com.bravoaems.comms

import android.content.Context

import android.Manifest
import android.app.role.RoleManager
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.telecom.TelecomManager
import android.util.Base64
import android.webkit.JavascriptInterface
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.io.File

/**
 * window.BravoNative — the contract the web app (src/callcenter.js, pwa.js, inventory.js) already uses.
 * Keep method names in step with the web code.
 */
class NativeBridge(private val a: MainActivity) {
    private fun has(p: String) = ContextCompat.checkSelfPermission(a, p) == PackageManager.PERMISSION_GRANTED

    @JavascriptInterface fun version(): String = "1.2"
    /** open a web link inside the app (in-app browser; its drop-down opens Chrome) */
    @JavascriptInterface fun openLink(url: String) {
        val u = Uri.parse(url); if (u.scheme != "http" && u.scheme != "https") return
        a.runOnUiThread { a.startActivity(Intent(a, BrowserActivity::class.java).setData(u)) }
    }
    /** the call partner's contacts, so incoming calls show the voter's details */
    @JavascriptInterface fun saveBook(json: String) { ContactBook.save(a, json) }
    /** Firebase push token for this phone ("" until Firebase is set up) */
    @JavascriptInterface fun pushToken(): String = a.getSharedPreferences("bravo", Context.MODE_PRIVATE).getString("fcm", "") ?: ""

    /** Stable id of this phone — the team lead approves one phone per call partner. */
    @JavascriptInterface fun deviceId(): String = Settings.Secure.getString(a.contentResolver, Settings.Secure.ANDROID_ID) ?: ""

    @JavascriptInterface fun deviceName(): String = (Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL).trim()

    @JavascriptInterface fun isDefaultDialer(): Boolean =
        if (Build.VERSION.SDK_INT >= 29) a.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_DIALER)
        else a.getSystemService(TelecomManager::class.java).defaultDialerPackage == a.packageName

    @JavascriptInterface fun requestDefaultDialer() { a.runOnUiThread { a.askDialerRole() } }

    @JavascriptInterface fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(a)

    @JavascriptInterface fun requestOverlay() {
        a.runOnUiThread { a.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + a.packageName))) }
    }

    /** Places the call through the phone. As default dialler the call shows in BRAVO COMMS' own call screen. */
    @JavascriptInterface fun placeCall(number: String) {
        val clean = number.filter { it.isDigit() || it == '+' }
        if (clean.isEmpty()) return
        a.runOnUiThread {
            val uri = Uri.fromParts("tel", clean, null)
            if (!has(Manifest.permission.CALL_PHONE)) {
                a.callPerm.launch(arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE))
                a.startActivity(Intent(Intent.ACTION_DIAL, uri))          // fall back to the keypad this once
                return@runOnUiThread
            }
            CallWatch.expect(clean)
            val h = Sims.resolve(a)
            if (h == null && Sims.list(a).size > 1) a.chooseSim { dial(uri, it) } else dial(uri, h)
        }
    }

    private fun dial(uri: Uri, h: android.telecom.PhoneAccountHandle?) {
        val extras = android.os.Bundle()
        if (h != null) extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, h)
        try { a.getSystemService(TelecomManager::class.java).placeCall(uri, extras) }
        catch (e: Exception) {
            try { a.startActivity(Intent(Intent.ACTION_CALL, uri).apply { if (h != null) putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, h) }) }
            catch (e2: Exception) { a.startActivity(Intent(Intent.ACTION_DIAL, uri)) }
        }
    }

    /** SIM cards that can dial, as JSON [{id,label,selected}] */
    @JavascriptInterface fun getSims(): String = Sims.json(a)
    /** choose the SIM to call with; empty = ask every time */
    @JavascriptInterface fun setSim(id: String) { Sims.save(a, id) }
    @JavascriptInterface fun askPhonePermission() { a.runOnUiThread { a.callPerm.launch(arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE)) } }

    @JavascriptInterface fun notificationsEnabled(): Boolean =
        NotificationManagerCompat.from(a).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || has(Manifest.permission.POST_NOTIFICATIONS))

    @JavascriptInterface fun requestNotifications() {
        a.runOnUiThread {
            if (Build.VERSION.SDK_INT >= 33) a.notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            else a.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, a.packageName))
        }
    }

    @JavascriptInterface fun notify(title: String, body: String, link: String) { Notifications.alert(a, title, body, link) }

    /** Saves PDFs / Excel files to the phone's Downloads folder. */
    @JavascriptInterface fun saveFile(name: String, base64: String, mime: String): Boolean = try {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, safe); put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/BRAVO COMMS")
            }
            val uri = a.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: throw Exception("no uri")
            a.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
        } else {
            val f = File(a.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), safe); f.writeBytes(bytes)
        }
        true
    } catch (e: Exception) { false }
}
