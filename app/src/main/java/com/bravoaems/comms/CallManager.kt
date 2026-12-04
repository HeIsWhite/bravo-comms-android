package com.bravoaems.comms

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.VideoProfile

/** Keeps track of the current phone call (BRAVO COMMS is the default dialler). Author: SVINTWHITE_BRAVO */
object CallManager {
    var service: BravoInCallService? = null
    var call: Call? = null; private set
    var number: String = ""; private set
    var connectedAt: Long = 0; private set
    var incoming: Boolean = false; private set
    private val listeners = mutableSetOf<() -> Unit>()
    private val main = Handler(Looper.getMainLooper())

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
    private fun changed() = main.post { listeners.toList().forEach { it() } }

    fun stateOf(c: Call?): Int = when {
        c == null -> Call.STATE_DISCONNECTED
        Build.VERSION.SDK_INT >= 31 -> c.details.state
        else -> @Suppress("DEPRECATION") c.state
    }

    private val callback = object : Call.Callback() {
        override fun onStateChanged(c: Call, state: Int) {
            if (state == Call.STATE_ACTIVE && connectedAt == 0L) connectedAt = System.currentTimeMillis()
            changed()
        }
    }

    fun onAdded(c: Call) {
        call = c; connectedAt = 0
        number = c.details.handle?.schemeSpecificPart ?: ""
        incoming = stateOf(c) == Call.STATE_RINGING
        c.registerCallback(callback)
        if (stateOf(c) == Call.STATE_ACTIVE) connectedAt = System.currentTimeMillis()
        changed()
    }

    fun onRemoved(c: Call) {
        val talk = if (connectedAt > 0) (System.currentTimeMillis() - connectedAt) / 1000 else 0
        c.unregisterCallback(callback)
        if (call == c) call = null
        MainActivity.sendCallEvent("ended", number, talk, incoming)
        connectedAt = 0
        changed()
    }

    fun talkSeconds(): Long = if (connectedAt > 0) (System.currentTimeMillis() - connectedAt) / 1000 else 0
    fun answer() { call?.answer(VideoProfile.STATE_AUDIO_ONLY) }
    fun hangUp() {
        val c = call ?: return
        if (stateOf(c) == Call.STATE_RINGING) c.reject(false, null) else c.disconnect()
    }
    fun setMuted(on: Boolean) { service?.setMuted(on) }
    fun isMuted(): Boolean = service?.callAudioState?.isMuted ?: false
    fun setSpeaker(on: Boolean) { service?.setAudioRoute(if (on) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_WIRED_OR_EARPIECE) }
    fun isSpeaker(): Boolean = service?.callAudioState?.route == CallAudioState.ROUTE_SPEAKER
    fun dtmf(ch: Char) { call?.playDtmfTone(ch); main.postDelayed({ call?.stopDtmfTone() }, 180) }
}
