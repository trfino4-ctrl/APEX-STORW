package com.apex.bridge;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

public final class TokenStore {
    private static SharedPreferences prefs(Context c) throws Exception {
        MasterKey key=new MasterKey.Builder(c).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build();
        return EncryptedSharedPreferences.create(c,"apex_secure",key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
    }
    public static void save(Context c,String token,String login) throws Exception {
        prefs(c).edit().putString("token",token).putString("login",login).apply();
    }
    public static String load(Context c) {
        try{return prefs(c).getString("token","");}catch(Exception e){return "";}
    }
    public static String login(Context c) {
        try{return prefs(c).getString("login","");}catch(Exception e){return "";}
    }
    public static void clear(Context c) {
        try{prefs(c).edit().clear().apply();}catch(Exception ignored){}
    }
}
