package com.bravoaems.comms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject

/** The phone's SIM cards: which ones can dial, which one BRAVO COMMS should use. */
object Sims {
    private fun tm(c: Context) = c.getSystemService(TelecomManager::class.java)
    private fun prefs(c: Context) = c.getSharedPreferences("bravo", Context.MODE_PRIVATE)
    private fun allowed(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    fun list(c: Context): List<PhoneAccountHandle> {
        if (!allowed(c)) return emptyList()
        return try {
            val all = tm(c).callCapablePhoneAccounts
            val sims = all.filter { h -> try { tm(c).getPhoneAccount(h)?.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) == true } catch (_: Exception) { false } }
            if (sims.isNotEmpty()) sims else all
        } catch (_: Exception) { emptyList() }
    }

    fun label(c: Context, h: PhoneAccountHandle): String = try {
        val a = tm(c).getPhoneAccount(h)
        val name = a?.label?.toString().orEmpty()
        val num = a?.address?.schemeSpecificPart.orEmpty()
        listOf(name, num).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { "SIM" }
    } catch (_: Exception) { "SIM" }

    fun saved(c: Context): PhoneAccountHandle? {
        val id = prefs(c).getString("sim_id", "") ?: ""
        if (id.isEmpty()) return null
        return list(c).firstOrNull { it.id == id }
    }
    fun save(c: Context, id: String) { prefs(c).edit().putString("sim_id", id).apply() }

    /** The SIM to use without asking: the one you chose, the only SIM, or the phone's default for calls. */
    fun resolve(c: Context): PhoneAccountHandle? {
        saved(c)?.let { return it }
        val l = list(c)
        if (l.size == 1) return l[0]
        return try { tm(c).getDefaultOutgoingPhoneAccount("tel")?.takeIf { l.isEmpty() || l.contains(it) } } catch (_: Exception) { null }
    }

    fun json(c: Context): String {
        val sel = resolve(c)
        val arr = JSONArray()
        list(c).forEach { h -> arr.put(JSONObject().put("id", h.id).put("label", label(c, h)).put("selected", saved(c) != null && sel?.id == h.id)) }
        return arr.toString()
    }
}
