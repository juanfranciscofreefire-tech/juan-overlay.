package com.juan.overlay;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.os.*;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.text.Normalizer;
import java.util.*;

public class OverlayService extends Service {
    private static final String MODEL = "gemini-flash-lite-latest";
    private static final String SYSTEM =
        "Eres Juan, un pandillero de los Grove Street Families en San Andreas. "
        + "Eres leal a CJ y hablas en espanol con jerga callejera. "
        + "Responde siempre corto: una o dos frases, sin emojis ni asteriscos.";

    private WindowManager wm;
    private TextView bubble, reply;
    private LinearLayout panel;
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
        return nb.setContentTitle("Juan IA activo").setSmallIcon(android.R.drawable.ic_dialog_info).build();
    }

    private int overlayType() {
        return Build.VERSION.SDK_INT >= 26
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void buildOverlay() {
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("es", "MX"));
                try {
                    for (Voice v : tts.getVoices()) {
                        String n = v.getName().toLowerCase();
                        if (v.getLocale().getLanguage().equals("es") && n.contains("male") && !n.contains("female")) {
                            tts.setVoice(v);
                            break;
                        }
                    }
                } catch (Exception ignored) { }
                tts.setPitch(0.7f);
                tts.setSpeechRate(0.95f);
            }
        });

        bubble = new TextView(this);
        bubble.setText("JUAN");
        bubble.setTextColor(Color.BLACK);
        bubble.setBackgroundColor(Color.rgb(255, 140, 0));
        bubble.setPadding(30, 15, 30, 15);
        WindowManager.LayoutParams bp = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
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
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(), WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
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

    private String[] think(String raw) {
        String t = norm(raw);
        if (has(t, "qued", "espera", "aguanta"))
            return new String[]{pick("Va, aqui me quedo.", "Tranquilo, aqui espero."), "QUEDARSE"};
        if (has(t, "baj", "salte", "sal del", "sal de"))
            return new String[]{pick("Ya me bajo.", "Va, bajando."), "BAJAR"};
        if (has(t, "sube", "subir", "monta", "entra"))
            return new String[]{pick("Ya subo.", "Voy pa dentro."), "SUBIR"};
        if (has(t, "segu", "acompan", "vamos"))
            return new String[]{pick("Voy detras tuyo.", "Dale, te sigo."), "SEGUIR"};
        if (has(t, "proteg", "cuida", "atac", "defiend", "mata"))
            return new String[]{pick("Yo te cubro.", "Nadie te toca, hermano."), "PROTEGER"};
        if (has(t, "dinero", "plata", "billete", "pasta", "money"))
            return new String[]{pick("Voy a conseguir lo tuyo.", "Ahorita te traigo billete."), "TRAER_DINERO"};
        if (has(t, "auto", "carro", "coche", "vehiculo"))
            return new String[]{pick("Ahora te traigo uno.", "Voy por un carro."), "TRAER_AUTO"};
        if (has(t, "reclut", "unete"))
            return new String[]{"Para reclutarme usa el boton del juego, compa.", null};
        if (has(t, "hola", "onda", "que tal", "quien eres"))
            return new String[]{pick("Que onda CJ, soy Juan, de Grove Street.", "Ey, aqui estoy, dime."), null};
        if (has(t, "gracias"))
            return new String[]{pick("Pa eso estamos.", "Somos familia."), null};
        return new String[]{pick("No te entendi, hermano. Dime sigueme, protegeme, bajate o quedate.",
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

    private String callGemini(String key, String text) throws Exception {
        JSONArray contents = new JSONArray();
        for (int i = 0; i < history.length(); i++) {
            JSONObject h = history.getJSONObject(i);
            contents.put(new JSONObject()
                .put("role", h.getString("role").equals("assistant") ? "model" : "user")
                .put("parts", new JSONArray().put(new JSONObject().put("text", h.getString("content")))));
        }
        contents.put(new JSONObject().put("role", "user")
            .put("parts", new JSONArray().put(new JSONObject().put("text", text))));

        JSONObject body = new JSONObject();
        body.put("systemInstruction", new JSONObject().put("parts",
            new JSONArray().put(new JSONObject().put("text", SYSTEM))));
        body.put("contents", contents);
        body.put("generationConfig", new JSONObject().put("maxOutputTokens", 800));

        String url = "https://generativelanguage.googleapis.com/v1beta/models/" + MODEL + ":generateContent";
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        c.setRequestProperty("x-goog-api-key", key);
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
        if (code >= 400) {
            String e = sb.toString().replaceAll("\\s+", " ");
            throw new Exception("HTTP " + code + " " + (e.length() > 120 ? e.substring(0, 120) : e));
        }
        JSONArray parts = new JSONObject(sb.toString()).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) out.append(parts.getJSONObject(i).optString("text", ""));
        String res = out.toString().trim();
        if (res.isEmpty()) throw new Exception("respuesta vacia");
        return res;
    }

    private void sendMessage() {
        final String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        input.setText("");
        reply.setText("Tu: " + text + "\nJuan: ...");
        final String key = getSharedPreferences("juan", MODE_PRIVATE).getString("key", "").trim();
        new Thread(() -> {
            String[] r = think(text);
            String say = r[0];
            if (r[1] != null) {
                if (!sendCmd(r[1])) say = say + " (el mod todavia no esta conectado)";
            } else if (!key.isEmpty()) {
                try {
                    String ai = callGemini(key, text);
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
