package com.example.radar;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/** A simple internet speed test: download and upload throughput, plus latency. */
public class SpeedTestActivity extends Activity {

    private static final int BG = Color.parseColor("#021410");
    private static final int MINT = Color.parseColor("#9FE1CB");
    private static final int AMBER = Color.rgb(250, 199, 117);

    private static final String DOWN_URL = "https://speed.cloudflare.com/__down?bytes=20000000";
    private static final String UP_URL = "https://speed.cloudflare.com/__up";
    private static final String PING_URL = "https://speed.cloudflare.com/__down?bytes=1";
    private static final int UPLOAD_BYTES = 5_000_000;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView bigNum, unit, phase, pingView;
    private Button startBtn;
    private volatile boolean running;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(20), dp(30), dp(20), dp(20));

        TextView title = new TextView(this);
        title.setText("Internet speed test");
        title.setTextColor(MINT);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setTextSize(20);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        phase = new TextView(this);
        phase.setText("Tap start to measure your connection");
        phase.setTextColor(MINT);
        phase.setTypeface(Typeface.MONOSPACE);
        phase.setTextSize(14);
        phase.setGravity(Gravity.CENTER);
        phase.setPadding(0, dp(40), 0, dp(20));
        root.addView(phase);

        bigNum = new TextView(this);
        bigNum.setText("—");
        bigNum.setTextColor(AMBER);
        bigNum.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        bigNum.setTextSize(64);
        bigNum.setGravity(Gravity.CENTER);
        root.addView(bigNum);

        unit = new TextView(this);
        unit.setText("Mbps");
        unit.setTextColor(MINT);
        unit.setTypeface(Typeface.MONOSPACE);
        unit.setTextSize(16);
        unit.setGravity(Gravity.CENTER);
        root.addView(unit);

        pingView = new TextView(this);
        pingView.setTextColor(MINT);
        pingView.setTypeface(Typeface.MONOSPACE);
        pingView.setTextSize(15);
        pingView.setGravity(Gravity.CENTER);
        pingView.setPadding(0, dp(30), 0, 0);
        root.addView(pingView);

        startBtn = new Button(this);
        startBtn.setText("Start test");
        startBtn.setAllCaps(false);
        startBtn.setTextSize(16);
        startBtn.setTypeface(Typeface.MONOSPACE);
        startBtn.setTextColor(MINT);
        startBtn.setBackgroundColor(Color.parseColor("#0A3A2E"));
        startBtn.setOnClickListener(v -> {
            if (!running) new Thread(this::runTest).start();
        });
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        bl.topMargin = dp(40);
        root.addView(startBtn, bl);

        setContentView(root);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        running = false;
    }

    private void runTest() {
        running = true;
        ui.post(() -> {
            startBtn.setText("Testing…");
            bigNum.setText("…");
            pingView.setText("");
        });

        try {
            long ping = measurePing();
            ui.post(() -> pingView.setText("Ping: " + ping + " ms"));

            setPhase("Testing download…");
            double down = measureDownload();
            ui.post(() -> {
                bigNum.setText(fmt(down));
                unit.setText("Mbps  ↓ download");
            });

            setPhase("Testing upload…");
            double up = measureUpload();
            ui.post(() -> {
                phase.setText("Done");
                pingView.setText(String.format(Locale.US,
                        "Ping %d ms   ·   ↓ %s Mbps   ·   ↑ %s Mbps",
                        ping, fmt(down), fmt(up)));
            });
        } catch (Exception e) {
            setPhase("Test failed — check your internet and try again");
        } finally {
            running = false;
            ui.post(() -> startBtn.setText("Test again"));
        }
    }

    private long measurePing() {
        long best = Long.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            try {
                long t0 = System.nanoTime();
                HttpURLConnection c = (HttpURLConnection) new URL(PING_URL).openConnection();
                c.setConnectTimeout(5000);
                c.setReadTimeout(5000);
                c.getInputStream().close();
                long ms = (System.nanoTime() - t0) / 1_000_000;
                best = Math.min(best, ms);
                c.disconnect();
            } catch (Exception ignored) {
            }
        }
        return best == Long.MAX_VALUE ? -1 : best;
    }

    private double measureDownload() throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(DOWN_URL).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(20000);
        InputStream in = c.getInputStream();
        byte[] buf = new byte[32768];
        long total = 0;
        long t0 = System.nanoTime();
        int n;
        while (running && (n = in.read(buf)) != -1) {
            total += n;
            final double mbps = mbps(total, System.nanoTime() - t0);
            ui.post(() -> bigNum.setText(fmt(mbps)));
        }
        double result = mbps(total, System.nanoTime() - t0);
        in.close();
        c.disconnect();
        return result;
    }

    private double measureUpload() throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(UP_URL).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(20000);
        c.setDoOutput(true);
        c.setRequestMethod("POST");
        c.setFixedLengthStreamingMode(UPLOAD_BYTES);
        byte[] chunk = new byte[32768];
        long sent = 0;
        long t0 = System.nanoTime();
        java.io.OutputStream out = c.getOutputStream();
        while (running && sent < UPLOAD_BYTES) {
            int toWrite = (int) Math.min(chunk.length, UPLOAD_BYTES - sent);
            out.write(chunk, 0, toWrite);
            sent += toWrite;
            final double mbps = mbps(sent, System.nanoTime() - t0);
            ui.post(() -> bigNum.setText(fmt(mbps)));
        }
        out.flush();
        out.close();
        double result = mbps(sent, System.nanoTime() - t0);
        try {
            c.getInputStream().close();
        } catch (Exception ignored) {
        }
        c.disconnect();
        return result;
    }

    private static double mbps(long bytes, long nanos) {
        if (nanos <= 0) return 0;
        return (bytes * 8.0) / (nanos / 1e9) / 1_000_000.0;
    }

    private static String fmt(double mbps) {
        return String.format(Locale.US, mbps >= 100 ? "%.0f" : "%.1f", mbps);
    }

    private void setPhase(String s) {
        ui.post(() -> phase.setText(s));
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
