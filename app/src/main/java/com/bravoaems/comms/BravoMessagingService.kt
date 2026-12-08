package com.bravoaems.comms

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/** Push alerts from the BRAVO COMMS server (Firebase). Work with the app closed. Author: SVINTWHITE_BRAVO */
class BravoMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        getSharedPreferences("bravo", MODE_PRIVATE).edit().putString("fcm", token).apply()
        MainActivity.sendPushToken(token)
    }
    override fun onMessageReceived(m: RemoteMessage) {
        val d = m.data
        val title = d["title"] ?: m.notification?.title ?: "BRAVO COMMS"
        val body = d["body"] ?: m.notification?.body ?: ""
        val link = d["link"] ?: "desk"
        when (d["kind"]) {
            "announce" -> Notifications.announce(this, title, body, link)
            "call" -> Notifications.urgent(this, title, body, link)
            else -> Notifications.alert(this, title, body, link)
        }
    }
}
