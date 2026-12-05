package com.example.radar;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.location.LocationManager;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {

    private static final int REQ_PERMS = 42;
    private static final long SCAN_INTERVAL_MS = 10000;

    private RadarView radar;
    private WifiManager wifi;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean receiverRegistered = false;

    private final BroadcastReceiver scanReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            publishResults();
        }
    };

    private final Runnable scanLoop = new Runnable() {
        @Override
        public void run() {
            requestScan();
            handler.postDelayed(this, SCAN_INTERVAL_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        wifi = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#021410"));

        radar = new RadarView(this);
        root.addView(radar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        int pad = dp(16);
        bar.setPadding(pad, pad, pad, dp(24));

        final Button pause = makeButton("Pause");
        pause.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean running = radar.toggleRunning();
                pause.setText(running ? "Pause" : "Play");
            }
        });

        final Button speed = makeButton("Speed: 1x");
        speed.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                speed.setText("Speed: " + radar.cycleSpeed());
            }
        });

        Button scan = makeButton("Scan now");
        scan.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (hasPermissions()) {
                    requestScan();
                } else {
                    askPermissions();
                }
            }
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(52), 1f);
        lp.setMargins(dp(6), 0, dp(6), 0);
        bar.addView(pause, lp);
        bar.addView(speed, new LinearLayout.LayoutParams(lp));
        bar.addView(scan, new LinearLayout.LayoutParams(lp));

        root.addView(bar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM));

        setContentView(root);

        if (hasPermissions()) {
            radar.setStatus("Scanning for WiFi…");
        } else {
            askPermissions();
        }
    }

    private boolean hasPermissions() {
        if (Build.VERSION.SDK_INT < 23) return true;
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) return false;
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                Manifest.permission.NEARBY_WIFI_DEVICES) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return true;
    }

    private void askPermissions() {
        if (Build.VERSION.SDK_INT < 23) return;
        radar.setStatus("Allow location / nearby devices to see WiFi networks");
        List<String> perms = new ArrayList<>();
        perms.add(Manifest.permission.ACCESS_FINE_LOCATION);
        perms.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.NEARBY_WIFI_DEVICES);
        requestPermissions(perms.toArray(new String[0]), REQ_PERMS);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQ_PERMS) return;
        if (hasPermissions()) {
            radar.setStatus("Scanning for WiFi…");
            startScanning();
        } else {
            radar.setStatus("Permission denied — tap Scan now to try again");
        }
    }

    private boolean locationEnabled() {
        if (Build.VERSION.SDK_INT >= 28) {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            return lm != null && lm.isLocationEnabled();
        }
        try {
            return Settings.Secure.getInt(getContentResolver(),
                    Settings.Secure.LOCATION_MODE) != Settings.Secure.LOCATION_MODE_OFF;
        } catch (Exception e) {
            return true;
        }
    }

    private void startScanning() {
        if (!receiverRegistered) {
            IntentFilter f = new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(scanReceiver, f, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(scanReceiver, f);
            }
            receiverRegistered = true;
        }
        handler.removeCallbacks(scanLoop);
        handler.post(scanLoop);
    }

    private void stopScanning() {
        handler.removeCallbacks(scanLoop);
        if (receiverRegistered) {
            try { unregisterReceiver(scanReceiver); } catch (Exception ignored) { }
            receiverRegistered = false;
        }
    }

    @SuppressWarnings("deprecation")
    private void requestScan() {
        if (wifi == null) {
            radar.setStatus("WiFi not available on this device");
            return;
        }
        if (!wifi.isWifiEnabled()) {
            radar.setStatus("Turn on WiFi to see networks");
            return;
        }
        if (!locationEnabled()) {
            radar.setStatus("Turn on Location — Android needs it for WiFi scanning");
            return;
        }
        try {
            wifi.startScan();
        } catch (SecurityException e) {
            radar.setStatus("Permission needed — tap Scan now");
            return;
        }
        publishResults();
    }

    @SuppressWarnings("deprecation")
    private void publishResults() {
        List<ScanResult> results;
        String connected = null;
        try {
            results = wifi.getScanResults();
            WifiInfo info = wifi.getConnectionInfo();
            if (info != null && info.getSSID() != null) {
                connected = info.getSSID().replace("\"", "");
            }
        } catch (SecurityException e) {
            radar.setStatus("Permission needed — tap Scan now");
            return;
        }
        if (results == null) results = new ArrayList<>();

        // One entry per network name, keeping its strongest signal.
        Map<String, Integer> best = new HashMap<>();
        for (ScanResult r : results) {
            String name = r.SSID == null || r.SSID.isEmpty() ? "(hidden)" : r.SSID;
            Integer cur = best.get(name);
            if (cur == null || r.level > cur) best.put(name, r.level);
        }

        List<RadarView.Net> nets = new ArrayList<>();
        for (Map.Entry<String, Integer> e : best.entrySet()) {
            nets.add(new RadarView.Net(e.getKey(), e.getValue(),
                    e.getKey().equals(connected)));
        }
        radar.setNetworks(nets);
        radar.setStatus(nets.isEmpty()
                ? "No networks found yet…"
                : nets.size() + (nets.size() == 1 ? " network" : " networks") + " nearby");
    }

    private Button makeButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTypeface(Typeface.MONOSPACE);
        b.setTextColor(Color.parseColor("#9FE1CB"));
        b.setBackgroundColor(Color.parseColor("#0A3A2E"));
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onResume() {
        super.onResume();
        radar.setVisibleState(true);
        if (hasPermissions()) startScanning();
    }

    @Override
    protected void onPause() {
        super.onPause();
        radar.setVisibleState(false);
        stopScanning();
    }
}
