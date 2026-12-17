package com.bravoaems.comms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

/** Fallback when BRAVO COMMS is not the default phone app: still tells the web app when a call starts and ends. */
object CallWatch {
    private var started = false
    private var last = TelephonyManager.CALL_STATE_IDLE
    private var offhookAt = 0L
    private var number = ""
    fun expect(n: String) { number = n }

    fun start(c: Context) {
        if (started || ContextCompat.checkSelfPermission(c, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return
        val tm = c.getSystemService(TelephonyManager::class.java) ?: return
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                tm.registerTelephonyCallback(ContextCompat.getMainExecutor(c), object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) { onState(state) }
                })
            } else {
                @Suppress("DEPRECATION")
                tm.listen(object : PhoneStateListener() { override fun onCallStateChanged(state: Int, n: String?) { onState(state) } }, PhoneStateListener.LISTEN_CALL_STATE)
            }
            started = true
        } catch (_: Exception) {}
    }

    private fun onState(st: Int) {
        if (CallManager.service != null) { last = st; return }   // the in-call service reports precisely
        if (st == TelephonyManager.CALL_STATE_OFFHOOK && offhookAt == 0L) {
            offhookAt = System.currentTimeMillis(); MainActivity.sendCallEvent("connected", number, 0, false)
        } else if (st == TelephonyManager.CALL_STATE_IDLE && last != TelephonyManager.CALL_STATE_IDLE) {
            val talk = if (offhookAt > 0) (System.currentTimeMillis() - offhookAt) / 1000 else 0
            MainActivity.sendCallEvent("ended", number, talk, false, if (talk < 3) "Call did not connect" else "")
            offhookAt = 0
        }
        last = st
    }
}
