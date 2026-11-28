package com.juan.overlay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

public class OverlayService extends Service {
    private static final String SYSTEM =
        "Eres Juan, un pandillero de los Grove Street Families en San Andreas. "
        + "Eres leal a CJ y hablas en espanol con jerga callejera. "
        + "Responde siempre corto: una o dos frases, sin emojis ni asteriscos.";
    private static final String MODEL = "gemini-flash-latest";

    private WindowManager wm;
    private TextView bubble;
    private LinearLayout panel;
    private TextView reply;
    private EditText input;
    private WindowManager.LayoutParams panelParams;
    private boolean panelOpen = false;
    private TextToSpeech tts;
    private final JSONArray history = new JSONArray();
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(1, buildNotification());
        if (bubble == null) buildOverlay();
        return START_STICKY;
    }

    private Notification buildNotification() {
        Notification.Builder nb;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel("juan", "Juan IA", NotificationManager.IMPORTANCE_LOW);
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).createNotificationChannel(ch);
            nb = new Notification.Builder(this, "juan");
        } else {
            nb = new Notification.Builder(this);
        }
        return nb.setContentTitle("Juan IA activo")
                 .setSmallIcon(android.R.drawable.ic_dialog_info)
                 .build();
    }

    private int overlayType() {
        return Build.VERSION.SDK_INT >= 26
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void buildOverlay() {
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) tts.setLanguage(new Locale("es", "MX"));
        });

        bubble = new TextView(this);
        bubble.setText("JUAN");
        bubble.setTextColor(Color.BLACK);
        bubble.setBackgroundColor(Color.rgb(255, 140, 0));
        bubble.setPadding(30, 15, 30, 15);
        WindowManager.LayoutParams bp = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            android.graphics.PixelFormat.TRANSLUCENT);
        bp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        bp.y = 40;
        bubble.setOnClickListener(v -> togglePanel());
        wm.addView(bubble, bp);

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Color.argb(230, 20, 20, 20));
        panel.setPadding(20, 20, 20, 20);

        reply = new TextView(this);
        reply.setTextColor(Color.WHITE);
        reply.setTextSize(16);
        reply.setText("Juan: Que onda CJ, dime.");
        panel.addView(reply);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        input = new EditText(this);
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.GRAY);
        input.setHint("Escribe a Juan...");
        row.addView(input, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button send = new Button(this);
        send.setText("Enviar");
        send.setOnClickListener(v -> sendMessage());
        row.addView(send);
        panel.addView(row);

        panelParams = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            android.graphics.PixelFormat.TRANSLUCENT);
        panelParams.gravity = Gravity.TOP;
        panelParams.y = 150;
        panelParams.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN;
    }

    private void togglePanel() {
        if (panelOpen) {
            wm.removeView(panel);
            panelOpen = false;
        } else {
            wm.addView(panel, panelParams);
            panelOpen = true;
            input.requestFocus();
        }
    }

    private void sendMessage() {
        final String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        input.setText("");
        reply.setText("Tu: " + text + "\nJuan: ...");
        try {
            JSONObject m = new JSONObject();
            m.put("role", "user");
            m.put("content", text);
            history.put(m);
            while (history.length() > 10) { history.remove(0); history.remove(0); }
        } catch (Exception e) { return; }

        final String key = getSharedPreferences("juan", MODE_PRIVATE).getString("key", "");
        final String snapshot = history.toString();
        new Thread(() -> {
            String out;
            boolean ok = true;
            try {
                out = callApi(key, snapshot);
            } catch (Exception e) {
                ok = false;
                String msg = String.valueOf(e.getMessage());
                out = "Error: " + (msg.length() > 200 ? msg.substring(0, 200) : msg);
            }
            final String finalOut = out;
            final boolean finalOk = ok;
            ui.post(() -> {
                reply.setText("Tu: " + text + "\nJuan: " + finalOut);
                if (finalOk) {
                    try {
                        JSONObject a = new JSONObject();
                        a.put("role", "assistant");
                        a.put("content", finalOut);
                        history.put(a);
                    } catch (Exception ignored) { }
                    if (tts != null) tts.speak(finalOut, TextToSpeech.QUEUE_FLUSH, null, "juan");
                } else {
                    history.remove(history.length() - 1);
                }
            });
        }).start();
    }

    private String callApi(String key, String messagesJson) throws Exception {
        JSONArray src = new JSONArray(messagesJson);
        JSONArray contents = new JSONArray();
        for (int i = 0; i < src.length(); i++) {
            JSONObject s = src.getJSONObject(i);
            JSONObject c = new JSONObject();
            c.put("role", s.getString("role").equals("assistant") ? "model" : "user");
            c.put("parts", new JSONArray().put(new JSONObject().put("text", s.getString("content"))));
            contents.put(c);
        }
        JSONObject body = new JSONObject();
        body.put("systemInstruction", new JSONObject().put("parts",
            new JSONArray().put(new JSONObject().put("text", SYSTEM))));
        body.put("contents", contents);
        body.put("generationConfig", new JSONObject()
            .put("maxOutputTokens", 300)
            .put("thinkingConfig", new JSONObject().put("thinkingBudget", 0)));

        String url = "https://generativelanguage.googleapis.com/v1beta/models/" + MODEL + ":generateContent";
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("x-goog-api-key", key);
        c.setRequestProperty("content-type", "application/json");
        c.setDoOutput(true);
        OutputStream os = c.getOutputStream();
        os.write(body.toString().getBytes("UTF-8"));
        os.close();

        int code = c.getResponseCode();
        InputStream is = code < 400 ? c.getInputStream() : c.getErrorStream();
        BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        if (code >= 400) throw new Exception(code + " " + sb);
        JSONObject j = new JSONObject(sb.toString());
        return j.getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts")
                .getJSONObject(0).getString("text").trim();
    }

    @Override
    public void onDestroy() {
        try { if (panelOpen) wm.removeView(panel); } catch (Exception ignored) { }
        try { if (bubble != null) wm.removeView(bubble); } catch (Exception ignored) { }
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
}
