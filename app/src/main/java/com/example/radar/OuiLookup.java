package com.example.radar;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Maps a MAC address prefix (first 3 bytes, the OUI) to a maker, and guesses a device type.
 * This is a compact built-in list of common vendors — not the full IEEE registry — so some
 * devices will show "Unknown maker". It's enough to label most phones, laptops and routers.
 */
public final class OuiLookup {

    private static final Map<String, String> VENDORS = new HashMap<>();

    static {
        // Apple
        for (String p : new String[]{"F0:18:98", "A4:83:E7", "3C:15:C2", "98:01:A7", "DC:A9:04",
                "F4:0F:24", "AC:BC:32", "90:72:40", "68:AB:BC", "B8:E6:0C", "00:1C:B3", "00:03:93"})
            VENDORS.put(p, "Apple");
        // Samsung
        for (String p : new String[]{"34:23:87", "5C:0A:5B", "8C:77:12", "E8:50:8B", "C8:BA:94",
                "FC:A6:21", "00:12:FB", "38:AA:3C", "A0:21:95", "5C:51:88"})
            VENDORS.put(p, "Samsung");
        // Google
        for (String p : new String[]{"F4:F5:D8", "3C:5A:B4", "DA:A1:19", "94:EB:2C", "A4:77:33"})
            VENDORS.put(p, "Google");
        // Xiaomi
        for (String p : new String[]{"64:09:80", "F8:A4:5F", "28:6C:07", "AC:C1:EE", "50:8F:4C",
                "78:11:DC", "9C:99:A0"})
            VENDORS.put(p, "Xiaomi");
        // Huawei
        for (String p : new String[]{"00:E0:FC", "48:46:FB", "80:FB:06", "AC:E2:15", "5C:7D:5E"})
            VENDORS.put(p, "Huawei");
        // OnePlus / Oppo / Vivo / Realme
        for (String p : new String[]{"94:65:2D", "C0:EE:FB", "64:A2:F9"}) VENDORS.put(p, "OnePlus");
        for (String p : new String[]{"F0:B4:29", "2C:5B:B8"}) VENDORS.put(p, "Oppo");
        // Intel (laptops)
        for (String p : new String[]{"34:C9:3D", "00:1B:77", "7C:B2:7D", "A0:A8:CD", "94:C6:91",
                "8C:16:45", "E4:A4:71"})
            VENDORS.put(p, "Intel");
        // Microsoft
        for (String p : new String[]{"00:50:F2", "28:18:78", "7C:1E:52", "C0:33:5E"})
            VENDORS.put(p, "Microsoft");
        // Routers / networking
        for (String p : new String[]{"00:18:0A", "00:25:9C"}) VENDORS.put(p, "Cisco/Meraki");
        for (String p : new String[]{"B0:BE:76", "50:C7:BF", "C0:C9:E3", "AC:84:C6"}) VENDORS.put(p, "TP-Link");
        for (String p : new String[]{"2C:30:33", "A0:63:91", "20:4E:7F"}) VENDORS.put(p, "Netgear");
        for (String p : new String[]{"00:1D:7E", "B4:75:0E"}) VENDORS.put(p, "Belkin/Linksys");
        for (String p : new String[]{"74:AC:B9", "F4:92:BF", "78:8A:20"}) VENDORS.put(p, "Ubiquiti");
        for (String p : new String[]{"18:E8:29", "FC:EC:DA"}) VENDORS.put(p, "Ubiquiti");
        // Amazon / smart home
        for (String p : new String[]{"44:65:0D", "FC:65:DE", "68:37:E9", "F0:27:2D", "34:D2:70"})
            VENDORS.put(p, "Amazon");
        for (String p : new String[]{"18:B4:30", "D0:73:D5"}) VENDORS.put(p, "Nest/Lifi");
        for (String p : new String[]{"B0:4E:26", "50:02:91"}) VENDORS.put(p, "TP-Link Tapo");
        // Raspberry Pi
        for (String p : new String[]{"B8:27:EB", "DC:A6:32", "E4:5F:01", "28:CD:C1"})
            VENDORS.put(p, "Raspberry Pi");
        // Sony / LG / TVs
        for (String p : new String[]{"FC:F1:52", "00:13:A9"}) VENDORS.put(p, "Sony");
        for (String p : new String[]{"00:1C:62", "C4:9A:02", "A8:16:B2"}) VENDORS.put(p, "LG");
        // Espressif (smart devices, ESP32)
        for (String p : new String[]{"24:0A:C4", "3C:71:BF", "A4:CF:12", "DC:4F:22", "84:F3:EB"})
            VENDORS.put(p, "Espressif IoT");
    }

    private OuiLookup() {
    }

    public static String vendor(String mac) {
        if (mac == null || mac.length() < 8) return "Unknown maker";
        String prefix = mac.substring(0, 8).toUpperCase(Locale.US).replace('-', ':');
        String v = VENDORS.get(prefix);
        return v != null ? v : "Unknown maker";
    }

    /** Rough device-type guess from the maker and the hostname. */
    public static String deviceType(String vendor, String hostname) {
        String h = hostname == null ? "" : hostname.toLowerCase(Locale.US);
        String v = vendor == null ? "" : vendor.toLowerCase(Locale.US);

        if (h.contains("iphone") || h.contains("galaxy") || h.contains("pixel")
                || h.contains("oneplus") || h.contains("redmi") || h.contains("phone"))
            return "Phone";
        if (h.contains("ipad") || h.contains("tab")) return "Tablet";
        if (h.contains("macbook") || h.contains("laptop") || h.contains("thinkpad")
                || h.contains("-pc") || h.contains("desktop"))
            return "Computer";
        if (h.contains("tv") || h.contains("bravia") || h.contains("firestick")
                || h.contains("chromecast") || h.contains("roku"))
            return "TV / streamer";
        if (h.contains("printer") || h.contains("epson") || h.contains("canon") || h.contains("hp"))
            return "Printer";
        if (h.contains("echo") || h.contains("alexa") || h.contains("nest") || h.contains("bulb")
                || h.contains("plug") || h.contains("cam"))
            return "Smart home";
        if (h.contains("router") || h.contains("gateway") || h.contains("ap")) return "Router";

        if (v.contains("apple")) return "Apple device";
        if (v.contains("samsung") || v.contains("xiaomi") || v.contains("huawei")
                || v.contains("oneplus") || v.contains("oppo"))
            return "Phone / tablet";
        if (v.contains("intel") || v.contains("microsoft")) return "Computer";
        if (v.contains("tp-link") || v.contains("netgear") || v.contains("cisco")
                || v.contains("ubiquiti") || v.contains("belkin"))
            return "Router / network";
        if (v.contains("amazon")) return "Amazon device";
        if (v.contains("raspberry") || v.contains("espressif")) return "IoT / maker board";
        if (v.contains("sony") || v.contains("lg")) return "TV / media";
        return "Unknown device";
    }
}
