package com.aitechdb.ghostchat
import android.app.*
import android.content.Intent
import android.os.*
import java.io.File
import java.net.URLDecoder
import org.json.JSONObject
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.IHTTPSession
import fi.iki.elonen.NanoHTTPD.Response

class ServerService:Service() {
    companion object { const val START="apex.start"; const val STOP="apex.stop"; const val CHANNEL="apex-files"; const val PORT=8765 }
    private var server:FileServer?=null
    private var wake:PowerManager.WakeLock?=null
    override fun onCreate(){super.onCreate(); val nm=getSystemService(NOTIFICATION_SERVICE) as NotificationManager; nm.createNotificationChannel(NotificationChannel(CHANNEL,"APEX Files Server",NotificationManager.IMPORTANCE_LOW))}
    override fun onStartCommand(i:Intent?,f:Int,id:Int):Int {
        if(i?.action==STOP){stopSelf();return START_NOT_STICKY}
        val n=Notification.Builder(this,CHANNEL).setContentTitle("APEX FILES SERVER").setContentText("Dosya sunucusu çalışıyor").setSmallIcon(android.R.drawable.stat_sys_upload_done).build()
        if(Build.VERSION.SDK_INT>=34) startForeground(7,n,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(7,n)
        if(server==null) server=FileServer(File(filesDir,"shared").apply{mkdirs()}).also{it.start(NanoHTTPD.SOCKET_READ_TIMEOUT,false)}
        val pm=getSystemService(POWER_SERVICE) as PowerManager
        if(wake==null) wake=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"APEX:FilesServer").also{it.acquire()}
        return START_STICKY
    }
    override fun onDestroy(){server?.stop();server=null;wake?.let{if(it.isHeld)it.release()};wake=null;super.onDestroy()}
    override fun onBind(i:Intent?)=null

    private class FileServer(private val dir:File):NanoHTTPD("0.0.0.0",PORT) {
        override fun serve(s:IHTTPSession):Response {
            val path=s.uri ?: "/"
            if(s.method==Method.GET && path=="/") return newFixedLengthResponse(Response.Status.OK,"text/html; charset=utf-8",PAGE)
            if(s.method==Method.GET && path=="/api/files") {
                val arr=dir.listFiles()?.filter{it.isFile}?.sortedByDescending{it.lastModified()}?.map{ """{"name":${JSONObject.quote(it.name)},"size":${it.length()}}""" }?.joinToString(",") ?: ""
                return json("""{"files":[$arr],"freeBytes":${dir.usableSpace}}""")
            }
            if(s.method==Method.POST && path=="/api/upload") {
                val raw=s.headers["x-file-name"] ?: return json("""{"error":"Dosya adı eksik"}""",Response.Status.BAD_REQUEST)
                val name=URLDecoder.decode(raw,"UTF-8").substringAfterLast('/').substringAfterLast('\\').take(180).ifBlank{"upload.bin"}
                val free=dir.usableSpace
                val out=File(dir, "${System.currentTimeMillis()}_${name}")
                val temp=HashMap<String,String>()
                return try {
                    s.parseBody(temp)
                    val tempPath=temp["postData"] ?: throw IllegalStateException("Yükleme verisi alınamadı")
                    File(tempPath).inputStream().use { input -> out.outputStream().use { output ->
                        val buf=ByteArray(65536); var total=0L; var n:Int
                        while(input.read(buf).also{n=it}!=-1){ total+=n; if(total>free-1048576) throw IllegalStateException("Telefonda yeterli boş alan yok"); output.write(buf,0,n) }
                    } }
                    json("""{"ok":true,"name":${JSONObject.quote(out.name)},"size":${out.length()}}""")
                } catch(e:Exception) { out.delete(); json("""{"error":${JSONObject.quote(e.message ?: "Yükleme başarısız")}}""",Response.Status.INTERNAL_ERROR) }
                finally { temp["postData"]?.let { File(it).delete() } }
            }
            if(s.method==Method.GET && path.startsWith("/download/")) {
                val name=URLDecoder.decode(path.removePrefix("/download/"),"UTF-8")
                val file=File(dir,name)
                if(!file.canonicalPath.startsWith(dir.canonicalPath+File.separator)||!file.isFile) return json("""{"error":"Dosya bulunamadı"}""",Response.Status.NOT_FOUND)
                val r=newFixedLengthResponse(Response.Status.OK,"application/octet-stream",file.inputStream(),file.length())
                r.addHeader("Content-Disposition","attachment; filename*=UTF-8''"+java.net.URLEncoder.encode(file.name,"UTF-8").replace("+","%20"))
                return r
            }
            return json("""{"error":"Bulunamadı"}""",Response.Status.NOT_FOUND)
        }
        private fun json(body:String,status:Response.IStatus=Response.Status.OK)=newFixedLengthResponse(status,"application/json; charset=utf-8",body)
        companion object { val PAGE="""<!doctype html><html lang="tr"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>APEX FILES</title><style>*{box-sizing:border-box}body{margin:0;background:#09090f;color:#eee;font:16px system-ui;padding:24px}.wrap{max-width:760px;margin:auto}h1{color:#b69cff;letter-spacing:3px}.panel{background:#151520;border:1px solid #302943;border-radius:18px;padding:20px;margin:18px 0}button{background:#8c5cff;color:white;border:0;border-radius:12px;padding:13px 18px;font-weight:700}input{display:none}.file{padding:14px 0;border-bottom:1px solid #292638;display:flex;justify-content:space-between;gap:12px;flex-wrap:wrap}a{color:#bca5ff}.muted{color:#999;font-size:13px}</style><div class="wrap"><h1>APEX FILES</h1><p class="muted">Telefonun üzerinde çalışan ortak dosya alanı</p><div class="panel"><label for="f"><button>Dosya seç ve yükle</button></label><input id="f" type="file" multiple><p id="msg" class="muted">Dosyaları buraya yükleyebilirsin.</p></div><div class="panel"><h3>Paylaşılan dosyalar</h3><div id="files"></div></div></div><script>async function refresh(){let r=await fetch('/api/files'),d=await r.json();document.querySelector('#files').innerHTML=d.files.map(x=>'<div class="file"><span>'+esc(x.name)+'<br><small class="muted">'+(x.size/1048576).toFixed(2)+' MB</small></span><a href="/download/'+encodeURIComponent(x.name)+'">İndir</a></div>').join('')||'Henüz dosya yok';}function esc(s){return s.replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]))}document.querySelector('#f').onchange=async e=>{for(let file of e.target.files){document.querySelector('#msg').textContent='Yükleniyor: '+file.name;let r=await fetch('/api/upload',{method:'POST',headers:{'X-File-Name':encodeURIComponent(file.name)},body:file});let d=await r.json();document.querySelector('#msg').textContent=d.ok?'Yüklendi: '+file.name:(d.error||'Hata');}refresh()};refresh();setInterval(refresh,12000);</script></html>""" }
    }
}