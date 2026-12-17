package com.bravoaems.comms

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject

/**
 * BRAVO CALL screen: big avatar, name, number, live timer, round controls and a full details card.
 * Built in code, no layout files. Author: SVINTWHITE_BRAVO
 */
class CallActivity : AppCompatActivity() {
    private var dp = 1f
    private lateinit var status: TextView
    private lateinit var sub: TextView
    private lateinit var ringA: View
    private lateinit var ringB: View
    private lateinit var controls: LinearLayout
    private lateinit var keypad: LinearLayout
    private lateinit var actionRow: LinearLayout
    private lateinit var details: LinearLayout
    
    private val circles = mutableMapOf<String, Pair<ImageView, FrameLayout>>()
    private var anims = mutableListOf<ObjectAnimator>()
    private var closing = false
    private val tick = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable { override fun run() { refresh(); tick.postDelayed(this, 500) } }
    private val listener: () -> Unit = { refresh() }

    private fun px(v: Int) = (v * dp).toInt()
    private fun round(color: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build_SDK_ok()) { setShowWhenLocked(true); setTurnScreenOn(true) }
        if (handleAction(intent)) return
        dp = resources.displayMetrics.density
        val who: JSONObject? = ContactBook.lookup(this, CallManager.number)
        val name = who?.optString("n")?.takeIf { it.isNotEmpty() }

