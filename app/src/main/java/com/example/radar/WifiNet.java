package com.example.radar;

import android.graphics.Color;

import java.util.ArrayList;
import java.util.Locale;

/** One WiFi network (all access points sharing a name), plus its radar animation state. */
public class WifiNet {

    public static final int MAX_HISTORY = 60;

    public final String name;
    public String bssid = "";
    public int rawLevel;            // latest reading, dBm
    public float level;             // smoothed reading, dBm
    public int freq;
    public int channel;
    public String band = "";
    public String security = "";
    public int apCount;
    public boolean connected;
    public int misses;              // scans in a row this network was not seen
    public long lastTimestamp = -1;
    public final ArrayList<Float> history = new ArrayList<>();

    // Radar animation state
    public final float angle;
    public float dist = -1f;
    public float glow = 0.45f;
    public final long bornAt = System.nanoTime();
    public float sx = -1000f, sy = -1000f;

    private boolean hasLevel = false;

    public WifiNet(String name) {
        this.name = name;
        this.angle = angleFor(name);
    }

    public void update(String bssid, int lvl, int frequency, String caps,
                       int aps, boolean isConnected, long timestamp) {
        this.bssid = bssid == null ? "" : bssid;
        this.freq = frequency;
        this.channel = channelFor(frequency);
        this.band = bandFor(frequency);
        this.security = securityFor(caps);
        this.apCount = aps;
        this.connected = isConnected;
        this.misses = 0;
        if (timestamp != lastTimestamp) {
            lastTimestamp = timestamp;
            addReading(lvl);
        }
    }

    /** Add a fresh signal reading (also used for fast RSSI polling of the connected network). */
    public void addReading(int lvl) {
        rawLevel = lvl;
        level = hasLevel ? level * 0.6f + lvl * 0.4f : lvl;
        hasLevel = true;
        history.add((float) lvl);
        while (history.size() > MAX_HISTORY) history.remove(0);
    }

    public boolean isOpen() {
        return security.startsWith("Open");
    }

    public int color() {
        if (isOpen()) return Color.rgb(240, 149, 149);       // red: no password
        if (freq >= 5925) return Color.rgb(175, 169, 236);    // purple: 6 GHz
        if (freq >= 4900) return Color.rgb(133, 183, 235);    // blue: 5 GHz
        return Color.rgb(159, 225, 203);                      // green: 2.4 GHz
    }

    public String quality() {
        return qualityFor(Math.round(level));
    }

    public static String qualityFor(int dbm) {
        if (dbm >= -50) return "Excellent";
        if (dbm >= -60) return "Good";
        if (dbm >= -70) return "Fair";
        if (dbm >= -80) return "Weak";
        return "Very weak";
    }

    /** Very rough free-space distance estimate; walls and bodies make real distance shorter. */
    public double distanceMeters() {
        if (freq <= 0) return -1;
        double exp = (27.55 - 20 * Math.log10(freq) + Math.abs(level)) / 20.0;
        return Math.pow(10, exp);
    }

    public static int channelFor(int f) {
        if (f == 2484) return 14;
        if (f >= 2412 && f < 2484) return (f - 2407) / 5;
        if (f >= 5925) return (f - 5950) / 5;
        if (f >= 4900) return (f - 5000) / 5;
        return 0;
    }

    public static String bandFor(int f) {
        if (f >= 5925) return "6 GHz";
        if (f >= 4900) return "5 GHz";
        return "2.4 GHz";
    }

    public static String securityFor(String caps) {
        String c = caps == null ? "" : caps.toUpperCase(Locale.US);
        if (c.contains("SAE") || c.contains("WPA3")) return "WPA3";
        if (c.contains("OWE")) return "Enhanced Open (OWE)";
        if (c.contains("EAP")) return "Enterprise (802.1X)";
        if (c.contains("RSN") || c.contains("WPA2")) return "WPA2";
        if (c.contains("WPA")) return "WPA";
        if (c.contains("WEP")) return "WEP (insecure)";
        return "Open (no password)";
    }

    private static float angleFor(String name) {
        int h = name.hashCode() * 0x9E3779B1;
        return (float) (((h >>> 8) / (double) (1 << 24)) * Math.PI * 2);
    }
}
