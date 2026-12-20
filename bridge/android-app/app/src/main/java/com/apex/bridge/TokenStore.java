package com.apex.bridge;

import android.content.Context;
import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

public final class TokenStore {
    private static androidx.security.crypto.EncryptedSharedPreferences prefs(Context c) throws Exception {
        MasterKey key=new MasterKey.Builder(c).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build();
        return (androidx.security.crypto.EncryptedSharedPreferences) EncryptedSharedPreferences.create(
            c,"apex_secure",key,EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
    }
    public static void save(Context c,String token) throws Exception { prefs(c).edit().putString("token",token).apply(); }
    public static String load(Context c) { try{return prefs(c).getString("token","");}catch(Exception e){return "";} }
}
