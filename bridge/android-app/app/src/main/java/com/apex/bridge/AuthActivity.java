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
import java.io.*;
import org.json.JSONObject;

public class AuthActivity extends Activity {
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        new Thread(() -> {
            try {
                URL u = new URL("https://github.com/login/device/code");
                HttpURLConnection c = (HttpURLConnection)u.openConnection();
                c.setRequestMethod("POST"); c.setDoOutput(true);
                c.setRequestProperty("Accept","application/json");
                c.setRequestProperty("Content-Type","application/x-www-form-urlencoded");
                String body = "client_id=" + BuildConfig.GITHUB_CLIENT_ID + "&scope=public_repo";
                c.getOutputStream().write(body.getBytes("UTF-8"));
                JSONObject j = new JSONObject(new String(c.getInputStream().readAllBytes(),"UTF-8"));
                String code=j.getString("user_code"), device=j.getString("device_code");
                runOnUiThread(() -> {
                    ClipboardManager clipboard = (ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                    clipboard.setPrimaryClip(ClipData.newPlainText("GitHub doğrulama kodu", code));
                    Toast.makeText(this, "GitHub kodu panoya kopyalandı.", Toast.LENGTH_SHORT).show();
                    new AlertDialog.Builder(this).setTitle("GitHub ile giriş")
                    .setMessage("GitHub sayfasında bu kodu gir:\n\n"+code)
                    .setPositiveButton("GitHub'ı aç", (d,w)->startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/login/device"))))
                    .setNegativeButton("İptal",(d,w)->finish()).show();
                });
                int interval=j.optInt("interval",5);
                long expires=System.currentTimeMillis()+j.optInt("expires_in",900)*1000L;
                while(System.currentTimeMillis()<expires) {
                    Thread.sleep(interval*1000L);
                    HttpURLConnection p=(HttpURLConnection)new URL("https://github.com/login/oauth/access_token").openConnection();
                    p.setRequestMethod("POST"); p.setDoOutput(true);
                    p.setRequestProperty("Accept","application/json");
                    p.setRequestProperty("Content-Type","application/x-www-form-urlencoded");
                    String q="client_id="+BuildConfig.GITHUB_CLIENT_ID+"&device_code="+device+"&grant_type=urn:ietf:params:oauth:grant-type:device_code";
                    p.getOutputStream().write(q.getBytes("UTF-8"));
                    JSONObject r=new JSONObject(new String((p.getResponseCode()<400?p.getInputStream():p.getErrorStream()).readAllBytes(),"UTF-8"));
                    if(r.has("access_token")) {
                        TokenStore.save(this,r.getString("access_token"));
                        startForegroundService(new Intent(this,BridgeService.class));
                        finish(); return;
                    }
                    String error=r.optString("error","");
                    if("slow_down".equals(error)) interval+=5;
                    if(!"authorization_pending".equals(error) && !"slow_down".equals(error)) break;
                }
                runOnUiThread(()->Toast.makeText(this,"GitHub girişi tamamlanmadı.",Toast.LENGTH_LONG).show());
                finish();
            } catch(Exception e) { runOnUiThread(()->Toast.makeText(this,"Giriş hatası: "+e.getMessage(),Toast.LENGTH_LONG).show()); finish(); }
        }).start();
    }
}
