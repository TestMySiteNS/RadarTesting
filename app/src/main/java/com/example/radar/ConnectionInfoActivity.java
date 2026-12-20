package com.example.radar;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.RouteInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.net.InetAddress;
import java.util.Locale;

/** Shows details of the current WiFi connection. */
public class ConnectionInfoActivity extends Activity {

    private static final int BG = Color.parseColor("#021410");
    private static final int PANEL = Color.parseColor("#06281F");
    private static final int MINT = Color.parseColor("#9FE1CB");
    private static final int AMBER = Color.rgb(250, 199, 117);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(16), dp(18), dp(16), dp(16));

        TextView title = new TextView(this);
        title.setText("My connection");
        title.setTextColor(MINT);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setTextSize(20);
        root.addView(title);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        root.addView(scroll);

        setContentView(root);
        fill(box);
    }

    @SuppressWarnings("deprecation")
    private void fill(LinearLayout box) {
        WifiManager wifi = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wifi == null || !wifi.isWifiEnabled()) {
            box.addView(line("WiFi", "Off — turn it on to see details"));
            return;
        }
        WifiInfo info = wifi.getConnectionInfo();
        String ssid = info != null && info.getSSID() != null ? info.getSSID().replace("\"", "") : "—";
        box.addView(section("Network"));
        box.addView(line("Name (SSID)", ssid));
        if (info != null) {
            int rssi = info.getRssi();
            box.addView(line("Signal", rssi + " dBm · " + WifiNet.qualityFor(rssi)));
            box.addView(line("Link speed", info.getLinkSpeed() + " Mbps"));
            if (Build.VERSION.SDK_INT >= 21) {
                box.addView(line("Frequency", info.getFrequency() + " MHz · "
                        + WifiNet.bandFor(info.getFrequency())));
            }
            box.addView(line("BSSID (router MAC)", str(info.getBSSID())));
        }

        box.addView(section("Addresses"));
        box.addView(line("Your IP", Formatter.formatIpAddress(wifi.getDhcpInfo().ipAddress)));
        box.addView(line("Gateway (router)", Formatter.formatIpAddress(wifi.getDhcpInfo().gateway)));
        box.addView(line("Subnet mask", Formatter.formatIpAddress(wifi.getDhcpInfo().netmask)));
        box.addView(line("DHCP server", Formatter.formatIpAddress(wifi.getDhcpInfo().serverAddress)));
        box.addView(line("DNS 1", Formatter.formatIpAddress(wifi.getDhcpInfo().dns1)));
        box.addView(line("DNS 2", Formatter.formatIpAddress(wifi.getDhcpInfo().dns2)));

        // IPv6 and richer DNS via ConnectivityManager
        if (Build.VERSION.SDK_INT >= 23) {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                Network n = cm.getActiveNetwork();
                LinkProperties lp = n != null ? cm.getLinkProperties(n) : null;
                if (lp != null) {
                    box.addView(section("Advanced"));
                    if (lp.getInterfaceName() != null)
                        box.addView(line("Interface", lp.getInterfaceName()));
                    StringBuilder dns = new StringBuilder();
                    for (InetAddress a : lp.getDnsServers()) {
                        if (dns.length() > 0) dns.append("\n");
                        dns.append(a.getHostAddress());
                    }
                    if (dns.length() > 0) box.addView(line("DNS servers", dns.toString()));
                    StringBuilder v6 = new StringBuilder();
                    for (LinkAddress la : lp.getLinkAddresses()) {
                        if (la.getAddress() != null && la.getAddress().getHostAddress() != null
                                && la.getAddress().getHostAddress().contains(":")) {
                            if (v6.length() > 0) v6.append("\n");
                            v6.append(la.getAddress().getHostAddress());
                        }
                    }
                    if (v6.length() > 0) box.addView(line("IPv6", v6.toString()));
                    for (RouteInfo ri : lp.getRoutes()) {
                        if (ri.isDefaultRoute() && ri.getGateway() != null) {
                            box.addView(line("Default route", ri.getGateway().getHostAddress()));
                            break;
                        }
                    }
                }
            }
        }
    }

    private String str(String s) {
        return s == null || s.isEmpty() ? "—" : s.toUpperCase(Locale.US);
    }

    private TextView section(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextColor(AMBER);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setTextSize(14);
        tv.setPadding(0, dp(16), 0, dp(6));
        return tv;
    }

    private LinearLayout line(String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackgroundColor(PANEL);
        row.setPadding(dp(12), dp(8), dp(12), dp(8));

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(MINT);
        l.setTypeface(Typeface.MONOSPACE);
        l.setTextSize(12);
        row.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView v = new TextView(this);
        v.setText(value == null ? "—" : value);
        v.setTextColor(Color.WHITE);
        v.setTypeface(Typeface.MONOSPACE);
        v.setTextSize(12);
        v.setGravity(Gravity.END);
        row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(2);
        row.setLayoutParams(lp);
        return row;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
