package com.bravoaems.comms

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * In-app browser. Links tapped inside BRAVO COMMS open here first.
 * The drop-down (top right) lets the person open the same page in Chrome or another browser.
 */
class BrowserActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private lateinit var titleView: TextView
    private lateinit var hostView: TextView
    private lateinit var bar: ProgressBar
    private var url: String = ""

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        url = intent.dataString ?: intent.getStringExtra("url") ?: run { finish(); return }

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.WHITE) }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#0B6B3A")); setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        fun btn(label: String, desc: String, click: (View) -> Unit) = TextView(this).apply {
            text = label; textSize = 22f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            contentDescription = desc; minWidth = dp(48); minHeight = dp(48); setOnClickListener(click)
        }
        top.addView(btn("\u2715", "Close") { finish() })
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(4), 0, dp(4), 0) }
        titleView = TextView(this).apply { setTextColor(Color.WHITE); textSize = 15f; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; text = "Loading\u2026" }
        hostView = TextView(this).apply { setTextColor(Color.parseColor("#CFEBDD")); textSize = 12f; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; text = Uri.parse(url).host ?: "" }
        titles.addView(titleView); titles.addView(hostView)
        top.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(btn("\u21BB", "Reload") { web.reload() })
        val more = btn("\u25BE", "Open in\u2026") { v -> showMenu(v) }
        more.text = "\u25BE"; more.textSize = 26f
        top.addView(more)
        root.addView(top, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; progress = 0 }
        root.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)))

        web = WebView(this)
        root.addView(FrameLayout(this).apply { addView(web) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(b.left, b.top, b.right, b.bottom); insets
        }

        with(web.settings) { javaScriptEnabled = true; domStorageEnabled = true; setSupportZoom(true); builtInZoomControls = true; displayZoomControls = false }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest): Boolean {
                val u = req.url
                if (u.scheme == "http" || u.scheme == "https") return false
                // tel:, mailto:, whatsapp: and similar go to the apps that handle them
                try { startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (_: Exception) {}
                return true
            }
            override fun onPageFinished(v: WebView, u: String) { url = u; hostView.text = Uri.parse(u).host ?: ""; bar.visibility = View.GONE }
            override fun onPageStarted(v: WebView, u: String, f: android.graphics.Bitmap?) { url = u; bar.visibility = View.VISIBLE }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(v: WebView, p: Int) { bar.progress = p }
            override fun onReceivedTitle(v: WebView, t: String?) { if (!t.isNullOrBlank()) titleView.text = t }
        }
        web.setDownloadListener { dl, _, _, _, _ -> try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(dl))) } catch (_: Exception) {} }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (web.canGoBack()) web.goBack() else finish() }
        })
        if (savedInstanceState != null) web.restoreState(savedInstanceState) else web.loadUrl(url)
    }

    private fun showMenu(anchor: View) {
        val m = PopupMenu(this, anchor)
        m.menu.add(0, 1, 0, "Open in Chrome")
        m.menu.add(0, 2, 1, "Open in another browser\u2026")
        m.menu.add(0, 3, 2, "Copy link")
        m.menu.add(0, 4, 3, "Share link")
        m.setOnMenuItemClickListener {
            when (it.itemId) {
                1 -> openInChrome()
                2 -> try { startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "Open with")) } catch (_: Exception) {}
                3 -> { (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("link", url)); Toast.makeText(this, "Link copied", Toast.LENGTH_SHORT).show() }
                4 -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url), "Share link"))
            }
            true
        }
        m.show()
    }

    private fun openInChrome() {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage("com.android.chrome")
        try { startActivity(i) } catch (_: Exception) {
            // Chrome is not installed: fall back to the phone's default browser
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {}
        }
    }

    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); web.saveState(outState) }
    override fun onDestroy() { web.destroy(); super.onDestroy() }
}
