package com.aitechdb.ghostchat
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.*
import android.view.Gravity
import android.graphics.Color
import android.content.Context
import android.os.Build
import android.net.Uri
import android.content.ClipData
import android.content.ClipboardManager

class MainActivity : Activity() {
    private external fun quick_tunnel_start(port:Int):Long
    private external fun quick_tunnel_url(ctx:Long):String?
    private external fun quick_tunnel_stop(ctx:Long)
    private external fun initRustlsPlatformVerifier(context: Context)
    private var tunnel:Long=0
    private lateinit var status:TextView
    private lateinit var link:TextView
    private lateinit var start:Button
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        System.loadLibrary("qttunnel"); System.loadLibrary("qttunnel_jni")
        initRustlsPlatformVerifier(this)
        val root=LinearLayout(this).apply { orientation=1; gravity=Gravity.CENTER; setPadding(28,36,28,28); setBackgroundColor(Color.rgb(8,8,12)) }
        val title=TextView(this).apply { text="APEX FILES"; textSize=30f; setTextColor(Color.WHITE); gravity=Gravity.CENTER }
        status=TextView(this).apply { text="Sunucu kapalı"; textSize=16f; setTextColor(Color.LTGRAY); gravity=Gravity.CENTER; setPadding(0,28,0,20) }
        link=TextView(this).apply { text=""; textSize=14f; setTextColor(Color.rgb(170,140,255)); gravity=Gravity.CENTER; setPadding(0,20,0,20) }
        start=Button(this).apply { text="BAŞLAT"; setOnClickListener { if(tunnel==0L) startServer() else stopServer() } }
        val copy=Button(this).apply { text="BAĞLANTIYI KOPYALA"; setOnClickListener { val s=link.text.toString(); if(s.startsWith("https://")) { val cm=getSystemService(CLIPBOARD_SERVICE) as ClipboardManager; cm.setPrimaryClip(ClipData.newPlainText("APEX FILES",s)); Toast.makeText(this@MainActivity,"Link kopyalandı",Toast.LENGTH_SHORT).show() } } }
        root.addView(title); root.addView(status); root.addView(link); root.addView(start); root.addView(copy)
        setContentView(root)
    }
    private fun startServer() {
        start.isEnabled=false; status.text="Sunucu başlatılıyor..."
        val svc=Intent(this,ServerService::class.java).setAction(ServerService.START)
        if(Build.VERSION.SDK_INT>=26) startForegroundService(svc) else startService(svc)
        Thread {
            try {
                val ctx=quick_tunnel_start(8765)
                val url=if(ctx!=0L) quick_tunnel_url(ctx) else null
                runOnUiThread {
                    tunnel=ctx; start.isEnabled=true
                    if(url!=null) { link.text=url; status.text="ÇALIŞIYOR • Herkese açık"; start.text="DURDUR" }
                    else { status.text="Tünel açılamadı"; start.text="TEKRAR DENE" }
                }
            } catch(e:Throwable) { runOnUiThread { start.isEnabled=true; status.text="Hata: ${e.message}"; start.text="TEKRAR DENE" } }
        }.start()
    }
    private fun stopServer() {
        val ctx=tunnel; tunnel=0
        Thread { if(ctx!=0L) quick_tunnel_stop(ctx) }.start()
        stopService(Intent(this,ServerService::class.java))
        link.text=""; status.text="Sunucu kapalı"; start.text="BAŞLAT"
    }
}
