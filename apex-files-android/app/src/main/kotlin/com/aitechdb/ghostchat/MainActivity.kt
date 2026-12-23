package com.aitechdb.ghostchat

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.animation.Animation
import android.view.animation.ScaleAnimation
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : Activity() {
    private external fun quick_tunnel_start(port: Int): Long
    private external fun quick_tunnel_url(ctx: Long): String?
    private external fun quick_tunnel_stop(ctx: Long)
    private external fun initRustlsPlatformVerifier(context: Context)

    private var tunnel: Long = 0L
    private lateinit var status: TextView
    private lateinit var link: TextView
    private lateinit var start: TextView
    private lateinit var dot: View
    private lateinit var connection: TextView
    private lateinit var urlState: TextView
    private val busy = AtomicBoolean(false)
    private val purple = Color.rgb(139, 92, 246)
    private val muted = Color.rgb(146, 152, 168)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 9, 13)
        window.navigationBarColor = Color.rgb(8, 9, 13)
        System.loadLibrary("qttunnel")
        System.loadLibrary("qttunnel_jni")
        initRustlsPlatformVerifier(this)
        buildInterface()
    }

    private fun buildInterface() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(20), dp(22), dp(20))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(25, 23, 43), Color.rgb(8, 9, 13), Color.rgb(8, 9, 13))
            )
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(page) }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logo = label("A", 22f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = rounded(intArrayOf(Color.rgb(167, 139, 250), Color.rgb(91, 53, 201)), 14)
        }
        header.addView(logo, LinearLayout.LayoutParams(dp(46), dp(46)))
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        brand.addView(label("APEX FILES", 16f, Color.WHITE, true))
        brand.addView(label("PERSONAL FILE SERVER", 10f, muted, false))
        header.addView(brand)
        header.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        header.addView(label("ANDROID", 10f, Color.LTGRAY, true).apply {
            setPadding(dp(11), dp(7), dp(11), dp(7))
            background = rounded(intArrayOf(Color.rgb(35, 37, 49)), 30)
        })
        page.addView(header)

        page.addView(label("GÜVENLİ BAĞLANTI MERKEZİ", 11f, Color.rgb(170, 165, 201), true).apply {
            gravity = Gravity.CENTER
            letterSpacing = .18f
            setPadding(0, dp(36), 0, dp(7))
        })
        page.addView(label("Dosyaların her yerde.", 27f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
        })
        page.addView(label("Telefonunu kişisel dosya sunucuna dönüştür. Bağlantıyı başlat ve dosyalarına tarayıcıdan eriş.", 13f, muted, false).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(9), dp(8), 0)
        })

        val launchWrap = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(32), 0, dp(24))
        }
        start = label("BAŞLAT\nSUNUCUYU AKTİF ET", 15f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = rounded(intArrayOf(Color.rgb(57, 43, 105), Color.rgb(18, 16, 34)), 100)
            elevation = dp(12).toFloat()
            setPadding(dp(18), dp(18), dp(18), dp(18))
            isClickable = true
            isFocusable = true
            setOnClickListener { if (tunnel == 0L) startServer() else stopServer() }
        }
        launchWrap.addView(start, LinearLayout.LayoutParams(dp(174), dp(174)))
        page.addView(launchWrap)

        val stateRow = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        dot = View(this).apply { background = oval(Color.rgb(105, 112, 128)) }
        stateRow.addView(dot, LinearLayout.LayoutParams(dp(8), dp(8)))
        status = label("Sunucu şu anda kapalı", 12f, muted, false).apply { setPadding(dp(9), 0, 0, 0) }
        stateRow.addView(status)
        page.addView(stateRow)

        val urlCard = card()
        val urlHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        urlHeader.addView(label("GENEL ERİŞİM ADRESİ", 11f, Color.WHITE, true))
        urlHeader.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        urlState = label("BAĞLANTI BEKLİYOR", 9f, muted, false)
        urlHeader.addView(urlState)
        urlCard.addView(urlHeader)
        link = label("Sunucuyu başlattığında bağlantı burada görünür", 12f, Color.rgb(190, 174, 245), false).apply {
            setPadding(dp(11), dp(13), dp(11), dp(13))
            background = rounded(intArrayOf(Color.rgb(23, 25, 35)), 10)
            setTextIsSelectable(true)
        }
        urlCard.addView(link, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        val copy = TextView(this).apply {
            text = "BAĞLANTIYI KOPYALA"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(217, 203, 255))
            background = rounded(intArrayOf(Color.rgb(33, 26, 56)), 10)
            setPadding(dp(13), dp(12), dp(13), dp(12))
            setOnClickListener {
                val value = link.text.toString()
                if (value.startsWith("https://")) {
                    val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("APEX FILES", value))
                    Toast.makeText(this@MainActivity, "Bağlantı kopyalandı", Toast.LENGTH_SHORT).show()
                } else Toast.makeText(this@MainActivity, "Önce sunucuyu başlat", Toast.LENGTH_SHORT).show()
            }
        }
        urlCard.addView(copy, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(9) })
        page.addView(urlCard, matchWrap().apply { topMargin = dp(20) })

        val info = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        info.addView(infoCard("YEREL SUNUCU", "Port 8765"), LinearLayout.LayoutParams(0, dp(75), 1f).apply { rightMargin = dp(5); topMargin = dp(11) })
        val connectionCard = card()
        connectionCard.addView(label("BAĞLANTI", 10f, muted, true))
        connection = label("Kapalı", 13f, Color.WHITE, true).apply { setPadding(0, dp(8), 0, 0) }
        connectionCard.addView(connection)
        info.addView(connectionCard, LinearLayout.LayoutParams(0, dp(75), 1f).apply { leftMargin = dp(5); topMargin = dp(11) })
        page.addView(info)

        page.addView(label("APEX FILES · KİŞİSEL DOSYA SUNUCUSU", 10f, Color.rgb(104, 110, 126), false).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, dp(5))
        })
        setContentView(scroll)
    }

    private fun startServer() {
        if (!busy.compareAndSet(false, true)) return
        setUiStarting()
        val serviceIntent = Intent(this, ServerService::class.java).setAction(ServerService.START)
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent) else startService(serviceIntent)
        } catch (e: Exception) {
            busy.set(false)
            setUiError("Android servisi başlatılamadı: ${e.message}")
            return
        }
        Thread {
            try {
                // Give NanoHTTPD a moment to bind to port 8765 before opening the public tunnel.
                Thread.sleep(900)
                val context = quick_tunnel_start(8765)
                val publicUrl = if (context != 0L) quick_tunnel_url(context) else null
                runOnUiThread {
                    tunnel = context
                    busy.set(false)
                    start.isEnabled = true
                    start.alpha = 1f
                    if (!publicUrl.isNullOrBlank()) {
                        link.text = publicUrl
                        status.text = "Sunucu çalışıyor · Herkese açık"
                        connection.text = "Aktif"
                        urlState.text = "BAĞLANTI AKTİF"
                        dot.background = oval(Color.rgb(50, 213, 131))
                        start.text = "DURDUR\nSUNUCUYU DEVRE DIŞI BIRAK"
                        start.background = rounded(intArrayOf(Color.rgb(112, 35, 55), Color.rgb(35, 14, 24)), 100)
                    } else {
                        if (context != 0L) quick_tunnel_stop(context)
                        tunnel = 0L
                        stopService(Intent(this, ServerService::class.java))
                        setUiError("Tünel açılamadı. Tekrar deneyebilirsin.")
                    }
                }
            } catch (e: Throwable) {
                runOnUiThread {
                    busy.set(false)
                    stopService(Intent(this, ServerService::class.java))
                    setUiError("Başlatma hatası: ${e.message ?: "Bilinmeyen hata"}")
                }
            }
        }.start()
    }

    private fun stopServer() {
        if (!busy.compareAndSet(false, true)) return
        val context = tunnel
        tunnel = 0L
        Thread {
            try { if (context != 0L) quick_tunnel_stop(context) } catch (_: Throwable) {}
            runOnUiThread {
                stopService(Intent(this, ServerService::class.java))
                busy.set(false)
                link.text = "Sunucuyu başlattığında bağlantı burada görünür"
                status.text = "Sunucu şu anda kapalı"
                connection.text = "Kapalı"
                urlState.text = "BAĞLANTI BEKLİYOR"
                dot.background = oval(Color.rgb(105, 112, 128))
                start.text = "BAŞLAT\nSUNUCUYU AKTİF ET"
                start.background = rounded(intArrayOf(Color.rgb(57, 43, 105), Color.rgb(18, 16, 34)), 100)
            }
        }.start()
    }

    private fun setUiStarting() {
        status.text = "Sunucu başlatılıyor..."
        connection.text = "Bağlanıyor"
        urlState.text = "BAĞLANTI KURULUYOR"
        dot.background = oval(Color.rgb(245, 190, 70))
        start.isEnabled = false
        start.alpha = .65f
    }

    private fun setUiError(message: String) {
        status.text = message
        connection.text = "Hata"
        urlState.text = "BAĞLANTI HATASI"
        dot.background = oval(Color.rgb(255, 82, 104))
        start.text = "TEKRAR DENE\nSUNUCUYU BAŞLAT"
        start.isEnabled = true
        start.alpha = 1f
        start.background = rounded(intArrayOf(Color.rgb(57, 43, 105), Color.rgb(18, 16, 34)), 100)
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(15), dp(15), dp(15), dp(15))
        background = rounded(intArrayOf(Color.rgb(13, 15, 21), Color.rgb(13, 15, 21)), 17, Color.rgb(37, 41, 54))
    }

    private fun infoCard(title: String, value: String) = card().apply {
        addView(label(title, 10f, muted, true))
        addView(label(value, 13f, Color.WHITE, true).apply { setPadding(0, dp(8), 0, 0) })
    }

    private fun rounded(colors: IntArray, radius: Int, stroke: Int? = null) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR, colors
    ).apply {
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun oval(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private fun matchWrap() = LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT)
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        // Keep the foreground service and tunnel alive if Android recreates the activity.
        super.onDestroy()
    }
}