        val root = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#0A1F3D"), Color.parseColor("#0B3B47"), Color.parseColor("#0C5A3A")))
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(px(20), px(36), px(20), px(24)) }
        root.addView(col, FrameLayout.LayoutParams(-1, -1))

        // brand pill
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(px(12), px(6), px(14), px(6))
            background = GradientDrawable().apply { cornerRadius = px(20).toFloat(); setColor(Color.parseColor("#26FFFFFF")) }
        }
        pill.addView(ImageView(this).apply { setImageResource(R.drawable.bubble) }, LinearLayout.LayoutParams(px(22), px(22)))
        pill.addView(TextView(this).apply { text = "BRAVO CALL"; setTextColor(Color.WHITE); textSize = 12f; letterSpacing = .18f; typeface = Typeface.DEFAULT_BOLD; setPadding(px(8), 0, 0, 0) })
        col.addView(pill)

        // avatar with soft pulsing rings
        val av = FrameLayout(this)
        ringA = View(this).apply { background = round(Color.parseColor("#3322C55E")) }
        ringB = View(this).apply { background = round(Color.parseColor("#2222C55E")) }
        av.addView(ringA, FrameLayout.LayoutParams(px(132), px(132), Gravity.CENTER))
        av.addView(ringB, FrameLayout.LayoutParams(px(132), px(132), Gravity.CENTER))
        val initials = (name ?: "").split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }
        av.addView(TextView(this).apply {
            text = initials.ifEmpty { "#" }; setTextColor(Color.WHITE); textSize = 38f; typeface = Typeface.create("sans-serif-light", Typeface.NORMAL); gravity = Gravity.CENTER
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor("#22C55E"), Color.parseColor("#0E7490"))).apply { shape = GradientDrawable.OVAL }
        }, FrameLayout.LayoutParams(px(112), px(112), Gravity.CENTER))
        col.addView(av, LinearLayout.LayoutParams(px(150), px(150)).apply { topMargin = px(14) })

        col.addView(TextView(this).apply { text = name ?: CallManager.number.ifEmpty { "Unknown number" }; setTextColor(Color.WHITE); textSize = 30f; gravity = Gravity.CENTER; maxLines = 2
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) })
        col.addView(TextView(this).apply { text = if (name != null) formatNo(CallManager.number) else if (CallManager.incoming) "Not on your list" else ""; setTextColor(Color.parseColor("#B6D7C6")); textSize = 16f; gravity = Gravity.CENTER; setPadding(0, px(2), 0, 0) })
        status = TextView(this).apply { setTextColor(Color.WHITE); textSize = 19f; gravity = Gravity.CENTER; setPadding(0, px(8), 0, 0); typeface = Typeface.create("sans-serif-light", Typeface.NORMAL) }
        col.addView(status)
        sub = TextView(this).apply { setTextColor(Color.parseColor("#FCA5A5")); textSize = 14f; gravity = Gravity.CENTER; visibility = View.GONE }
        col.addView(sub)

        // details card (scrolls)
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(px(16), px(14), px(16), px(10))
            background = GradientDrawable().apply { cornerRadius = px(22).toFloat(); setColor(Color.parseColor("#22FFFFFF")); setStroke(px(1), Color.parseColor("#33FFFFFF")) }
        }
        buildDetails(who)
        scroll.addView(details)
        col.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = px(14); bottomMargin = px(12) })

        // control grid
        controls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val r1 = LinearLayout(this); val r2 = LinearLayout(this)
        r1.addView(ctl("mute", R.drawable.ic_c_mic, "mute") { CallManager.setMuted(!CallManager.isMuted()); refresh() })
        r1.addView(ctl("keypad", R.drawable.ic_c_keypad, "keypad") { showKeypad(true) })
        r1.addView(ctl("speaker", R.drawable.ic_c_speaker, "speaker") { CallManager.setSpeaker(!CallManager.isSpeaker()); refresh() })
        r2.addView(ctl("hold", R.drawable.ic_c_pause, "hold") { CallManager.toggleHold(); refresh() })
        r2.addView(ctl("notes", R.drawable.ic_c_notes, "log outcome") {
            startActivity(Intent(this, MainActivity::class.java).putExtra("route", "calls").addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NEW_TASK)) })
        r2.addView(ctl("info", R.drawable.ic_c_info, "details") { val sv = details.parent as View; sv.visibility = if (sv.visibility == View.GONE) View.GONE.let { View.VISIBLE } else View.GONE })
        controls.addView(r1); controls.addView(r2)

        keypad = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE; gravity = Gravity.CENTER_HORIZONTAL }
        val keys = listOf("123", "456", "789", "*0#")
        keys.forEach { row ->
            val l = LinearLayout(this)
            row.forEach { ch -> l.addView(TextView(this).apply {
                text = ch.toString(); textSize = 26f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                background = round(Color.parseColor("#2EFFFFFF")); setOnClickListener { CallManager.dtmf(ch) }
            }, LinearLayout.LayoutParams(px(66), px(66)).apply { setMargins(px(14), px(5), px(14), px(5)) }) }
            keypad.addView(l)
        }
        keypad.addView(TextView(this).apply { text = "Hide"; setTextColor(Color.WHITE); textSize = 15f; setPadding(px(20), px(8), px(20), px(8)); setOnClickListener { showKeypad(false) } })

        val bottom = FrameLayout(this)
        bottom.addView(controls, FrameLayout.LayoutParams(-1, -2))
        bottom.addView(keypad, FrameLayout.LayoutParams(-1, -2))
        col.addView(bottom, LinearLayout.LayoutParams(-1, -2))

        // answer / decline / end
        actionRow = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        col.addView(actionRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(14) })
        buildActions()
        setContentView(root)
        CallManager.addListener(listener)
        pulse()
        refresh()
    }

    private fun Build_SDK_ok() = android.os.Build.VERSION.SDK_INT >= 27

    private fun formatNo(n: String): String {
        val d = n.filter { it.isDigit() }
        return if (d.length == 11 && d.startsWith("0")) "${d.substring(0, 4)} ${d.substring(4, 7)} ${d.substring(7)}"
        else if (d.length == 13 && d.startsWith("234")) "+234 ${d.substring(3, 6)} ${d.substring(6, 9)} ${d.substring(9)}" else n
    }

    private fun ctl(key: String, icon: Int, label: String, onClick: () -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, px(6), 0, px(6)) }
        val f = FrameLayout(this).apply { background = round(Color.parseColor("#2EFFFFFF")); setOnClickListener { onClick() } }
        val i = ImageView(this).apply { setImageResource(icon); setColorFilter(Color.WHITE) }
        f.addView(i, FrameLayout.LayoutParams(px(28), px(28), Gravity.CENTER))
        box.addView(f, LinearLayout.LayoutParams(px(64), px(64)))
        box.addView(TextView(this).apply { text = label; setTextColor(Color.parseColor("#D9EBE0")); textSize = 12f; gravity = Gravity.CENTER; setPadding(0, px(4), 0, 0) })
        circles[key] = Pair(i, f)
        box.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        return box
    }

    private fun setOn(key: String, on: Boolean) {
        val (i, f) = circles[key] ?: return
        f.background = round(if (on) Color.WHITE else Color.parseColor("#2EFFFFFF"))
        i.setColorFilter(if (on) Color.parseColor("#0A1F3D") else Color.WHITE)
    }

    private fun showKeypad(on: Boolean) { keypad.visibility = if (on) View.VISIBLE else View.GONE; controls.visibility = if (on) View.GONE else View.VISIBLE }

    private fun roundAction(icon: Int, color: Int, label: String, size: Int, onClick: () -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        val f = FrameLayout(this).apply { background = round(color); setOnClickListener { onClick() }; elevation = px(6).toFloat() }
        f.addView(ImageView(this).apply { setImageResource(icon); setColorFilter(Color.WHITE) }, FrameLayout.LayoutParams(px(32), px(32), Gravity.CENTER))
        box.addView(f, LinearLayout.LayoutParams(px(size), px(size)))
        box.addView(TextView(this).apply { text = label; setTextColor(Color.WHITE); textSize = 13f; gravity = Gravity.CENTER; setPadding(0, px(6), 0, 0) })
        return box
    }

    private fun buildActions() {
        actionRow.removeAllViews()
        val ringing = CallManager.stateOf(CallManager.call) == Call.STATE_RINGING
        if (ringing) {
            actionRow.addView(roundAction(R.drawable.ic_c_end, Color.parseColor("#EF4444"), "Decline", 72) { CallManager.hangUp(); Notifications.cancelCall(this) }, LinearLayout.LayoutParams(0, -2, 1f))
            actionRow.addView(roundAction(R.drawable.ic_c_call, Color.parseColor("#22C55E"), "Accept", 72) { CallManager.answer(); Notifications.cancelCall(this) }, LinearLayout.LayoutParams(0, -2, 1f))
        } else {
            actionRow.addView(roundAction(R.drawable.ic_c_end, Color.parseColor("#EF4444"), "End", 72) { CallManager.hangUp() })
        }
        actionBuiltRinging = ringing
    }
    private var actionBuiltRinging = false

    private fun chip(text: String, bg: String, fg: String): TextView = TextView(this).apply {
        this.text = text; setTextColor(Color.parseColor(fg)); textSize = 12f; typeface = Typeface.DEFAULT_BOLD; setPadding(px(10), px(4), px(10), px(4))
        background = GradientDrawable().apply { cornerRadius = px(12).toFloat(); setColor(Color.parseColor(bg)) }
    }

    private fun buildDetails(who: JSONObject?) {
        details.removeAllViews()
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(TextView(this).apply { text = "CALLER DETAILS"; setTextColor(Color.parseColor("#9FD5B5")); textSize = 11f; letterSpacing = .16f; typeface = Typeface.DEFAULT_BOLD }, LinearLayout.LayoutParams(0, -2, 1f))
        if (who == null) head.addView(chip(if (CallManager.incoming) "Not on your list" else "Number only", "#FDE68A", "#78350F"))
        else who.optString("net").takeIf { it.isNotEmpty() }?.let { head.addView(chip(it, "#BBF7D0", "#14532D")) }
        details.addView(head)
        if (who == null) {
            details.addView(TextView(this).apply { text = "No voter record matches this number yet. After the call, log the outcome in BRAVO COMMS."; setTextColor(Color.parseColor("#D9EBE0")); textSize = 14f; setPadding(0, px(8), 0, px(4)) })
            return
        }
        val rows = mutableListOf<Pair<String, String>>()
        fun add(l: String, v: String?) { if (!v.isNullOrBlank()) rows.add(l to v) }
        add("LGA", who.optString("l")); add("Ward", who.optString("w"))
        add("Polling unit", listOf(who.optString("pu"), who.optString("pc")).filter { it.isNotEmpty() }.joinToString(" · "))
        add("Gender", who.optString("g")); add("Age", who.optString("a")); add("Occupation", who.optString("o")); add("Group", who.optString("grp"))
        add("Project", who.optString("p")); add("Attempts", who.optString("att")); add("Last call", who.optString("last"))
        who.optJSONObject("x")?.let { x -> x.keys().forEach { k -> add(k.replaceFirstChar { it.uppercase() }, x.optString(k)) } }
        rows.chunked(2).forEach { pair ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, px(10), 0, 0) }
            pair.forEach { (l, v) ->
                val cell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                cell.addView(TextView(this).apply { text = l.uppercase(); setTextColor(Color.parseColor("#9FD5B5")); textSize = 10f; letterSpacing = .1f })
                cell.addView(TextView(this).apply { text = v; setTextColor(Color.WHITE); textSize = 15f; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) })
                line.addView(cell, LinearLayout.LayoutParams(0, -2, 1f))
            }
            if (pair.size == 1) line.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            details.addView(line)
        }
    }

    private fun pulse() {
        fun ring(v: View, delay: Long) {
            val s1 = ObjectAnimator.ofFloat(v, "scaleX", .85f, 1.18f); val s2 = ObjectAnimator.ofFloat(v, "scaleY", .85f, 1.18f); val a = ObjectAnimator.ofFloat(v, "alpha", .9f, 0f)
            listOf(s1, s2, a).forEach { it.duration = 1800; it.repeatCount = ValueAnimator.INFINITE; it.startDelay = delay; it.start(); anims.add(it) }
        }
        ring(ringA, 0); ring(ringB, 900)
    }
    private fun stopPulse() { anims.forEach { it.cancel() }; anims.clear(); ringA.alpha = 0f; ringB.alpha = 0f }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handleAction(intent) }

    private fun handleAction(i: Intent?): Boolean {
        when (i?.getStringExtra("action")) {
            "answer" -> { CallManager.answer(); Notifications.cancelCall(this) }
            "decline" -> { CallManager.hangUp(); Notifications.cancelCall(this); finish(); return true }
        }
        return false
    }
    override fun onResume() { super.onResume(); tick.post(ticker) }
    override fun onPause() { super.onPause(); tick.removeCallbacks(ticker) }
    override fun onDestroy() { CallManager.removeListener(listener); tick.removeCallbacksAndMessages(null); anims.forEach { it.cancel() }; super.onDestroy() }

    private fun mmss(t: Long) = "%02d:%02d".format(t / 60, t % 60)

    private fun refresh() {
        if (!::status.isInitialized) return
        val c = CallManager.call
        if (c == null) {
            // finished: freeze the timer, show why, then close
            status.text = if (CallManager.endedTalk > 0) "Call ended · " + mmss(CallManager.endedTalk) else "Call ended"
            if (CallManager.cause.isNotEmpty() && CallManager.endedTalk == 0L) { sub.text = CallManager.cause; sub.visibility = View.VISIBLE }
            stopPulse()
            if (!closing) { closing = true; tick.removeCallbacks(ticker); tick.postDelayed({ finish() }, if (CallManager.cause.isNotEmpty() && CallManager.endedTalk == 0L) 2600 else 1200) }
            return
        }
        val st = CallManager.stateOf(c)
        val ringing = st == Call.STATE_RINGING
        if (ringing != actionBuiltRinging) buildActions()
        status.text = when (st) {
            Call.STATE_RINGING -> "BRAVO CALL · incoming…"
            Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_SELECT_PHONE_ACCOUNT, Call.STATE_PULLING_CALL -> "calling…"
            Call.STATE_HOLDING -> "on hold · " + mmss(CallManager.talkSeconds())
            Call.STATE_ACTIVE -> mmss(CallManager.talkSeconds())
            else -> "connecting…"
        }
        setOn("mute", CallManager.isMuted()); setOn("speaker", CallManager.isSpeaker()); setOn("hold", st == Call.STATE_HOLDING)
        controls.alpha = if (ringing) .4f else 1f
    }
}
