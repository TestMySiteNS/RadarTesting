package com.example.radar;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.location.LocationManager;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity implements RadarView.Listener {

    private static final int REQ_PERMS = 42;
    private static final long SCAN_INTERVAL_MS = 10000;
    private static final long FIND_SCAN_INTERVAL_MS = 5000;

    private static final int BG = Color.parseColor("#021410");
    private static final int PANEL = Color.parseColor("#06281F");
    private static final int BTN = Color.parseColor("#0A3A2E");
    private static final int BTN_ON = Color.parseColor("#1D9E75");
    private static final int MINT = Color.parseColor("#9FE1CB");
    private static final int AMBER = Color.rgb(250, 199, 117);
    private static final int RED = Color.rgb(240, 149, 149);

    private static final int TAB_RADAR = 0, TAB_LIST = 1, TAB_CHANNELS = 2;

    // Views
    private RadarView radar;
    private ChannelView channels;
    private ScrollView listScroll;
    private LinearLayout listBox;
    private final Button[] tabs = new Button[3];
    private LinearLayout detailsPanel;
    private TextView detailsTitle, detailsBody;
    private SignalGraphView graph;
    private LinearLayout findBanner;
    private TextView findText;

    // State
    private WifiManager wifi;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean receiverRegistered = false;
    private boolean resumed = false;
    private int tab = TAB_RADAR;
    private final LinkedHashMap<String, WifiNet> nets = new LinkedHashMap<>();
    private long lastScanStamp = -1;
    private String detailsFor = null;
    private String findTarget = null;
    private final List<long[]> findReadings = new ArrayList<>();   // {timeMs, dBm}
    private ToneGenerator tone;
    private Vibrator vibrator;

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
            handler.postDelayed(this, findTarget != null ? FIND_SCAN_INTERVAL_MS : SCAN_INTERVAL_MS);
        }
    };

    private final Runnable findLoop = new Runnable() {
        @Override
        public void run() {
            long next = findTick();
            if (findTarget != null) handler.postDelayed(this, next);
        }
    };

    // ========================================================================
    // Layout
    // ========================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        wifi = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);

        // --- main content: radar / list / channels ---
        radar = new RadarView(this);
        radar.setListener(this);
        root.addView(radar, matchParent());

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listScroll = new ScrollView(this);
        listScroll.setPadding(dp(12), dp(72), dp(12), dp(110));
        listScroll.setClipToPadding(false);
        listScroll.addView(listBox);
        listScroll.setVisibility(View.GONE);
        root.addView(listScroll, matchParent());

        channels = new ChannelView(this);
        channels.setVisibility(View.GONE);
        root.addView(channels, matchParent());

        // --- top tabs ---
        LinearLayout tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setPadding(dp(10), dp(12), dp(10), dp(6));
        String[] tabNames = {"Radar", "List", "Channels"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            tabs[i] = makeButton(tabNames[i]);
            tabs[i].setOnClickListener(v -> showTab(idx));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1f);
            lp.setMargins(dp(4), 0, dp(4), 0);
            tabBar.addView(tabs[i], lp);
        }
        Button more = makeButton("More ▾");
        more.setOnClickListener(this::showMore);
        LinearLayout.LayoutParams moreLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        moreLp.setMargins(dp(4), 0, dp(4), 0);
        tabBar.addView(more, moreLp);
        root.addView(tabBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // --- find-mode banner ---
        findBanner = new LinearLayout(this);
        findBanner.setOrientation(LinearLayout.HORIZONTAL);
        findBanner.setGravity(Gravity.CENTER_VERTICAL);
        findBanner.setBackgroundColor(PANEL);
        findBanner.setPadding(dp(14), dp(10), dp(10), dp(10));
        findText = new TextView(this);
        findText.setTypeface(Typeface.MONOSPACE);
        findText.setTextColor(AMBER);
        findText.setTextSize(15);
        findBanner.addView(findText, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button stop = makeButton("Stop");
        stop.setOnClickListener(v -> stopFind());
        findBanner.addView(stop, new LinearLayout.LayoutParams(dp(80), dp(44)));
        findBanner.setVisibility(View.GONE);
        FrameLayout.LayoutParams fbLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        fbLp.topMargin = dp(64);
        root.addView(findBanner, fbLp);

        // --- bottom controls ---
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(dp(16), dp(16), dp(16), dp(24));

        final Button pause = makeButton("Pause");
        pause.setOnClickListener(v -> {
            boolean running = radar.toggleRunning();
            pause.setText(running ? "Pause" : "Play");
        });
        final Button speed = makeButton("Speed: 1x");
        speed.setOnClickListener(v -> speed.setText("Speed: " + radar.cycleSpeed()));
        Button scan = makeButton("Scan now");
        scan.setOnClickListener(v -> {
            if (hasPermissions()) requestScan();
            else askPermissions();
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(52), 1f);
        lp.setMargins(dp(6), 0, dp(6), 0);
        bar.addView(pause, lp);
        bar.addView(speed, new LinearLayout.LayoutParams(lp));
        bar.addView(scan, new LinearLayout.LayoutParams(lp));
        root.addView(bar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        // --- details panel (slides over the bottom) ---
        detailsPanel = new LinearLayout(this);
        detailsPanel.setOrientation(LinearLayout.VERTICAL);
        detailsPanel.setBackgroundColor(PANEL);
        detailsPanel.setPadding(dp(18), dp(16), dp(18), dp(20));
        detailsPanel.setClickable(true);   // don't let taps fall through to the radar

        detailsTitle = new TextView(this);
        detailsTitle.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        detailsTitle.setTextSize(18);
        detailsPanel.addView(detailsTitle);

        detailsBody = new TextView(this);
        detailsBody.setTypeface(Typeface.MONOSPACE);
        detailsBody.setTextSize(13);
        detailsBody.setTextColor(MINT);
        detailsBody.setLineSpacing(0, 1.25f);
        detailsBody.setPadding(0, dp(8), 0, dp(8));
        detailsPanel.addView(detailsBody);

        TextView graphLabel = new TextView(this);
        graphLabel.setTypeface(Typeface.MONOSPACE);
        graphLabel.setTextSize(11);
        graphLabel.setTextColor(MINT);
        graphLabel.setText("Signal history (dBm)");
        detailsPanel.addView(graphLabel);

        graph = new SignalGraphView(this);
        detailsPanel.addView(graph, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(100)));

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(12), 0, 0);
        Button find = makeButton("Find this router");
        find.setTextColor(AMBER);
        find.setOnClickListener(v -> {
            if (detailsFor != null) startFind(detailsFor);
        });
        Button close = makeButton("Close");
        close.setOnClickListener(v -> closeDetails());
        LinearLayout.LayoutParams findLp = new LinearLayout.LayoutParams(0, dp(48), 1.6f);
        findLp.setMargins(0, 0, dp(10), 0);
        btnRow.addView(find, findLp);
        btnRow.addView(close, new LinearLayout.LayoutParams(0, dp(48), 1f));
        detailsPanel.addView(btnRow);

        detailsPanel.setVisibility(View.GONE);
        root.addView(detailsPanel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        setContentView(root);
        showTab(TAB_RADAR);

        if (hasPermissions()) {
            radar.setStatus("Scanning for WiFi…");
        } else {
            askPermissions();
        }
    }

    private FrameLayout.LayoutParams matchParent() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private void showTab(int t) {
        tab = t;
        radar.setVisibility(t == TAB_RADAR ? View.VISIBLE : View.GONE);
        listScroll.setVisibility(t == TAB_LIST ? View.VISIBLE : View.GONE);
        channels.setVisibility(t == TAB_CHANNELS ? View.VISIBLE : View.GONE);
        radar.setVisibleState(resumed && t == TAB_RADAR);
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setBackgroundColor(i == t ? BTN_ON : BTN);
            tabs[i].setTextColor(i == t ? BG : MINT);
        }
        if (t == TAB_LIST) rebuildList();
    }

    // ========================================================================
    // Permissions & scanning
    // ========================================================================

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
        radar.setStatus("Allow location / nearby devices to see WiFi");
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
            radar.setStatus("Permission denied — tap Scan now");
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
            try {
                unregisterReceiver(scanReceiver);
            } catch (Exception ignored) {
            }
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
            radar.setStatus("Turn on Location — needed for WiFi scans");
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
        String connectedName = null;
        try {
            results = wifi.getScanResults();
            WifiInfo info = wifi.getConnectionInfo();
            if (info != null && info.getSSID() != null && info.getNetworkId() != -1) {
                connectedName = info.getSSID().replace("\"", "");
            }
        } catch (SecurityException e) {
            radar.setStatus("Permission needed — tap Scan now");
            return;
        }
        if (results == null) results = new ArrayList<>();

        // Skip if this is the same cached scan we already processed.
        long stamp = 0;
        for (ScanResult r : results) stamp = Math.max(stamp, r.timestamp);
        if (stamp == lastScanStamp && !results.isEmpty()) return;
        lastScanStamp = stamp;

        // Group access points by network name.
        Map<String, List<ScanResult>> groups = new HashMap<>();
        for (ScanResult r : results) {
            String name = r.SSID == null || r.SSID.isEmpty() ? "(hidden)" : r.SSID;
            List<ScanResult> g = groups.get(name);
            if (g == null) {
                g = new ArrayList<>();
                groups.put(name, g);
            }
            g.add(r);
        }

        for (Map.Entry<String, List<ScanResult>> e : groups.entrySet()) {
            ScanResult strongest = null;
            for (ScanResult r : e.getValue()) {
                if (strongest == null || r.level > strongest.level) strongest = r;
            }
            WifiNet n = nets.get(e.getKey());
            if (n == null) {
                n = new WifiNet(e.getKey());
                nets.put(e.getKey(), n);
            }
            n.update(strongest.BSSID, strongest.level, strongest.frequency,
                    strongest.capabilities, e.getValue().size(),
                    e.getKey().equals(connectedName), strongest.timestamp);
        }

        // Networks not seen: fade out, then remove after 3 missed scans.
        Iterator<Map.Entry<String, WifiNet>> it = nets.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, WifiNet> e = it.next();
            if (groups.containsKey(e.getKey())) continue;
            WifiNet n = e.getValue();
            n.misses++;
            if (n.misses > 3 && !e.getKey().equals(findTarget)) it.remove();
        }

        refreshAll();
    }

    private void refreshAll() {
        List<WifiNet> list = new ArrayList<>(nets.values());
        radar.setNetworks(list);
        channels.setNetworks(list);
        int live = 0;
        for (WifiNet n : list) if (n.misses == 0) live++;
        radar.setStatus(live == 0 ? "No networks found yet…"
                : live + (live == 1 ? " network" : " networks") + " nearby");
        if (tab == TAB_LIST) rebuildList();
        if (detailsFor != null) updateDetails();
    }

    // ========================================================================
    // List tab
    // ========================================================================

    private void rebuildList() {
        listBox.removeAllViews();
        List<WifiNet> sorted = new ArrayList<>(nets.values());
        Collections.sort(sorted, new Comparator<WifiNet>() {
            @Override
            public int compare(WifiNet a, WifiNet b) {
                return Float.compare(b.level, a.level);
            }
        });
        if (sorted.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No networks yet — make sure WiFi and Location are on.");
            empty.setTextColor(MINT);
            empty.setTypeface(Typeface.MONOSPACE);
            empty.setPadding(dp(8), dp(24), dp(8), dp(8));
            listBox.addView(empty);
            return;
        }
        for (final WifiNet n : sorted) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackgroundColor(PANEL);
            row.setPadding(dp(14), dp(10), dp(14), dp(10));
            row.setOnClickListener(v -> openDetails(n));

            TextView top = new TextView(this);
            top.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            top.setTextSize(15);
            top.setTextColor(n.connected ? AMBER : n.color());
            top.setText((n.connected ? "★ " : "") + n.name + "   " + Math.round(n.level) + " dBm");
            row.addView(top);

            TextView sub = new TextView(this);
            sub.setTypeface(Typeface.MONOSPACE);
            sub.setTextSize(12);
            sub.setTextColor(MINT);
            sub.setText(String.format(Locale.US, "%s · %s · ch %d · %s · %d AP%s",
                    n.quality(), n.band, n.channel, n.security, n.apCount, n.apCount == 1 ? "" : "s"));
            row.addView(sub);

            // signal bar
            View barBg = new View(this);
            barBg.setBackgroundColor(BTN);
            FrameLayout barWrap = new FrameLayout(this);
            barWrap.addView(barBg, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(4)));
            View barFg = new View(this);
            barFg.setBackgroundColor(n.color());
            float frac = Math.max(0.03f, Math.min(1f, (n.level + 100f) / 70f));
            barWrap.addView(barFg, new FrameLayout.LayoutParams(0, dp(4)));
            final View fg = barFg;
            final float f = frac;
            barWrap.post(() -> {
                ViewGroup.LayoutParams p = fg.getLayoutParams();
                p.width = Math.round(barWrap.getWidth() * f);
                fg.setLayoutParams(p);
            });
            LinearLayout.LayoutParams bwLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(4));
            bwLp.topMargin = dp(8);
            row.addView(barWrap, bwLp);

            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = dp(8);
            listBox.addView(row, rowLp);
        }
    }

    // ========================================================================
    // Details panel
    // ========================================================================

    @Override
    public void onNetworkTapped(WifiNet net) {
        openDetails(net);
    }

    private void openDetails(WifiNet n) {
        detailsFor = n.name;
        radar.setSelected(n.name);
        updateDetails();
        detailsPanel.setVisibility(View.VISIBLE);
    }

    private void closeDetails() {
        detailsFor = null;
        detailsPanel.setVisibility(View.GONE);
        radar.setSelected(findTarget);
    }

    private void updateDetails() {
        WifiNet n = nets.get(detailsFor);
        if (n == null) {
            detailsTitle.setText(detailsFor);
            detailsBody.setText("This network is no longer in range.");
            return;
        }
        detailsTitle.setText((n.connected ? "★ " : "") + n.name);
        detailsTitle.setTextColor(n.connected ? AMBER : n.color());

        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "Signal     %d dBm  (%s)\n", Math.round(n.level), n.quality()));
        sb.append(String.format(Locale.US, "Band       %s · channel %d · %d MHz\n", n.band, n.channel, n.freq));
        sb.append("Security   ").append(n.security).append('\n');
        sb.append(String.format(Locale.US, "Routers    %d access point%s\n", n.apCount, n.apCount == 1 ? "" : "s"));
        sb.append("MAC        ").append(n.bssid.toUpperCase(Locale.US)).append('\n');
        double d = n.distanceMeters();
        if (d > 0) {
            sb.append(String.format(Locale.US, "Distance   ~%s (rough guess)\n",
                    d < 10 ? String.format(Locale.US, "%.1f m", d) : Math.round(d) + " m"));
        }
        if (n.connected) sb.append("Status     Connected\n");
        if (n.misses > 0) sb.append("Status     Not seen in the last scan\n");
        if (n.isOpen()) sb.append("\n⚠ Open network: no password. Others nearby can see unencrypted traffic.");
        detailsBody.setText(sb.toString().trim());
        detailsBody.setTextColor(n.isOpen() ? RED : MINT);
        graph.setData(n.history, n.color());
    }

    // ========================================================================
    // Find-the-router mode
    // ========================================================================

    private void startFind(String name) {
        findTarget = name;
        findReadings.clear();
        detailsFor = null;
        detailsPanel.setVisibility(View.GONE);
        radar.setSelected(name);
        showTab(TAB_RADAR);
        findBanner.setVisibility(View.VISIBLE);
        findText.setText("Finding " + name + "…");
        if (tone == null) {
            try {
                tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 80);
            } catch (RuntimeException ignored) {
                tone = null;
            }
        }
        handler.removeCallbacks(findLoop);
        handler.post(findLoop);
        // scan more often while finding
        handler.removeCallbacks(scanLoop);
        if (hasPermissions()) handler.post(scanLoop);
    }

    private void stopFind() {
        findTarget = null;
        handler.removeCallbacks(findLoop);
        findBanner.setVisibility(View.GONE);
        radar.setSelected(detailsFor);
    }

    /** One beep of the "metal detector". Returns how long to wait until the next beep. */
    @SuppressWarnings("deprecation")
    private long findTick() {
        if (findTarget == null) return 1000;
        WifiNet n = nets.get(findTarget);
        if (n == null) {
            findText.setText("Finding " + findTarget + "\nSignal lost — keep moving");
            return 1500;
        }

        int level = n.rawLevel;
        // The connected network can be read many times a second, much faster than scans.
        if (n.connected && wifi != null) {
            try {
                WifiInfo info = wifi.getConnectionInfo();
                if (info != null && info.getRssi() > -127) {
                    level = info.getRssi();
                    n.addReading(level);
                }
            } catch (SecurityException ignored) {
            }
        }

        long now = System.currentTimeMillis();
        findReadings.add(new long[]{now, level});
        while (findReadings.size() > 0 && now - findReadings.get(0)[0] > 8000) findReadings.remove(0);

        // compare with the most recent reading that is at least 2.5 s old
        String trend = "• steady";
        for (int i = findReadings.size() - 1; i >= 0; i--) {
            long[] r = findReadings.get(i);
            if (now - r[0] >= 2500) {
                long diff = level - r[1];
                trend = diff >= 3 ? "▲ getting closer" : diff <= -3 ? "▼ moving away" : "• steady";
                break;
            }
        }

        findText.setText(String.format(Locale.US, "Finding %s\n%d dBm · %s · %s",
                n.name, level, WifiNet.qualityFor(level), trend));

        // beep + buzz; faster when stronger
        if (tone != null) tone.startTone(ToneGenerator.TONE_PROP_BEEP, 70);
        buzz();
        float t = Math.max(0f, Math.min(1f, (-level - 35f) / 55f));
        return (long) (120 + t * 1400);
    }

    @SuppressWarnings("deprecation")
    private void buzz() {
        if (vibrator == null || !vibrator.hasVibrator()) return;
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(25);
            }
        } catch (Exception ignored) {
        }
    }

    // ========================================================================
    // Helpers & lifecycle
    // ========================================================================

    private void showMore(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add("Devices on my WiFi");
        menu.getMenu().add("Bluetooth radar");
        menu.getMenu().add("My connection");
        menu.getMenu().add("Speed test");
        menu.getMenu().add("Share my WiFi");
        menu.setOnMenuItemClickListener(item -> {
            String t = item.getTitle().toString();
            if (t.startsWith("Devices")) {
                startActivity(new Intent(this, NetworkDevicesActivity.class));
            } else if (t.startsWith("Bluetooth")) {
                startActivity(new Intent(this, BluetoothActivity.class));
            } else if (t.startsWith("My connection")) {
                startActivity(new Intent(this, ConnectionInfoActivity.class));
            } else if (t.startsWith("Speed")) {
                startActivity(new Intent(this, SpeedTestActivity.class));
            } else if (t.startsWith("Share")) {
                startActivity(new Intent(this, ShareWifiActivity.class));
            }
            return true;
        });
        menu.show();
    }

    private Button makeButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTypeface(Typeface.MONOSPACE);
        b.setTextColor(MINT);
        b.setBackgroundColor(BTN);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onBackPressed() {
        if (detailsPanel.getVisibility() == View.VISIBLE) {
            closeDetails();
        } else if (findTarget != null) {
            stopFind();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        radar.setVisibleState(tab == TAB_RADAR);
        if (hasPermissions()) startScanning();
        if (findTarget != null) {
            if (tone == null) {
                try {
                    tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 80);
                } catch (RuntimeException ignored) {
                    tone = null;
                }
            }
            handler.removeCallbacks(findLoop);
            handler.post(findLoop);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        radar.setVisibleState(false);
        stopScanning();
        handler.removeCallbacks(findLoop);
        if (tone != null) {
            tone.release();
            tone = null;
        }
    }
}
