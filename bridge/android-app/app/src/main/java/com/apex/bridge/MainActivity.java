package com.apex.bridge;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private Button toggle;
    private TextView status;
    private boolean active;
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(28,28,28,28);
        status = new TextView(this);
        status.setText("APEX BRIDGE\nKapalı");
        status.setTextSize(20);
        status.setGravity(Gravity.CENTER);
        toggle = new Button(this);
        toggle.setText("AKTİF ET");
        toggle.setTextSize(18);
        root.addView(status, new LinearLayout.LayoutParams(-1,0,1));
        root.addView(toggle, new LinearLayout.LayoutParams(-1,64));
        setContentView(root);
        toggle.setOnClickListener(v -> {
            if (!active) {
                if (BuildConfig.GITHUB_CLIENT_ID.startsWith("REPLACE_")) {
                    new AlertDialog.Builder(this).setTitle("İlk kurulum gerekli")
                      .setMessage("GitHub OAuth uygulaması için Client ID henüz ayarlanmamış. Bu değer ayarlanmadan güvenli giriş yapılamaz.")
                      .setPositiveButton("Tamam", null).show();
                    return;
                }
                startActivity(new Intent(this, AuthActivity.class));
            } else {
                stopService(new Intent(this, BridgeService.class));
                active = false; render();
            }
        });
    }
    @Override protected void onResume() { super.onResume(); active = getSharedPreferences("secure",MODE_PRIVATE).getBoolean("active",false); render(); }
    public void setActive(boolean value) { active = value; runOnUiThread(this::render); }
    private void render() {
        toggle.setText(active ? "DEVRE DIŞI BIRAK" : "AKTİF ET");
        status.setText("APEX BRIDGE\n" + (active ? "Aktif — PS4 köprüsü çalışıyor" : "Kapalı"));
    }
}
