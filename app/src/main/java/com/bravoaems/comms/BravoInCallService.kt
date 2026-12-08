package com.bravoaems.comms

import android.content.Intent
import android.provider.Settings
import android.telecom.Call
import android.telecom.InCallService

/** The phone hands every call to this service once BRAVO COMMS is the default dialler. */
class BravoInCallService : InCallService() {
    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallManager.service = this
        CallManager.onAdded(call)
        if (CallManager.stateOf(call) == Call.STATE_RINGING) {
            Notifications.incomingCall(this, CallManager.number)      // full-screen ringing screen with the voter's name
            MainActivity.sendCallEvent("incoming", CallManager.number, 0, true)
        } else {
            startActivity(Intent(this, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        if (Settings.canDrawOverlays(this)) OverlayService.start(this)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallManager.onRemoved(call)
        Notifications.cancelCall(this)
        if (calls.isEmpty()) { OverlayService.stop(this); CallManager.service = null }
    }
}
