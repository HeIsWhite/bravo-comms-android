package com.bravoaems.comms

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
import android.view.WindowManager
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

/** In-call screen: number, timer, answer / hang up, mute, speaker, keypad. Built in code — no layout files. */
class CallActivity : AppCompatActivity() {
    private lateinit var status: TextView
    private lateinit var answer: Button
    private lateinit var mute: Button
    private lateinit var speaker: Button
    private val tick = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable { override fun run() { refresh(); tick.postDelayed(this, 1000) } }
    private val listener: () -> Unit = { if (CallManager.call == null) finish() else refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (handleAction(intent)) return
        val dp = resources.displayMetrics.density
        fun btn(label: String, color: Int, onClick: () -> Unit) = Button(this).apply {
            text = label; setTextColor(Color.WHITE); textSize = 16f; isAllCaps = false; typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply { cornerRadius = 28 * dp; setColor(color) }
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(0, (56 * dp).toInt(), 1f).apply { setMargins((6 * dp).toInt(), (6 * dp).toInt(), (6 * dp).toInt(), (6 * dp).toInt()) }
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding((24 * dp).toInt(), (64 * dp).toInt(), (24 * dp).toInt(), (32 * dp).toInt())
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor("#0B2545"), Color.parseColor("#0E3A4E"), Color.parseColor("#15803D")))
        }
        root.addView(ImageView(this).apply { setImageResource(R.drawable.bubble); layoutParams = LinearLayout.LayoutParams((96 * dp).toInt(), (96 * dp).toInt()) })
        root.addView(TextView(this).apply { text = "BRAVO COMMS"; setTextColor(Color.parseColor("#86EFAC")); textSize = 13f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(0, (10 * dp).toInt(), 0, 0) })
        val who = ContactBook.lookup(this, CallManager.number)
        val name = who?.optString("n")?.takeIf { it.isNotEmpty() }
        // the voter's name, very large — then the number and everything we know
        root.addView(TextView(this).apply { text = name ?: CallManager.number.ifEmpty { "Unknown number" }; setTextColor(Color.WHITE); textSize = if (name != null) 38f else 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); gravity = Gravity.CENTER; setPadding(0, (14 * dp).toInt(), 0, 0); maxLines = 2 })
        if (name != null) root.addView(TextView(this).apply { text = CallManager.number; setTextColor(Color.parseColor("#CFE8D8")); textSize = 20f; gravity = Gravity.CENTER; setPadding(0, (4 * dp).toInt(), 0, 0) })
        if (who != null) {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((16 * dp).toInt(), (12 * dp).toInt(), (16 * dp).toInt(), (12 * dp).toInt())
                background = GradientDrawable().apply { cornerRadius = 18 * dp; setColor(Color.parseColor("#26FFFFFF")) }
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, (16 * dp).toInt(), 0, 0) } }
            fun line(label: String, v: String) { if (v.isEmpty()) return
                box.addView(TextView(this).apply { text = "$label   $v"; setTextColor(Color.WHITE); textSize = 16f; setPadding(0, (3 * dp).toInt(), 0, (3 * dp).toInt()) }) }
            line("LGA", who.optString("l")); line("Ward", who.optString("w")); line("PU", who.optString("pu"))
            line("Gender", who.optString("g")); line("Age", who.optString("a")); line("Work", who.optString("o")); line("Group", who.optString("grp"))
            line("Last call", who.optString("last")); line("Project", who.optString("p"))
            root.addView(box)
        } else if (CallManager.incoming) root.addView(TextView(this).apply { text = "Not on your contact list"; setTextColor(Color.parseColor("#FDE68A")); textSize = 15f; gravity = Gravity.CENTER; setPadding(0, (8 * dp).toInt(), 0, 0) })
        status = TextView(this).apply { setTextColor(Color.parseColor("#CFE8D8")); textSize = 18f; gravity = Gravity.CENTER; setPadding(0, (8 * dp).toInt(), 0, (28 * dp).toInt()) }
        root.addView(status)
        val keypad = GridLayout(this).apply { columnCount = 3; visibility = View.GONE }
        "123456789*0#".forEach { ch -> keypad.addView(Button(this).apply { text = ch.toString(); textSize = 22f; setTextColor(Color.WHITE); background = null; setOnClickListener { CallManager.dtmf(ch) } }) }
        val row1 = LinearLayout(this)
        mute = btn("Mute", Color.parseColor("#334155")) { CallManager.setMuted(!CallManager.isMuted()); refresh() }
        speaker = btn("Speaker", Color.parseColor("#334155")) { CallManager.setSpeaker(!CallManager.isSpeaker()); refresh() }
        row1.addView(mute); row1.addView(speaker); row1.addView(btn("Keypad", Color.parseColor("#334155")) { keypad.visibility = if (keypad.visibility == View.GONE) View.VISIBLE else View.GONE })
        root.addView(row1); root.addView(keypad)
        root.addView(Space(this).apply { layoutParams = LinearLayout.LayoutParams(1, 0, 1f) })
        val row2 = LinearLayout(this)
        answer = btn("Answer", Color.parseColor("#16A34A")) { CallManager.answer(); Notifications.cancelCall(this) }
        row2.addView(answer); row2.addView(btn("Hang up", Color.parseColor("#DC2626")) { CallManager.hangUp() })
        root.addView(row2)
        root.addView(TextView(this).apply { text = "Back to BRAVO COMMS"; setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(0, (18 * dp).toInt(), 0, 0)
            setOnClickListener { startActivity(Intent(this@CallActivity, MainActivity::class.java).putExtra("route", "calls").addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) } })
        setContentView(root)
        CallManager.addListener(listener)
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handleAction(intent) }

    /** Answer / Decline buttons on the ringing notification. Returns true if the screen should close. */
    private fun handleAction(i: Intent?): Boolean {
        when (i?.getStringExtra("action")) {
            "answer" -> { CallManager.answer(); Notifications.cancelCall(this) }
            "decline" -> { CallManager.hangUp(); Notifications.cancelCall(this); finish(); return true }
        }
        return false
    }
    override fun onResume() { super.onResume(); tick.post(ticker) }
    override fun onPause() { super.onPause(); tick.removeCallbacks(ticker) }
    override fun onDestroy() { CallManager.removeListener(listener); super.onDestroy() }

    private fun refresh() {
        val st = CallManager.stateOf(CallManager.call)
        val t = CallManager.talkSeconds()
        status.text = when (st) {
            Call.STATE_RINGING -> "Incoming call…"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling…"
            Call.STATE_ACTIVE -> "On call · %d:%02d".format(t / 60, t % 60)
            Call.STATE_HOLDING -> "On hold"
            else -> "Call ended"
        }
        answer.visibility = if (st == Call.STATE_RINGING) View.VISIBLE else View.GONE
        mute.alpha = if (CallManager.isMuted()) 1f else .6f
        speaker.alpha = if (CallManager.isSpeaker()) 1f else .6f
    }
}
