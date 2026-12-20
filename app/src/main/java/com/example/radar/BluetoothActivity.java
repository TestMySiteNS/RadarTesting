package com.example.radar;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Shows nearby discoverable Bluetooth and Bluetooth LE devices on a radar. */
public class BluetoothActivity extends Activity implements GenericRadarView.Listener {

    private static final int REQ = 71;

    private GenericRadarView radar;
    private BluetoothAdapter adapter;
    private BluetoothLeScanner leScanner;
    private final Map<String, Dev> devices = new LinkedHashMap<>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean receiverRegistered = false;

    private static class Dev {
        String address;
        String name;
        int rssi = -100;
        int cls = 0;
        boolean ble;
    }

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!BluetoothDevice.ACTION_FOUND.equals(intent.getAction())) return;
            BluetoothDevice dev = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if (dev == null) return;
            short rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, (short) -100);
            Dev d = new Dev();
            d.address = dev.getAddress();
            d.rssi = rssi;
            try {
                d.name = dev.getName();
                if (dev.getBluetoothClass() != null) d.cls = dev.getBluetoothClass().getDeviceClass();
            } catch (SecurityException ignored) {
            }
            add(d);
        }
    };

    private final ScanCallback leCallback = new ScanCallback() {
        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            if (result == null || result.getDevice() == null) return;
            Dev d = new Dev();
            d.address = result.getDevice().getAddress();
            d.rssi = result.getRssi();
            d.ble = true;
            try {
                d.name = result.getDevice().getName();
            } catch (SecurityException ignored) {
            }
            add(d);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        radar = new GenericRadarView(this);
        radar.setListener(this);
        radar.setCentreLabel("You");
        radar.setStatus("Starting Bluetooth scan…");
        setContentView(radar);

        BluetoothManager bm = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        if (bm != null) adapter = bm.getAdapter();
        if (adapter == null) {
            radar.setStatus("No Bluetooth on this device");
            return;
        }
        if (hasPerms()) start();
        else requestPermissions(neededPerms(), REQ);
    }

    private String[] neededPerms() {
        List<String> p = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31) {
            p.add(Manifest.permission.BLUETOOTH_SCAN);
            p.add(Manifest.permission.BLUETOOTH_CONNECT);
        } else {
            p.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        return p.toArray(new String[0]);
    }

    private boolean hasPerms() {
        for (String p : neededPerms()) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        }
        return true;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ) {
            if (hasPerms()) start();
            else radar.setStatus("Bluetooth permission denied");
        }
    }

    private void start() {
        if (!adapter.isEnabled()) {
            radar.setStatus("Turn on Bluetooth to scan");
            return;
        }
        devices.clear();
        try {
            IntentFilter f = new IntentFilter(BluetoothDevice.ACTION_FOUND);
            registerReceiver(receiver, f);
            receiverRegistered = true;
            adapter.startDiscovery();
            leScanner = adapter.getBluetoothLeScanner();
            if (leScanner != null) leScanner.startScan(leCallback);
            radar.setStatus("Scanning for Bluetooth devices…");
        } catch (SecurityException e) {
            radar.setStatus("Bluetooth permission needed");
        }
    }

    private void stop() {
        try {
            if (adapter != null) adapter.cancelDiscovery();
            if (leScanner != null) leScanner.stopScan(leCallback);
        } catch (SecurityException ignored) {
        }
        if (receiverRegistered) {
            try {
                unregisterReceiver(receiver);
            } catch (Exception ignored) {
            }
            receiverRegistered = false;
        }
    }

    private void add(Dev d) {
        if (d.address == null) return;
        devices.put(d.address, d);
        ui.post(this::refresh);
    }

    private void refresh() {
        List<GenericRadarView.Item> items = new ArrayList<>();
        for (Dev d : devices.values()) {
            GenericRadarView.Item it = new GenericRadarView.Item(d.address);
            it.label = (d.name != null && !d.name.isEmpty()) ? d.name : "(unnamed)";
            it.sub = typeName(d.cls) + " · " + d.rssi + " dBm";
            it.strength = Math.max(0f, Math.min(1f, (d.rssi + 100f) / 70f));
            it.color = colorFor(d);
            items.add(it);
        }
        radar.setItems(items);
        radar.setStatus(devices.isEmpty()
                ? "No devices yet — put others in pairing mode to be seen"
                : devices.size() + (devices.size() == 1 ? " device" : " devices") + " nearby");
    }

    private int colorFor(Dev d) {
        if (d.ble) return Color.rgb(175, 169, 236);          // BLE: purple
        int major = d.cls & 0x1F00;
        if (major == BluetoothClass.Device.Major.PHONE) return Color.rgb(250, 199, 117);
        if (major == BluetoothClass.Device.Major.COMPUTER) return Color.rgb(133, 183, 235);
        if (major == BluetoothClass.Device.Major.AUDIO_VIDEO) return Color.rgb(159, 225, 203);
        return Color.rgb(159, 225, 203);
    }

    private String typeName(int cls) {
        int major = cls & 0x1F00;
        if (major == BluetoothClass.Device.Major.PHONE) return "Phone";
        if (major == BluetoothClass.Device.Major.COMPUTER) return "Computer";
        if (major == BluetoothClass.Device.Major.AUDIO_VIDEO) return "Audio";
        if (major == BluetoothClass.Device.Major.WEARABLE) return "Wearable";
        if (major == BluetoothClass.Device.Major.PERIPHERAL) return "Accessory";
        if (major == BluetoothClass.Device.Major.IMAGING) return "Imaging";
        if (major == BluetoothClass.Device.Major.HEALTH) return "Health";
        return "BLE device";
    }

    @Override
    public void onItemTapped(GenericRadarView.Item item) {
        Dev d = devices.get(item.id);
        if (d == null) return;
        String msg = (d.name != null ? d.name : "(unnamed)") + "\n"
                + typeName(d.cls) + (d.ble ? " (BLE)" : "") + "\n"
                + d.address + "\n" + d.rssi + " dBm · " + WifiNet.qualityFor(d.rssi);
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        radar.setVisibleState(true);
        if (adapter != null && hasPerms() && adapter.isEnabled() && !receiverRegistered) start();
    }

    @Override
    protected void onPause() {
        super.onPause();
        radar.setVisibleState(false);
        stop();
    }
}
