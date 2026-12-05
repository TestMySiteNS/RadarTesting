package com.example.radar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class RadarView extends View {

    /** One WiFi network shown on the radar. */
    public static class Net {
        final String name;
        final int level;          // signal strength in dBm (e.g. -40 strong, -90 weak)
        final boolean connected;

        public Net(String name, int level, boolean connected) {
            this.name = name;
            this.level = level;
            this.connected = connected;
        }
    }

    /** What we draw for each network; keeps animation state between scans. */
    private static class Blip {
        String name;
        float angle;              // fixed per network name so it doesn't jump around
        float dist;               // current distance (0..1 of radius), eased toward target
        float targetDist;
        int level;
        boolean connected;
        float glow;               // 1 right after the sweep passes, fades to a resting level
    }

    // Signal range mapped onto the radar: STRONG sits near the centre, WEAK at the edge.
    private static final int STRONG_DBM = -30;
    private static final int WEAK_DBM = -95;

    private static final float TRAIL = 1.1f;
    private static final int TRAIL_STEPS = 40;
    private static final float[] SPEEDS = {1f, 2f, 0.5f};
    private static final float REST_GLOW = 0.45f;

    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sweep = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint status = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();

    private final Map<String, Blip> blips = new HashMap<>();
    private String statusText = "";

    private float angle = 0f;
    private boolean running = true;
    private boolean visible = true;
    private int speedIdx = 0;
    private long last = 0;
    private final float density;

    public RadarView(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;

        disc.setColor(Color.parseColor("#04201A"));
        grid.setStyle(Paint.Style.STROKE);
        grid.setStrokeWidth(1f * density);
        sweep.setStyle(Paint.Style.FILL);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2.5f * density);
        line.setColor(Color.parseColor("#9FE1CB"));
        dot.setStyle(Paint.Style.FILL);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(1.5f * density);

        label.setTypeface(Typeface.MONOSPACE);
        label.setTextSize(13 * density);
        small.setTypeface(Typeface.MONOSPACE);
        small.setTextSize(10 * density);
        status.setTypeface(Typeface.MONOSPACE);
        status.setTextSize(14 * density);
        status.setColor(Color.parseColor("#9FE1CB"));
        status.setTextAlign(Paint.Align.CENTER);
    }

    // ---- Public API ---------------------------------------------------------

    public void setNetworks(List<Net> nets) {
        Map<String, Blip> next = new HashMap<>();
        for (Net n : nets) {
            Blip b = blips.get(n.name);
            if (b == null) {
                b = new Blip();
                b.name = n.name;
                b.angle = angleFor(n.name);
                b.dist = distFor(n.level);
                b.glow = REST_GLOW;
            }
            b.level = n.level;
            b.connected = n.connected;
            b.targetDist = distFor(n.level);
            next.put(n.name, b);
        }
        blips.clear();
        blips.putAll(next);
        invalidate();
    }

    public void setStatus(String s) {
        statusText = s == null ? "" : s;
        invalidate();
    }

    public boolean toggleRunning() {
        running = !running;
        last = 0;
        invalidate();
        return running;
    }

    public String cycleSpeed() {
        speedIdx = (speedIdx + 1) % SPEEDS.length;
        float s = SPEEDS[speedIdx];
        return (s == (int) s ? String.valueOf((int) s) : String.valueOf(s)) + "x";
    }

    void setVisibleState(boolean v) {
        visible = v;
        last = 0;
        if (v) invalidate();
    }

    // ---- Mapping ------------------------------------------------------------

    /** Strong signal -> small radius (near centre); weak signal -> near the edge. */
    private static float distFor(int dbm) {
        float t = (STRONG_DBM - dbm) / (float) (STRONG_DBM - WEAK_DBM);
        return Math.max(0.08f, Math.min(0.95f, t));
    }

    /** Stable angle from the network name, so each network keeps its direction. */
    private static float angleFor(String name) {
        int h = name.hashCode() * 0x9E3779B1;
        return (float) (((h >>> 8) / (double) (1 << 24)) * Math.PI * 2);
    }

    // ---- Drawing ------------------------------------------------------------

    @Override
    protected void onDraw(Canvas c) {
        long now = System.nanoTime();
        float dt = last == 0 ? 0f : (now - last) / 1e9f;
        if (dt > 0.1f) dt = 0.1f;
        last = now;

        if (running) {
            angle = (float) ((angle + dt * 1.6f * SPEEDS[speedIdx]) % (Math.PI * 2));
        }

        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h * 0.46f;
        float r = Math.min(w * 0.46f, h * 0.38f);

        c.drawCircle(cx, cy, r, disc);

        // rings + crosshair, with dBm labels on each ring
        grid.setColor(Color.argb(90, 93, 202, 165));
        small.setColor(Color.argb(140, 93, 202, 165));
        small.setTextAlign(Paint.Align.LEFT);
        for (int i = 1; i <= 4; i++) {
            float rr = r * i / 4f;
            c.drawCircle(cx, cy, rr, grid);
            int dbm = Math.round(STRONG_DBM - (STRONG_DBM - WEAK_DBM) * (i / 4f));
            c.drawText(dbm + " dBm", cx + 4 * density, cy - rr + 12 * density, small);
        }
        c.drawLine(cx - r, cy, cx + r, cy, grid);
        c.drawLine(cx, cy - r, cx, cy + r, grid);

        // fading sweep trail
        oval.set(cx - r, cy - r, cx + r, cy + r);
        float stepDeg = (float) Math.toDegrees(TRAIL / TRAIL_STEPS);
        float angDeg = (float) Math.toDegrees(angle);
        for (int i = 0; i < TRAIL_STEPS; i++) {
            int alpha = (int) (75 * (1f - i / (float) TRAIL_STEPS));
            sweep.setColor(Color.argb(alpha, 93, 202, 165));
            c.drawArc(oval, angDeg - stepDeg * (i + 1), stepDeg + 0.5f, true, sweep);
        }

        // sweep line
        c.drawLine(cx, cy,
                cx + (float) Math.cos(angle) * r,
                cy + (float) Math.sin(angle) * r, line);

        // networks
        for (Blip b : blips.values()) {
            b.dist += (b.targetDist - b.dist) * Math.min(1f, dt * 3f);

            double diff = (angle - b.angle + Math.PI * 2) % (Math.PI * 2);
            if (running && diff < 0.08) b.glow = 1f;
            if (running) b.glow = Math.max(REST_GLOW, b.glow - dt * 0.4f);

            float bx = cx + (float) Math.cos(b.angle) * b.dist * r;
            float by = cy + (float) Math.sin(b.angle) * b.dist * r;
            int a = (int) (255 * b.glow);

            int rgb = b.connected ? Color.rgb(250, 199, 117) : Color.rgb(159, 225, 203);
            dot.setColor(withAlpha(rgb, a));
            c.drawCircle(bx, by, (b.connected ? 6 : 5) * density, dot);

            if (b.glow > REST_GLOW + 0.01f) {
                ring.setColor(withAlpha(rgb, (int) (a * 0.5f)));
                c.drawCircle(bx, by, (5 + (1 - b.glow) * 14) * density, ring);
            }

            // name + signal, placed on the outward side of the dot
            boolean right = bx >= cx;
            label.setTextAlign(right ? Paint.Align.LEFT : Paint.Align.RIGHT);
            small.setTextAlign(right ? Paint.Align.LEFT : Paint.Align.RIGHT);
            float tx = bx + (right ? 9 : -9) * density;
            label.setColor(withAlpha(rgb, Math.max(170, a)));
            small.setColor(withAlpha(rgb, Math.max(130, (int) (a * 0.8f))));
            String name = b.name.length() > 18 ? b.name.substring(0, 17) + "…" : b.name;
            if (b.connected) name = "★ " + name;
            c.drawText(name, tx, by + 4 * density, label);
            c.drawText(b.level + " dBm", tx, by + 16 * density, small);
        }

        // centre dot (you) + outer edge
        dot.setColor(Color.parseColor("#9FE1CB"));
        c.drawCircle(cx, cy, 4 * density, dot);
        grid.setColor(Color.argb(160, 93, 202, 165));
        c.drawCircle(cx, cy, r, grid);

        // status line and legend
        c.drawText(statusText, cx, cy - r - 22 * density, status);
        small.setTextAlign(Paint.Align.CENTER);
        small.setColor(Color.argb(170, 159, 225, 203));
        c.drawText("Centre = strong signal · Edge = weak · ★ = connected",
                cx, cy + r + 24 * density, small);

        if (running && visible) postInvalidateOnAnimation();
    }

    private static int withAlpha(int rgb, int a) {
        return Color.argb(Math.max(0, Math.min(255, a)),
                Color.red(rgb), Color.green(rgb), Color.blue(rgb));
    }
}
