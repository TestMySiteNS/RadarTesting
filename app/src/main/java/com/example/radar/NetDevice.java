package com.example.radar;

/** A device found on the local network. */
public class NetDevice {
    public String ip;
    public String mac = "";
    public String vendor = "Unknown maker";
    public String hostname = "";
    public String type = "Unknown device";
    public boolean isGateway;
    public boolean isSelf;
    public boolean reachable;
    public long responseMs = -1;

    public NetDevice(String ip) {
        this.ip = ip;
    }

    public int lastOctet() {
        int dot = ip.lastIndexOf('.');
        try {
            return Integer.parseInt(ip.substring(dot + 1));
        } catch (Exception e) {
            return 0;
        }
    }

    public String title() {
        if (isSelf) return "This phone";
        if (isGateway) return "Router / gateway";
        if (hostname != null && !hostname.isEmpty() && !hostname.equals(ip)) return hostname;
        return type;
    }
}
