package com.example.radar;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

/** Builds a WiFi QR code so guests can join by scanning. The user types the password. */
public class ShareWifiActivity extends Activity {

    private static final int BG = Color.parseColor("#021410");
    private static final int MINT = Color.parseColor("#9FE1CB");
    private static final int AMBER = Color.rgb(250, 199, 117);

    private EditText ssidField, passField;
    private Spinner security;
    private ImageView qr;
    private TextView hint;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(18), dp(18), dp(18), dp(18));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("Share my WiFi");
        title.setTextColor(MINT);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setTextSize(20);
        root.addView(title);

        TextView note = new TextView(this);
        note.setText("Android can't read a saved password, so type it below. "
                + "Guests scan the code to join — no typing.");
        note.setTextColor(MINT);
        note.setTypeface(Typeface.MONOSPACE);
        note.setTextSize(12);
        note.setPadding(0, dp(6), 0, dp(14));
        root.addView(note);

        root.addView(label("Network name (SSID)"));
        ssidField = field();
        root.addView(ssidField);

        root.addView(label("Password"));
        passField = field();
        root.addView(passField);

        root.addView(label("Security"));
        security = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item,
                new String[]{"WPA/WPA2/WPA3", "WEP", "None (open)"});
        security.setAdapter(ad);
        root.addView(security);

        Button make = new Button(this);
        make.setText("Make QR code");
        make.setAllCaps(false);
        make.setTypeface(Typeface.MONOSPACE);
        make.setTextColor(MINT);
        make.setBackgroundColor(Color.parseColor("#0A3A2E"));
        make.setOnClickListener(v -> build());
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        ml.topMargin = dp(16);
        root.addView(make, ml);

        qr = new ImageView(this);
        LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(dp(240), dp(240));
        ql.gravity = Gravity.CENTER_HORIZONTAL;
        ql.topMargin = dp(20);
        qr.setLayoutParams(ql);
        root.addView(qr);

        hint = new TextView(this);
        hint.setTextColor(AMBER);
        hint.setTypeface(Typeface.MONOSPACE);
        hint.setTextSize(13);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(12), 0, 0);
        root.addView(hint);

        setContentView(scroll);
        prefill();
    }

    @SuppressWarnings("deprecation")
    private void prefill() {
        WifiManager wifi = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wifi != null && wifi.isWifiEnabled()) {
            WifiInfo info = wifi.getConnectionInfo();
            if (info != null && info.getSSID() != null) {
                String ssid = info.getSSID().replace("\"", "");
                if (!ssid.equals("<unknown ssid>")) ssidField.setText(ssid);
            }
        }
    }

    private void build() {
        String ssid = ssidField.getText().toString().trim();
        if (ssid.isEmpty()) {
            Toast.makeText(this, "Enter the network name", Toast.LENGTH_SHORT).show();
            return;
        }
        int sel = security.getSelectedItemPosition();
        String type = sel == 0 ? "WPA" : sel == 1 ? "WEP" : "nopass";
        String pass = passField.getText().toString();
        String payload = "WIFI:T:" + type + ";S:" + esc(ssid) + ";"
                + (type.equals("nopass") ? "" : "P:" + esc(pass) + ";") + ";";
        try {
            qr.setImageBitmap(encode(payload, dp(240)));
            hint.setText("Point another phone's camera at this code to join");
        } catch (Exception e) {
            Toast.makeText(this, "Could not make QR code", Toast.LENGTH_SHORT).show();
        }
    }

    private Bitmap encode(String text, int size) throws Exception {
        BitMatrix m = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size);
        int w = m.getWidth(), h = m.getHeight();
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            int off = y * w;
            for (int x = 0; x < w; x++) {
                px[off + x] = m.get(x, y) ? Color.BLACK : Color.WHITE;
            }
        }
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bmp.setPixels(px, 0, w, 0, 0, w, h);
        return bmp;
    }

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace(";", "\\;")
                .replace(",", "\\,").replace(":", "\\:").replace("\"", "\\\"");
    }

    private TextView label(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextColor(MINT);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(12);
        tv.setPadding(0, dp(12), 0, dp(4));
        return tv;
    }

    private EditText field() {
        EditText e = new EditText(this);
        e.setTextColor(Color.WHITE);
        e.setTypeface(Typeface.MONOSPACE);
        e.setTextSize(15);
        e.setBackgroundColor(Color.parseColor("#06281F"));
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        return e;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
