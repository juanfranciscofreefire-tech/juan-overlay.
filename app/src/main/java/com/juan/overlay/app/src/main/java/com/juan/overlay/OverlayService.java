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
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Random;

public class OverlayService extends Service {
    private static final String MODEL = "gpt-4o-mini";
    private static final String SYSTEM =
        "Eres Juan, un pandillero de los Grove Street Families en San Andreas. "
        + "Eres leal a CJ y hablas en espanol con jerga callejera. "
        + "Responde siempre corto: una o dos frases, sin emojis ni asteriscos.";

    private WindowManager wm;
    private TextView bubble;
    private LinearLayout panel;
    private TextView reply;
    private EditText input;
    private WindowManager.LayoutParams panelParams;
    private boolean panelOpen = false;
    private TextToSpeech tts;
    private final Random rnd = new Random();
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

    private String pick(String... o) { return o[rnd.nextInt(o.length)]; }

    private String norm(String s) {
        String n = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return n.replaceAll("\\p{M}", "");
    }

    private boolean has(String t, String... words) {
        for (String w : words) if (t.contains(w)) return true;
        return false;
    }

    // Devuelve {frase, orden}. orden puede ser null.
    private String[] think(String raw) {
        String t = norm(raw);
        if (has(t, "qued", "espera", "aguanta")) {
            return new String[]{pick("Va, aqui me quedo.", "Tranquilo, aqui espero."), "QUEDARSE"};
        }
        if (has(t, "reclut", "unete", "ven conmigo", "se mi amigo")) {
            return new String[]{pick("Va, estoy contigo.", "Eso, soy tu compa."), "RECLUTAR"};
        }
        if (has(t, "segu", "acompan", "vamos")) {
            return new String[]{pick("Voy detras tuyo.", "Dale, te sigo."), "SEGUIR"};
        }
        if (has(t, "proteg", "cuida", "atac", "defiend", "mata")) {
            return new String[]{pick("Yo te cubro.", "Nadie te toca, hermano."), "PROTEGER"};
        }
        if (has(t, "auto", "carro", "coche", "vehiculo")) {
            return new String[]{pick("Ahora te traigo uno.", "Voy por un carro."), "TRAER_AUTO"};
        }
        if (has(t, "dinero", "plata", "billete", "pasta", "money")) {
            return new String[]{pick("Voy a conseguir lo tuyo.", "Ahorita te traigo billete."), "TRAER_DINERO"};
        }
        if (has(t, "sube", "monta", "entra")) {
            return new String[]{pick("Ya subo.", "Voy pa dentro."), "SUBIR"};
        }
        if (has(t, "hola", "onda", "que tal", "quien eres")) {
            return new String[]{pick("Que onda CJ, soy Juan, de Grove Street.", "Ey, aqui estoy, dime."), null};
        }
        if (has(t, "gracias")) {
            return new String[]{pick("Pa eso estamos.", "Somos familia."), null};
        }
        return new String[]{pick("No te entendi, hermano. Dime sigueme, protegeme, trae un auto o trae dinero.",
                                  "Repitemelo, compa."), null};
    }

    private boolean sendCmd(String cmd) {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress("127.0.0.1", 47800), 700);
            s.getOutputStream().write((cmd + "\n").getBytes("UTF-8"));
            s.getOutputStream().flush();
            s.close();
            return true;
        } catch (Exception e) {
            try { s.close(); } catch (Exception ignored) { }
            return false;
        }
    }

    private String callOpenAI(String key, String text) throws Exception {
        JSONArray msgs = new JSONArray();
        msgs.put(new JSONObject().put("role", "system").put("content", SYSTEM));
        for (int i = 0; i < history.length(); i++) msgs.put(history.getJSONObject(i));
        msgs.put(new JSONObject().put("role", "user").put("content", text));

        JSONObject body = new JSONObject();
        body.put("model", MODEL);
        body.put("messages", msgs);
        body.put("max_completion_tokens", 200);

        HttpURLConnection c = (HttpURLConnection) new URL("https://api.openai.com/v1/chat/completions").openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(8000);
        c.setReadTimeout(15000);
        c.setRequestProperty("Authorization", "Bearer " + key);
        c.setRequestProperty("Content-Type", "application/json");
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
        if (code >= 400) throw new Exception("HTTP " + code);
        JSONObject j = new JSONObject(sb.toString());
        return j.getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").getString("content").trim();
    }

    private void sendMessage() {
        final String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        input.setText("");
        reply.setText("Tu: " + text + "\nJuan: ...");
        final String key = getSharedPreferences("juan", MODE_PRIVATE).getString("key", "");
        new Thread(() -> {
            String[] r = think(text);
            String say = r[0];
            if (r[1] != null) {
                if (!sendCmd(r[1])) say = say + " (el mod todavia no esta conectado)";
            } else if (!key.isEmpty()) {
                try {
                    String ai = callOpenAI(key, text);
                    say = ai;
                    synchronized (history) {
                        history.put(new JSONObject().put("role", "user").put("content", text));
                        history.put(new JSONObject().put("role", "assistant").put("content", ai));
                        while (history.length() > 8) { history.remove(0); history.remove(0); }
                    }
                } catch (Exception e) {
                    say = say + " (sin conexion con la IA: " + e.getMessage() + ")";
                }
            }
            final String out = say;
            ui.post(() -> {
                reply.setText("Tu: " + text + "\nJuan: " + out);
                if (tts != null) tts.speak(out, TextToSpeech.QUEUE_FLUSH, null, "juan");
            });
        }).start();
    }

    @Override
    public void onDestroy() {
        try { if (panelOpen) wm.removeView(panel); } catch (Exception ignored) { }
        try { if (bubble != null) wm.removeView(bubble); } catch (Exception ignored) { }
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
}
