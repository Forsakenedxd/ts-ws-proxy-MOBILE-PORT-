package app.tgws.proxy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.os.Process;

import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;

/**
 * Runs the tg-ws-proxy Python core in a dedicated ":proxy" process.
 * Stopping the service kills that process, which cleanly stops Python.
 */
public class ProxyService extends Service {

    static final String CHANNEL_ID = "tgws_proxy";
    volatile boolean alive = false;
    Thread heartbeat;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        JSONObject cfg = MainActivity.readJson(
                new File(getFilesDir(), MainActivity.CONFIG_FILE));

        startForeground(1, buildNotification(cfg.optInt("port", 1443)));

        final ArrayList<String> args = new ArrayList<>();
        args.add("--host"); args.add("127.0.0.1");
        args.add("--port"); args.add(String.valueOf(cfg.optInt("port", 1443)));
        args.add("--secret"); args.add(cfg.optString("secret", ""));
        if (!cfg.optBoolean("cfproxy", true)) args.add("--no-cfproxy");
        if (!cfg.optBoolean("h2", true)) args.add("--no-h2");
        if (cfg.optBoolean("verbose", false)) args.add("-v");
        String d = cfg.optString("fake_tls_domain", "");
        if (!d.isEmpty()) { args.add("--fake-tls-domain"); args.add(d); }

        alive = true;
        startPythonThread(args);
        startHeartbeat();
        return START_STICKY;
    }

    void startPythonThread(final ArrayList<String> args) {
        final String workdir = getFilesDir().getAbsolutePath();
        Thread t = new Thread(() -> {
            try {
                if (!Python.isStarted()) {
                    Python.start(new AndroidPlatform(getApplicationContext()));
                }
                Python py = Python.getInstance();
                py.getModule("launcher").callAttr("run", args.toArray(new String[0]), workdir);
                // main() returned (shouldn't normally happen)
            } catch (Throwable e) {
                writeErrorState(String.valueOf(e));
            } finally {
                alive = false;
            }
        }, "tgws-python");
        t.setPriority(Thread.MAX_PRIORITY);
        t.start();
    }

    void startHeartbeat() {
        if (heartbeat != null && heartbeat.isAlive()) return;
        heartbeat = new Thread(() -> {
            while (alive) {
                try {
                    JSONObject st = new JSONObject();
                    st.put("ts", System.currentTimeMillis());
                    MainActivity.writeJson(
                            new File(getFilesDir(), MainActivity.STATE_FILE), st);
                } catch (Exception ignored) { }
                try { Thread.sleep(3000); } catch (Exception e) { return; }
            }
        }, "tgws-heartbeat");
        heartbeat.start();
    }

    void writeErrorState(String msg) {
        try {
            JSONObject st = new JSONObject();
            st.put("ts", 0L);
            st.put("error", msg);
            MainActivity.writeJson(new File(getFilesDir(), MainActivity.STATE_FILE), st);
        } catch (Exception ignored) { }
    }

    Notification buildNotification(int port) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "tg-ws-proxy", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Keeps the Telegram proxy running");
            nm.createNotificationChannel(ch);
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        b.setContentTitle("TG WS Proxy")
                .setContentText("Proxy running on 127.0.0.1:" + port)
                .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
                .setOngoing(true);
        Intent i = new Intent(this, MainActivity.class);
        android.app.PendingIntent pi = android.app.PendingIntent.getActivity(
                this, 0, i,
                android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT);
        b.setContentIntent(pi);
        return b.build();
    }

    @Override
    public void onDestroy() {
        // Kill the whole :proxy process — this is the reliable way to stop
        // the Python event loop; the main app process is unaffected.
        Process.killProcess(Process.myPid());
    }
}
