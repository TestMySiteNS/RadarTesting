package com.example.radar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/** Shows how crowded each WiFi channel is and suggests the least crowded one. */
public class ChannelView extends View {

    private static final int[] GOOD_24 = {1, 6, 11};
    private static final int[] GOOD_5 = {36, 40, 44, 48, 149, 153, 157, 161, 165};

    private final Paint axis = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint title = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float density;

    private List<WifiNet> nets = new ArrayList<>();

    public ChannelView(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        axis.setColor(Color.argb(120, 93, 202, 165));
        axis.setStrokeWidth(1 * density);
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextSize(10 * density);
        text.setColor(Color.argb(200, 159, 225, 203));
        title.setTypeface(Typeface.MONOSPACE);
        title.setTextSize(14 * density);
        title.setColor(Color.parseColor("#9FE1CB"));
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(2 * density);
    }

    public void setNetworks(List<WifiNet> list) {
        nets = new ArrayList<>(list);
        invalidate();
    }

    private static float strength(WifiNet n) {
        return Math.max(0f, Math.min(1f, (n.level + 100f) / 70f));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float left = 20 * density, right = w - 20 * density;
        float top = 80 * density, bottom = h - 130 * density;
        float sectionH = (bottom - top) / 2f;

        draw24(c, left, right, top, top + sectionH - 10 * density);
        draw5(c, left, right, top + sectionH + 10 * density, bottom - 10 * density);

        // recommendation
        title.setTextAlign(Paint.Align.CENTER);
        title.setColor(Color.rgb(250, 199, 117));
        c.drawText("Least crowded: 2.4 GHz → ch " + best24() + " · 5 GHz → ch " + best5(),
                w / 2f, bottom + 18 * density, title);
        title.setColor(Color.parseColor("#9FE1CB"));
        text.setTextAlign(Paint.Align.CENTER);
        c.drawText("Set your router to this channel for less interference",
                w / 2f, bottom + 34 * density, text);
    }

    private void draw24(Canvas c, float l, float r, float t, float b) {
        title.setTextAlign(Paint.Align.LEFT);
        c.drawText("2.4 GHz channels", l, t, title);
        float chartTop = t + 14 * density, base = b - 14 * density;
        float chartH = base - chartTop;
        float span = r - l;

        c.drawLine(l, base, r, base, axis);
        text.setTextAlign(Paint.Align.CENTER);
        for (int ch = 1; ch <= 13; ch++) {
            float x = l + (ch + 1) / 16f * span;
            c.drawLine(x, base, x, base + 4 * density, axis);
            c.drawText(String.valueOf(ch), x, base + 14 * density, text);
        }

        boolean any = false;
        for (WifiNet n : nets) {
            if (!"2.4 GHz".equals(n.band) || n.channel <= 0) continue;
            any = true;
            float xc = l + (n.channel + 1) / 16f * span;
            float x0 = l + (n.channel - 1) / 16f * span;
            float x1 = l + (n.channel + 3) / 16f * span;
            float peak = base - strength(n) * chartH;
            path.reset();
            path.moveTo(x0, base);
            path.cubicTo(x0 + (xc - x0) * 0.4f, peak, xc - (xc - x0) * 0.4f, peak, xc, peak);
            path.cubicTo(xc + (x1 - xc) * 0.4f, peak, x1 - (x1 - xc) * 0.4f, peak, x1, base);
            int rgb = n.color();
            fill.setColor(RadarView.withAlpha(rgb, 45));
            stroke.setColor(rgb);
            c.drawPath(path, fill);
            c.drawPath(path, stroke);
            text.setColor(n.connected ? Color.rgb(250, 199, 117) : rgb);
            String name = n.name.length() > 14 ? n.name.substring(0, 13) + "…" : n.name;
            c.drawText(name, xc, peak - 4 * density, text);
        }
        text.setColor(Color.argb(200, 159, 225, 203));
        if (!any) c.drawText("No 2.4 GHz networks found", (l + r) / 2f, (chartTop + base) / 2f, text);
    }

    private void draw5(Canvas c, float l, float r, float t, float b) {
        title.setTextAlign(Paint.Align.LEFT);
        c.drawText("5 / 6 GHz channels", l, t, title);
        float chartTop = t + 14 * density, base = b - 14 * density;
        float chartH = base - chartTop;

        // channel -> networks on it
        TreeMap<Integer, List<WifiNet>> byCh = new TreeMap<>();
        for (WifiNet n : nets) {
            if ("2.4 GHz".equals(n.band) || n.channel <= 0) continue;
            int key = "6 GHz".equals(n.band) ? 1000 + n.channel : n.channel;
            List<WifiNet> list = byCh.get(key);
            if (list == null) {
                list = new ArrayList<>();
                byCh.put(key, list);
            }
            list.add(n);
        }

        c.drawLine(l, base, r, base, axis);
        text.setTextAlign(Paint.Align.CENTER);
        if (byCh.isEmpty()) {
            c.drawText("No 5 GHz or 6 GHz networks found", (l + r) / 2f, (chartTop + base) / 2f, text);
            return;
        }

        int count = byCh.size();
        float slot = (r - l) / count;
        float barW = Math.min(slot * 0.6f, 28 * density);
        int i = 0;
        for (Integer key : byCh.keySet()) {
            List<WifiNet> list = byCh.get(key);
            float xc = l + slot * (i + 0.5f);
            // stack each network's strength as a segment of the bar
            float y = base;
            for (WifiNet n : list) {
                float segH = Math.max(4 * density, strength(n) * chartH / Math.max(1, list.size()));
                fill.setColor(RadarView.withAlpha(n.color(), 170));
                c.drawRect(xc - barW / 2f, y - segH, xc + barW / 2f, y - 1, fill);
                y -= segH;
            }
            text.setColor(Color.argb(200, 159, 225, 203));
            String lbl = key >= 1000 ? "6G" + (key - 1000) : String.valueOf(key);
            c.drawText(lbl, xc, base + 14 * density, text);
            c.drawText(list.size() + "", xc, y - 4 * density, text);
            i++;
        }
    }

    private int best24() {
        int best = GOOD_24[0];
        float bestScore = Float.MAX_VALUE;
        for (int ch : GOOD_24) {
            float score = 0;
            for (WifiNet n : nets) {
                if (!"2.4 GHz".equals(n.band)) continue;
                int d = Math.abs(n.channel - ch);
                if (d < 5) score += (n.level + 100f) * (1f - d / 5f);
            }
            if (score < bestScore) {
                bestScore = score;
                best = ch;
            }
        }
        return best;
    }

    private int best5() {
        int best = GOOD_5[0];
        float bestScore = Float.MAX_VALUE;
        for (int ch : GOOD_5) {
            float score = 0;
            for (WifiNet n : nets) {
                if (!"5 GHz".equals(n.band)) continue;
                int d = Math.abs(n.channel - ch);
                if (d < 4) score += (n.level + 100f) * (1f - d / 4f);
            }
            if (score < bestScore) {
                bestScore = score;
                best = ch;
            }
        }
        return best;
    }
}
