package com.apex.bridge;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private WebView web;
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF000000);
        getWindow().setNavigationBarColor(0xFF000000);
        web=new WebView(this); web.setBackgroundColor(0xFF000000);
        WebSettings settings=web.getSettings(); settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(false); settings.setAllowContentAccess(false);
        web.addJavascriptInterface(new BridgeUi(),"ApexBridge");
        web.setWebViewClient(new WebViewClient()); setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
        verifySavedAccount();
    }
    @Override protected void onResume(){super.onResume();if(web!=null)syncState();}
    private void syncState(){
        boolean active=getSharedPreferences("secure",MODE_PRIVATE).getBoolean("active",false);
        String login=TokenStore.login(this);
        boolean connected=!TokenStore.load(this).isEmpty()&&!login.isEmpty();
        web.post(()->web.evaluateJavascript("window.setBridgeActive("+active+");window.setGithubAccount("+JSONObject.quote(login)+","+connected+")",null));
    }
    private void verifySavedAccount(){
        String token=TokenStore.load(this);
        if(token.isEmpty()){syncState();return;}
        new Thread(()->{
            HttpURLConnection c=null;
            try{
                c=(HttpURLConnection)new URL("https://api.github.com/user").openConnection();
                c.setRequestProperty("Authorization","Bearer "+token);
                c.setRequestProperty("Accept","application/vnd.github+json");
                c.setConnectTimeout(10000);c.setReadTimeout(10000);
                if(c.getResponseCode()==200){
                    JSONObject user=new JSONObject(new String(c.getInputStream().readAllBytes(),"UTF-8"));
                    String login=user.optString("login","");
                    if(!login.isEmpty())TokenStore.save(this,token,login);
                } else if(c.getResponseCode()==401||c.getResponseCode()==403){
                    TokenStore.clear(this);
                    stopService(new Intent(this,BridgeService.class));
                    getSharedPreferences("secure",MODE_PRIVATE).edit().putBoolean("active",false).apply();
                }
            }catch(Exception ignored){}finally{if(c!=null)c.disconnect();}
            runOnUiThread(this::syncState);
        }).start();
    }
    private class BridgeUi{
        @JavascriptInterface public boolean isActive(){return getSharedPreferences("secure",MODE_PRIVATE).getBoolean("active",false);}
        @JavascriptInterface public String getAccountName(){return TokenStore.login(MainActivity.this);}
        @JavascriptInterface public boolean isConnected(){return !TokenStore.load(MainActivity.this).isEmpty()&&!TokenStore.login(MainActivity.this).isEmpty();}
        @JavascriptInterface public void toggle(){
            runOnUiThread(()->{
                boolean active=getSharedPreferences("secure",MODE_PRIVATE).getBoolean("active",false);
                if(active){stopService(new Intent(MainActivity.this,BridgeService.class));getSharedPreferences("secure",MODE_PRIVATE).edit().putBoolean("active",false).apply();syncState();}
                else if(isConnected()){startForegroundService(new Intent(MainActivity.this,BridgeService.class));syncState();}
                else{startActivity(new Intent(MainActivity.this,AuthActivity.class));}
            });
        }
        @JavascriptInterface public void disconnect(){
            runOnUiThread(()->{
                stopService(new Intent(MainActivity.this,BridgeService.class));
                TokenStore.clear(MainActivity.this);
                getSharedPreferences("secure",MODE_PRIVATE).edit().putBoolean("active",false).apply();
                syncState();
            });
        }
    }
    @Override public void onBackPressed(){super.onBackPressed();}
}
