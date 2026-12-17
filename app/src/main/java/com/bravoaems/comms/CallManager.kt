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

    var cause: String = ""; private set
    var ended: Boolean = false; private set
    var endedTalk: Long = 0; private set

    private fun causeText(c: Call): String {
        val d = try { c.details.disconnectCause } catch (_: Exception) { null } ?: return ""
        return when (d.code) {
            android.telecom.DisconnectCause.BUSY -> "Line busy"
            android.telecom.DisconnectCause.REJECTED -> "Call declined"
            android.telecom.DisconnectCause.MISSED -> "No answer"
            android.telecom.DisconnectCause.REMOTE -> "Other person hung up"
            android.telecom.DisconnectCause.LOCAL -> ""
            android.telecom.DisconnectCause.CANCELED -> "Call cancelled"
            android.telecom.DisconnectCause.RESTRICTED -> "Calls not allowed on this SIM"
            android.telecom.DisconnectCause.OUTGOING_CANCELED -> "Call cancelled"
            else -> (d.reason ?: d.label?.toString() ?: "").let { if (it.isBlank() || it.equals("unknown", true)) "Call could not connect" else it }
        }
    }

    /** two SIMs and no default: pick the saved one, or the first, so the call is not dropped */
    private fun pickSim(c: Call) {
        val ctx = service ?: return
        val h = Sims.resolve(ctx) ?: Sims.list(ctx).firstOrNull() ?: return
        try { c.phoneAccountSelected(h, false) } catch (_: Exception) {}
    }

    private val callback = object : Call.Callback() {
        override fun onStateChanged(c: Call, state: Int) {
            if (state == Call.STATE_SELECT_PHONE_ACCOUNT) pickSim(c)
            if (state == Call.STATE_ACTIVE && connectedAt == 0L) { connectedAt = System.currentTimeMillis(); MainActivity.sendCallEvent("connected", number, 0, incoming) }
            if (state == Call.STATE_DISCONNECTED) cause = causeText(c)
            changed()
        }
    }

    fun onAdded(c: Call) {
        call = c; connectedAt = 0; cause = ""; ended = false; endedTalk = 0
        number = c.details.handle?.schemeSpecificPart ?: ""
        incoming = stateOf(c) == Call.STATE_RINGING
        c.registerCallback(callback)
        if (stateOf(c) == Call.STATE_ACTIVE) connectedAt = System.currentTimeMillis()
        if (stateOf(c) == Call.STATE_SELECT_PHONE_ACCOUNT) pickSim(c)
        if (!incoming) MainActivity.sendCallEvent("dialing", number, 0, false)
        changed()
    }

    fun onRemoved(c: Call) {
        val talk = if (connectedAt > 0) (System.currentTimeMillis() - connectedAt) / 1000 else 0
        c.unregisterCallback(callback)
        if (cause.isEmpty()) cause = causeText(c)
        if (call == c) call = null
        ended = true; endedTalk = talk
        MainActivity.sendCallEvent("ended", number, talk, incoming, if (talk > 0) "" else cause)
        connectedAt = 0
        changed()
    }

    fun talkSeconds(): Long = if (ended) endedTalk else if (connectedAt > 0) (System.currentTimeMillis() - connectedAt) / 1000 else 0
    fun answer() { call?.answer(VideoProfile.STATE_AUDIO_ONLY) }
    fun toggleHold() { val c = call ?: return; if (stateOf(c) == Call.STATE_HOLDING) c.unhold() else c.hold() }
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
