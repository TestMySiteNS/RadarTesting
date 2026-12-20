package com.example.radar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.FileReader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Scans the local WiFi network and lists the devices on it. */
public class NetworkDevicesActivity extends Activity {

    private static final int BG = Color.parseColor("#021410");
    private static final int PANEL = Color.parseColor("#06281F");
    private static final int BTN = Color.parseColor("#0A3A2E");
    private static final int MINT = Color.parseColor("#9FE1CB");
    private static final int AMBER = Color.rgb(250, 199, 117);
    private static final int[] PROBE_PORTS = {80, 443, 22, 139, 445, 8080, 7};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout listBox;
    private TextView statusView;
    private Button scanBtn;
    private ExecutorService pool;
    private volatile boolean scanning;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(14), dp(16), dp(14), dp(8));

        TextView title = new TextView(this);
        title.setText("Devices on my WiFi");
        title.setTextColor(MINT);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setTextSize(20);
        root.addView(title);

        statusView = new TextView(this);
        statusView.setTextColor(MINT);
        statusView.setTypeface(Typeface.MONOSPACE);
        statusView.setTextSize(13);
        statusView.setPadding(0, dp(6), 0, dp(10));
        root.addView(statusView);

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(listBox);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        scanBtn = makeButton("Scan network");
        scanBtn.setOnClickListener(v -> {
            if (!scanning) startScan();
        });
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        bl.topMargin = dp(8);
        bl.bottomMargin = dp(16);
        root.addView(scanBtn, bl);

        setContentView(root);
        startScan();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        scanning = false;
        if (pool != null) pool.shutdownNow();
    }

    @SuppressWarnings("deprecation")
    private void startScan() {
        WifiManager wifi = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wifi == null || !wifi.isWifiEnabled()) {
            statusView.setText("Turn on WiFi and connect to a network first.");
            return;
        }
        int ipInt = wifi.getDhcpInfo().ipAddress;
        int gwInt = wifi.getDhcpInfo().gateway;
        if (ipInt == 0) {
            statusView.setText("Not connected to a WiFi network.");
            return;
        }
        final String myIp = Formatter.formatIpAddress(ipInt);
        final String gateway = gwInt != 0 ? Formatter.formatIpAddress(gwInt) : "";
        final String base = myIp.substring(0, myIp.lastIndexOf('.') + 1);

        scanning = true;
        scanBtn.setText("Scanning…");
        listBox.removeAllViews();
        statusView.setText("Scanning " + base + "0/24 …");

        final Map<String, NetDevice> found = new LinkedHashMap<>();
        final AtomicInteger done = new AtomicInteger(0);
        pool = Executors.newFixedThreadPool(24);

        for (int i = 1; i <= 254; i++) {
            final String ip = base + i;
            pool.submit(() -> {
                NetDevice d = probe(ip, myIp, gateway);
                int n = done.incrementAndGet();
                if (d != null) {
                    synchronized (found) {
                        found.put(ip, d);
                    }
                }
                ui.post(() -> {
                    if (!scanning) return;
                    statusView.setText("Scanning… " + n + "/254 checked · "
                            + found.size() + " found");
                    if (n == 254 || d != null) render(found, n == 254);
                });
            });
        }

        // Safety: mark finished even if some probes hang.
        new Thread(() -> {
            try {
                pool.shutdown();
                pool.awaitTermination(25, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            }
            ui.post(() -> {
                if (scanning) {
                    scanning = false;
                    scanBtn.setText("Scan again");
                    render(found, true);
                }
            });
        }).start();
    }

    private NetDevice probe(String ip, String myIp, String gateway) {
        boolean reachable = false;
        long t0 = System.currentTimeMillis();
        try {
            if (InetAddress.getByName(ip).isReachable(350)) reachable = true;
        } catch (Exception ignored) {
        }
        if (!reachable) {
            for (int port : PROBE_PORTS) {
                Socket s = new Socket();
                try {
                    s.connect(new InetSocketAddress(ip, port), 200);
                    reachable = true;
                    break;
                } catch (Exception ignored) {
                } finally {
                    try {
                        s.close();
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        boolean isSelf = ip.equals(myIp);
        boolean isGw = ip.equals(gateway);
        if (!reachable && !isSelf && !isGw) return null;

        NetDevice d = new NetDevice(ip);
        d.reachable = reachable;
        d.isSelf = isSelf;
        d.isGateway = isGw;
        d.responseMs = System.currentTimeMillis() - t0;
        try {
            String host = InetAddress.getByName(ip).getCanonicalHostName();
            if (host != null && !host.equals(ip)) d.hostname = host;
        } catch (Exception ignored) {
        }
        d.mac = macFor(ip);
        d.vendor = OuiLookup.vendor(d.mac);
        d.type = d.isGateway ? "Router" : OuiLookup.deviceType(d.vendor, d.hostname);
        return d;
    }

    /** Reads the kernel ARP table to map an IP to a MAC. May be empty on newer Android. */
    private String macFor(String ip) {
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader("/proc/net/arp"));
            String line;
            while ((line = r.readLine()) != null) {
                String[] parts = line.split("\\s+");
                if (parts.length >= 4 && parts[0].equals(ip)
                        && !parts[3].equals("00:00:00:00:00:00")) {
                    return parts[3];
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (r != null) try {
                r.close();
            } catch (Exception ignored) {
            }
        }
        return "";
    }

    private void render(Map<String, NetDevice> map, boolean finished) {
        List<NetDevice> list;
        synchronized (map) {
            list = new ArrayList<>(map.values());
        }
        Collections.sort(list, new Comparator<NetDevice>() {
            @Override
            public int compare(NetDevice a, NetDevice b) {
                if (a.isGateway != b.isGateway) return a.isGateway ? -1 : 1;
                if (a.isSelf != b.isSelf) return a.isSelf ? -1 : 1;
                return Integer.compare(a.lastOctet(), b.lastOctet());
            }
        });
        listBox.removeAllViews();
        for (NetDevice d : list) listBox.addView(rowFor(d));
        if (finished) {
            statusView.setText(list.size() + (list.size() == 1 ? " device" : " devices")
                    + " found on your network");
        }
    }

    private View rowFor(NetDevice d) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackgroundColor(PANEL);
        row.setPadding(dp(14), dp(10), dp(14), dp(10));

        TextView top = new TextView(this);
        top.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        top.setTextSize(15);
        top.setTextColor(d.isSelf || d.isGateway ? AMBER : MINT);
        top.setText(d.title());
        row.addView(top);

        TextView sub = new TextView(this);
        sub.setTypeface(Typeface.MONOSPACE);
        sub.setTextSize(12);
        sub.setTextColor(MINT);
        StringBuilder sb = new StringBuilder();
        sb.append(d.ip);
        if (!d.type.equals(d.title())) sb.append(" · ").append(d.type);
        sb.append(" · ").append(d.vendor);
        if (!d.mac.isEmpty()) sb.append("\n").append(d.mac.toUpperCase(Locale.US));
        if (d.responseMs >= 0) sb.append("  ·  ").append(d.responseMs).append(" ms");
        sub.setText(sb.toString());
        row.addView(sub);

        TextView tapHint = new TextView(this);
        tapHint.setTypeface(Typeface.MONOSPACE);
        tapHint.setTextSize(11);
        tapHint.setTextColor(AMBER);
        tapHint.setText("Tap to check open ports");
        tapHint.setPadding(0, dp(4), 0, 0);
        row.addView(tapHint);

        row.setOnClickListener(v -> scanPorts(d));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        row.setLayoutParams(lp);
        return row;
    }

    private static final int[] PORTS = {21, 22, 23, 53, 80, 139, 443, 445, 515, 554,
            631, 1883, 3389, 5000, 5555, 8080, 8443, 9100, 32400, 62078};
    private static final String[] PORT_NAMES = {"FTP", "SSH", "Telnet", "DNS", "web (HTTP)",
            "file share", "web (HTTPS)", "file share (SMB)", "printer", "camera (RTSP)",
            "printer (IPP)", "smart home (MQTT)", "remote desktop", "UPnP/web", "Android debug",
            "web (alt)", "web (alt)", "printer (raw)", "Plex", "iPhone sync"};

    private void scanPorts(NetDevice d) {
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(d.title() + "  (" + d.ip + ")")
                .setMessage("Checking common ports…")
                .setPositiveButton("Close", null)
                .create();
        dlg.show();

        new Thread(() -> {
            StringBuilder open = new StringBuilder();
            for (int i = 0; i < PORTS.length; i++) {
                Socket s = new Socket();
                try {
                    s.connect(new InetSocketAddress(d.ip, PORTS[i]), 300);
                    open.append("• ").append(PORTS[i]).append("  ")
                            .append(PORT_NAMES[i]).append('\n');
                } catch (Exception ignored) {
                } finally {
                    try {
                        s.close();
                    } catch (Exception ignored) {
                    }
                }
            }
            final String result = open.length() == 0
                    ? "No common ports open (the device may still be online but not sharing anything)."
                    : "Open ports / services:\n\n" + open;
            ui.post(() -> {
                if (dlg.isShowing()) dlg.setMessage(result);
            });
        }).start();
    }

    private Button makeButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(Typeface.MONOSPACE);
        b.setTextColor(MINT);
        b.setBackgroundColor(BTN);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
