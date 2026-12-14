package app.tgws.proxy;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import org.json.JSONObject;

import java.io.File;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        JSONObject cfg = MainActivity.readJson(
                new File(context.getFilesDir(), MainActivity.CONFIG_FILE));
        if (cfg.optBoolean("start_on_boot", false)) {
            Intent i = new Intent(context, ProxyService.class);
            context.startForegroundService(i);
        }
    }
}
