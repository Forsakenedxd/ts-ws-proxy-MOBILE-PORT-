package app.tgws.proxy;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

public class MainActivity extends Activity {

    static final String CONFIG_FILE = "config.json";
    static final String STATE_FILE = "state.json";

    EditText etPort, etDomain;
    TextView tvSecret, tvStatus, tvLink, tvStatusDot;
    Switch swCfproxy, swH2, swBoot, swVerbose;
    Button btnToggle, btnConnect, btnCopy, btnRegen, btnSave;

    String secret;
    final Handler handler = new Handler(Looper.getMainLooper());
    final Runnable pollTask = new Runnable() {
        @Override public void run() { refreshStatus(); handler.postDelayed(this, 2000); }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        etPort = findViewById(R.id.etPort);
        etDomain = findViewById(R.id.etDomain);
        tvSecret = findViewById(R.id.tvSecret);
        tvStatus = findViewById(R.id.tvStatus);
        tvStatusDot = findViewById(R.id.tvStatusDot);
        tvLink = findViewById(R.id.tvLink);
        swCfproxy = findViewById(R.id.swCfproxy);
        swH2 = findViewById(R.id.swH2);
        swBoot = findViewById(R.id.swBoot);
        swVerbose = findViewById(R.id.swVerbose);
        btnToggle = findViewById(R.id.btnToggle);
        btnConnect = findViewById(R.id.btnConnect);
        btnCopy = findViewById(R.id.btnCopy);
        btnRegen = findViewById(R.id.btnRegen);
        btnSave = findViewById(R.id.btnSave);

        loadConfigIntoUi();

        btnToggle.setOnClickListener(v -> {
            if (proxyAlive()) {
                stopService(new Intent(this, ProxyService.class));
                toast("Stopping...");
            } else {
                saveConfigFromUi();
                requestNotifPermThenStart();
            }
        });
        btnConnect.setOnClickListener(v -> {
            saveConfigFromUi();
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(buildLink())));
            } catch (Exception e) {
                toast("Telegram not found on this device");
            }
        });
        btnCopy.setOnClickListener(v -> {
            saveConfigFromUi();
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(new ClipData("link", new String[]{"text/plain"},
                    new ClipData.Item(buildLink())));
            toast("Link copied");
        });
        btnRegen.setOnClickListener(v -> {
            secret = randomSecret();
            tvSecret.setText(secret);
            saveConfigFromUi();
            toast("New secret generated. Restart the proxy and re-add it in Telegram.");
        });
        btnSave.setOnClickListener(v -> {
            saveConfigFromUi();
            toast("Saved");
        });

        handler.post(pollTask);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(pollTask);
        super.onDestroy();
    }

    void requestNotifPermThenStart() {
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        Intent i = new Intent(this, ProxyService.class);
        startForegroundService(i);
        toast("Starting...");
    }

    void loadConfigIntoUi() {
        JSONObject cfg = readJson(configFile());
        int port = cfg.optInt("port", 1443);
        secret = cfg.optString("secret", null);
        if (TextUtils.isEmpty(secret) || secret.length() != 32) secret = randomSecret();
        etPort.setText(String.valueOf(port));
        tvSecret.setText(secret);
        etDomain.setText(cfg.optString("fake_tls_domain", ""));
        swCfproxy.setChecked(cfg.optBoolean("cfproxy", true));
        swH2.setChecked(cfg.optBoolean("h2", true));
        swBoot.setChecked(cfg.optBoolean("start_on_boot", false));
        swVerbose.setChecked(cfg.optBoolean("verbose", false));
        tvLink.setText(buildLink());
    }

    void saveConfigFromUi() {
        int port;
        try { port = Integer.parseInt(etPort.getText().toString().trim()); }
        catch (Exception e) { port = 1443; }
        if (port < 1 || port > 65535) port = 1443;
        try {
            JSONObject cfg = new JSONObject();
            cfg.put("port", port);
            cfg.put("secret", secret);
            cfg.put("fake_tls_domain", etDomain.getText().toString().trim());
            cfg.put("cfproxy", swCfproxy.isChecked());
            cfg.put("h2", swH2.isChecked());
            cfg.put("start_on_boot", swBoot.isChecked());
            cfg.put("verbose", swVerbose.isChecked());
            writeJson(configFile(), cfg);
            tvLink.setText(buildLink());
        } catch (Exception ignored) { }
    }

    String buildLink() {
        int port;
        try { port = Integer.parseInt(etPort.getText().toString().trim()); }
        catch (Exception e) { port = 1443; }
        if (port < 1 || port > 65535) port = 1443;
        return "tg://proxy?server=127.0.0.1&port=" + port + "&secret=dd" + secret;
    }

    boolean proxyAlive() {
        JSONObject st = readJson(stateFile());
        long ts = st.optLong("ts", 0);
        return ts > 0 && (System.currentTimeMillis() - ts) < 8000;
    }

    void refreshStatus() {
        boolean alive = proxyAlive();
        if (alive) {
            int port;
            try { port = Integer.parseInt(etPort.getText().toString().trim()); }
            catch (Exception e) { port = 1443; }
            tvStatusDot.setTextColor(0xFF4CAF50);
            tvStatus.setText("Running on 127.0.0.1:" + port);
            btnToggle.setText("Stop proxy");
        } else {
            tvStatusDot.setTextColor(0xFF9E9E9E);
            tvStatus.setText("Stopped");
            btnToggle.setText("Start proxy");
        }
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    File configFile() { return new File(getFilesDir(), CONFIG_FILE); }
    File stateFile() { return new File(getFilesDir(), STATE_FILE); }

    static String randomSecret() {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        StringBuilder sb = new StringBuilder(32);
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    static JSONObject readJson(File f) {
        try {
            InputStream is = new FileInputStream(f);
            byte[] buf = new byte[(int) f.length()];
            int n = is.read(buf); is.close();
            return new JSONObject(new String(buf, 0, n, StandardCharsets.UTF_8));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static void writeJson(File f, JSONObject o) {
        try {
            OutputStream os = new FileOutputStream(f);
            os.write(o.toString().getBytes(StandardCharsets.UTF_8));
            os.close();
        } catch (Exception ignored) { }
    }
}
