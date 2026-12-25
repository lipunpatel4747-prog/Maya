package com.voice.ai;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.speech.*;
import android.speech.tts.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;

public class MainActivity extends Activity implements RecognitionListener {
    static final String URL_AI = "https://generativelanguage.googleapis.com/v1beta/models/";
    TextView status;
    SpeechRecognizer ear;
    TextToSpeech mouth;
    JSONArray history = new JSONArray();
    boolean ready, busy, visible;
    int quiet, asked;
    boolean hearing;
    String lastError;
    final Handler timer = new Handler(Looper.getMainLooper());
    final Runnable again = this::listen;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        status = new TextView(this);
        status.setTextSize(20);
        status.setTextColor(0xFF9B4A7A);
        status.setGravity(Gravity.CENTER);
        status.setPadding(30, 30, 30, 120);
        FrameLayout screen = new FrameLayout(this);
        screen.addView(new SphereView(this, () -> {}, this::askKey));
        screen.addView(status, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        setContentView(screen);

        ear = SpeechRecognizer.createSpeechRecognizer(this);
        ear.setRecognitionListener(this);
        mouth = new TextToSpeech(this, s -> {
            if (s != TextToSpeech.SUCCESS) { status.setText("Voice engine nahi mila"); return; }
            mouth.setLanguage(new Locale("hi", "IN"));
            mouth.setPitch(1.15f);
            mouth.setSpeechRate(0.85f);
            mouth.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                public void onStart(String id) {}
                public void onDone(String id) { done(); }
                public void onError(String id) { done(); }
            });
            ready = true;
            listen();
        });
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        if (key().isEmpty()) askKey();
    }

    String key() { return getPreferences(0).getString("key", ""); }

    void askKey() {
        EditText input = new EditText(this);
        new AlertDialog.Builder(this).setTitle("Gemini API key paste karo").setView(input)
            .setPositiveButton("Save", (d, w) -> {
                getPreferences(0).edit().putString("key", input.getText().toString().trim()).apply();
                listen();
            }).show();
    }

    void done() { runOnUiThread(() -> { busy = false; listen(); }); }

    void listen() {
        if (!ready || busy || hearing || !visible || key().isEmpty()) return;
        hearing = true;
        status.setText(lastError == null ? "Sun rahi hoon..." : "Sun rahi hoon... (" + lastError + ")");
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN");
        ear.startListening(i);
    }

    public void onResults(Bundle r) {
        hearing = false;
        ArrayList<String> words = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (words == null || words.isEmpty()) { listen(); return; }
        quiet = asked = 0;
        think(words.get(0));
    }

    void think(String said) {
        busy = true;
        status.setText("Soch rahi hoon...");
        new Thread(() -> {
            String answer, problem = null;
            try { answer = askAI(said); }
            catch (Exception e) { problem = e.getMessage(); answer = "Maaf karna babu, jawab nahi mil paya. " + (problem != null && problem.startsWith("Error code") ? problem : "Internet check karo."); }
            String a = answer, err = problem;
            runOnUiThread(() -> {
                if (!visible) { busy = false; return; }
                lastError = err;
                status.setText(err == null ? "Bol rahi hoon..." : err);
                mouth.speak(a, TextToSpeech.QUEUE_FLUSH, null, "a");
            });
        }).start();
    }

    static JSONObject part(String text) throws JSONException {
        return new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", text)));
    }

    String askAI(String said) throws Exception {
        history.put(part(said).put("role", "user"));
        while (history.length() > 11) { history.remove(0); history.remove(0); }
        JSONObject body = new JSONObject()
            .put("system_instruction", part("Tumhara naam Maya hai. Tum user ki AI girlfriend ho. Use pyar se babu ya baby bulao, caring aur masti bhare andaaz mein Hinglish jaisi aasaan Hindi Devanagari mein baat karo. Baatcheet saaf-suthri rakho. 2-3 chhote vakya, bina emoji ya markdown. Agar message bracket mein bole ki user chup hai, to pyar se haal poochho ya koi nayi kaam ki cheez sikhao. Use dosto ya parivaar se door mat karo aur jaane par rokna mat."))
            .put("contents", history);
        String[] models = {"gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-3.8-flash"};
        HttpURLConnection c = null;
        try {
            int code = 0;
            for (int n = 0; n < models.length; n++) {
                c = (HttpURLConnection) new URL(URL_AI + models[n] + ":generateContent").openConnection();
                c.setConnectTimeout(15000);
                c.setReadTimeout(30000);
                c.setRequestProperty("Content-Type", "application/json");
                c.setRequestProperty("x-goog-api-key", key());
                c.setDoOutput(true);
                try (OutputStream o = c.getOutputStream()) { o.write(body.toString().getBytes("UTF-8")); }
                code = c.getResponseCode();
                if (code != 404 && code != 500 && code != 503 && code != 429) break;
                Thread.sleep(500);
            }
            if (code != 200) throw new Exception("Error code " + code);
            String res;
            try (Scanner s = new Scanner(c.getInputStream(), "UTF-8")) { res = s.useDelimiter("\\A").next(); }
            JSONArray parts = new JSONObject(res).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts");
            String text = "";
            for (int i = 0; i < parts.length(); i++) text += parts.getJSONObject(i).optString("text");
            history.put(part(text).put("role", "model"));
            return text;
        } catch (Exception e) {
            history.remove(history.length() - 1);
            throw e;
        }
    }

    public void onError(int error) {
        hearing = false;
        boolean silent = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
        if (silent && ++quiet >= 2 && asked < 5) {
            quiet = 0;
            asked++;
            think("(user chup hai)");
            return;
        }
        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) status.setText("Mic ki permission do");
        if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) ear.cancel();
        timer.removeCallbacks(again);
        timer.postDelayed(again, silent ? 500 : 2000);
    }

    @Override protected void onResume() { super.onResume(); visible = true; listen(); }
    @Override protected void onPause() { super.onPause(); visible = false; busy = false; hearing = false; timer.removeCallbacks(again); ear.cancel(); if (mouth != null) mouth.stop(); }
    @Override protected void onDestroy() { ear.destroy(); mouth.shutdown(); super.onDestroy(); }

    public void onReadyForSpeech(Bundle p) {}
    public void onBeginningOfSpeech() {}
    public void onRmsChanged(float v) {}
    public void onBufferReceived(byte[] d) {}
    public void onEndOfSpeech() {}
    public void onPartialResults(Bundle p) {}
    public void onEvent(int t, Bundle p) {}
}
