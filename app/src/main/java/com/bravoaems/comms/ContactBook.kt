package com.bravoaems.comms

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * The call partner's own contact list, handed over by the web app (name, LGA, ward, PU, gender, age…).
 * Kept on the phone so an incoming call shows who is calling even when BRAVO COMMS is closed or offline.
 * Author: SVINTWHITE_BRAVO
 */
object ContactBook {
    private var cache: JSONObject? = null
    private fun file(ctx: Context) = File(ctx.filesDir, "bravo_book.json")
    fun key(number: String): String = number.filter { it.isDigit() }.takeLast(10)
    fun save(ctx: Context, json: String) {
        try { val o = JSONObject(json); file(ctx).writeText(json); cache = o } catch (_: Exception) {}
    }
    fun lookup(ctx: Context, number: String): JSONObject? {
        val k = key(number); if (k.length < 7) return null
        if (cache == null) cache = try { JSONObject(file(ctx).readText()) } catch (_: Exception) { JSONObject() }
        return cache?.optJSONObject(k)
    }
    /** "Female · 45 · Trader" */
    fun person(c: JSONObject): String = listOf(c.optString("g"), c.optString("a").let { if (it.isNotEmpty()) "Age $it" else "" }, c.optString("o")).filter { it.isNotEmpty() }.joinToString(" · ")
    /** "Asa LGA · Owode ward · PU 11" */
    fun place(c: JSONObject): String = listOf(c.optString("l").let { if (it.isNotEmpty()) "$it LGA" else "" }, c.optString("w").let { if (it.isNotEmpty()) "$it ward" else "" }, c.optString("pu")).filter { it.isNotEmpty() }.joinToString(" · ")
}
