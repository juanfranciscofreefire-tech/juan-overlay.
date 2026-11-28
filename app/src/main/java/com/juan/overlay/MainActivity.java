package com.juan.overlay;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        final SharedPreferences sp = getSharedPreferences("juan", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(40, 100, 40, 40);

        TextView t = new TextView(this);
        t.setText("Juan IA\n\n1) Pega tu API key\n2) Da el permiso de superposicion\n3) Toca Iniciar y abre el juego");
        t.setTextSize(18);
        root.addView(t);

        final EditText key = new EditText(this);
        key.setHint("API key");
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setText(sp.getString("key", ""));
        root.addView(key);

        Button perm = new Button(this);
        perm.setText("Dar permiso de superposicion");
        perm.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            }
        });
        root.addView(perm);

        Button start = new Button(this);
        start.setText("Iniciar Juan");
        start.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                sp.edit().putString("key", key.getText().toString().trim()).apply();
                if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(MainActivity.this)) {
                    Toast.makeText(MainActivity.this, "Falta el permiso de superposicion", Toast.LENGTH_LONG).show();
                    return;
                }
                Intent i = new Intent(MainActivity.this, OverlayService.class);
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
                else startService(i);
                Toast.makeText(MainActivity.this, "Listo. Abre GTA SA", Toast.LENGTH_LONG).show();
            }
        });
        root.addView(start);

        setContentView(root);

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
    }
}
