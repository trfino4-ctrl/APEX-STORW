package com.apex.bridge;

import android.app.*;
import android.content.Intent;
import android.os.IBinder;
import java.net.*;
import java.io.*;
import org.json.*;

public class BridgeService extends Service {
    private volatile boolean running;
    @Override public void onCreate(){
        super.onCreate();
        NotificationChannel ch=new NotificationChannel("apex_bridge","APEX Bridge",NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        getSharedPreferences("secure",MODE_PRIVATE).edit().putBoolean("active",true).apply();
        startForeground(7,new Notification.Builder(this,"apex_bridge").setContentTitle("APEX Bridge aktif").setContentText("GitHub komutları izleniyor").setSmallIcon(android.R.drawable.stat_sys_upload).build());
    }
    @Override public int onStartCommand(Intent i,int f,int id){
        if(!running){running=true;new Thread(this::loop).start();}
        return START_STICKY;
    }
    private void loop(){
        String token=TokenStore.load(this);
        if(token.isEmpty()){stopSelf();return;}
        long since=0;
        while(running){
            HttpURLConnection c=null;
            try{
                URL u=new URL("https://api.github.com/repos/"+BuildConfig.GITHUB_OWNER+"/"+BuildConfig.GITHUB_REPO+"/issues/"+BuildConfig.GITHUB_ISSUE+"/comments?per_page=50");
                c=(HttpURLConnection)u.openConnection();
                c.setRequestProperty("Authorization","Bearer "+token);
                c.setRequestProperty("Accept","application/vnd.github+json");
                c.setConnectTimeout(10000);c.setReadTimeout(10000);
                int status=c.getResponseCode();
                if(status==401){
                    TokenStore.clear(this);
                    getSharedPreferences("secure",MODE_PRIVATE).edit().putBoolean("active",false).apply();
                    stopSelf();return;
                }
                if(status>=200&&status<300){
                    JSONArray a=new JSONArray(new String(c.getInputStream().readAllBytes(),"UTF-8"));
                    for(int n=0;n<a.length();n++){
                        JSONObject x=a.getJSONObject(n);long id=x.getLong("id");
                        if(id<=since)continue;since=Math.max(since,id);
                        if(!x.getJSONObject("user").optString("login").equals(BuildConfig.GITHUB_OWNER))continue;
                        String out=execute(x.optString("body","").trim());
                        if(out!=null)comment(token,"APEX Bridge: "+out);
                    }
                }
            }catch(Exception ignored){}finally{if(c!=null)c.disconnect();}
            try{Thread.sleep(10000);}catch(InterruptedException e){break;}
        }
        stopSelf();
    }
    private String execute(String cmd){
        if(cmd.equals("!ps4 ping")){
            try(Socket s=new Socket()){s.connect(new InetSocketAddress(BuildConfig.PS4_HOST,BuildConfig.PS4_PORT),3000);return "PS4 FTP bağlantısı açık.";}
            catch(Exception e){return "PS4 bağlantısı başarısız: "+e.getMessage();}
        }
        if(cmd.startsWith("!ps4 list ")){
            String path=cmd.substring(10).trim();
            if(!path.startsWith("/")||path.contains(".."))return "Geçersiz klasör yolu.";
            return "Listeleme komutu alındı; bu sürümde yalnızca ping etkin. Dosya işlemleri kapalı.";
        }
        return null;
    }
    private void comment(String token,String body)throws Exception{
        URL u=new URL("https://api.github.com/repos/"+BuildConfig.GITHUB_OWNER+"/"+BuildConfig.GITHUB_REPO+"/issues/"+BuildConfig.GITHUB_ISSUE+"/comments");
        HttpURLConnection c=(HttpURLConnection)u.openConnection();c.setRequestMethod("POST");c.setDoOutput(true);
        c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Accept","application/vnd.github+json");c.setRequestProperty("Content-Type","application/json");
        c.getOutputStream().write(new JSONObject().put("body",body).toString().getBytes("UTF-8"));
        int status=c.getResponseCode();if(status>=400){InputStream e=c.getErrorStream();if(e!=null)e.close();}else c.getInputStream().close();c.disconnect();
    }
    @Override public void onDestroy(){running=false;getSharedPreferences("secure",MODE_PRIVATE).edit().putBoolean("active",false).apply();stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
    @Override public IBinder onBind(Intent i){return null;}
}
