package com.apex.bridge;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.content.Intent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.net.Uri;
import android.widget.Toast;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONObject;

public class AuthActivity extends Activity {
    private volatile boolean cancelled=false;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        if(!TokenStore.load(this).isEmpty()&&!TokenStore.login(this).isEmpty()){
            startForegroundService(new Intent(this,BridgeService.class));finish();return;
        }
        new Thread(()->authenticate()).start();
    }
    private void authenticate(){
        try{
            HttpURLConnection c=(HttpURLConnection)new URL("https://github.com/login/device/code").openConnection();
            c.setRequestMethod("POST");c.setDoOutput(true);
            c.setRequestProperty("Accept","application/json");
            c.setRequestProperty("Content-Type","application/x-www-form-urlencoded");
            c.getOutputStream().write(("client_id="+BuildConfig.GITHUB_CLIENT_ID+"&scope=public_repo").getBytes("UTF-8"));
            JSONObject j=new JSONObject(new String(c.getInputStream().readAllBytes(),"UTF-8"));c.disconnect();
            String code=j.getString("user_code"),device=j.getString("device_code");
            int interval=j.optInt("interval",5);
            long expires=System.currentTimeMillis()+j.optInt("expires_in",900)*1000L;
            runOnUiThread(()->{
                ClipboardManager cb=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                cb.setPrimaryClip(ClipData.newPlainText("GitHub doğrulama kodu",code));
                Toast.makeText(this,"GitHub kodu panoya kopyalandı.",Toast.LENGTH_SHORT).show();
                new AlertDialog.Builder(this).setTitle("GitHub ile bağlantı")
                    .setMessage("GitHub sayfasında bu kodu gir:\n\n"+code)
                    .setPositiveButton("GitHub'ı aç",(d,w)->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/login/device"))))
                    .setNegativeButton("İptal",(d,w)->{cancelled=true;finish();}).setOnCancelListener(d->{cancelled=true;finish();}).show();
            });
            while(System.currentTimeMillis()<expires&&!cancelled){
                Thread.sleep(interval*1000L);
                HttpURLConnection p=(HttpURLConnection)new URL("https://github.com/login/oauth/access_token").openConnection();
                p.setRequestMethod("POST");p.setDoOutput(true);
                p.setRequestProperty("Accept","application/json");
                p.setRequestProperty("Content-Type","application/x-www-form-urlencoded");
                String q="client_id="+BuildConfig.GITHUB_CLIENT_ID+"&device_code="+device+"&grant_type=urn:ietf:params:oauth:grant-type:device_code";
                p.getOutputStream().write(q.getBytes("UTF-8"));
                JSONObject r=new JSONObject(new String((p.getResponseCode()<400?p.getInputStream():p.getErrorStream()).readAllBytes(),"UTF-8"));
                p.disconnect();
                if(r.has("access_token")){
                    String token=r.getString("access_token");
                    String login=verifyToken(token);
                    if(login.isEmpty())throw new Exception("GitHub hesabı doğrulanamadı.");
                    TokenStore.save(this,token,login);
                    runOnUiThread(()->{
                        Toast.makeText(this,"@"+login+" hesabı bağlandı.",Toast.LENGTH_LONG).show();
                        startForegroundService(new Intent(this,BridgeService.class));finish();
                    });
                    return;
                }
                String error=r.optString("error","");
                if("slow_down".equals(error))interval+=5;
                else if(!"authorization_pending".equals(error))throw new Exception("GitHub giriş hatası: "+error);
            }
            if(!cancelled)runOnUiThread(()->{Toast.makeText(this,"GitHub bağlantısı tamamlanmadı. Tekrar deneyebilirsin.",Toast.LENGTH_LONG).show();finish();});
        }catch(Exception e){if(!cancelled)runOnUiThread(()->{Toast.makeText(this,"Bağlantı hatası: "+e.getMessage(),Toast.LENGTH_LONG).show();finish();});}
    }
    private String verifyToken(String token)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL("https://api.github.com/user").openConnection();
        c.setRequestProperty("Authorization","Bearer "+token);
        c.setRequestProperty("Accept","application/vnd.github+json");
        c.setConnectTimeout(10000);c.setReadTimeout(10000);
        if(c.getResponseCode()!=200){c.disconnect();return "";}
        JSONObject user=new JSONObject(new String(c.getInputStream().readAllBytes(),"UTF-8"));
        c.disconnect();return user.optString("login","");
    }
    @Override protected void onDestroy(){cancelled=true;super.onDestroy();}
}
