package br.com.edson.wifilimit.ui;

import android.app.Activity;
import android.os.Bundle;
import android.os.Process;
import android.widget.TextView;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Separate instrumentation-APK UID, not the WiFi Limit application.
 * The only destination is the disposable emulator's host loopback fixture.
 */
public final class LoopbackProbeActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        TextView status = new TextView(this);
        status.setText("PROBE_WAIT");
        status.setTextSize(22f);
        setContentView(status);
        new Thread(() -> {
            boolean ok = false;
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL("http://10.0.2.2:8765/probe.txt").openConnection();
                connection.setConnectTimeout(3500);
                connection.setReadTimeout(3500);
                connection.setUseCaches(false);
                connection.setInstanceFollowRedirects(false);
                ok = connection.getResponseCode() == 200;
            } catch (Exception ignored) {
                // Only the binary test outcome is shown; never log traffic.
            } finally {
                if (connection != null) connection.disconnect();
            }
            final String result = (ok ? "PROBE_OK" : "PROBE_FAILED") + ":" + Process.myUid();
            runOnUiThread(() -> status.setText(result));
        }).start();
    }
}
