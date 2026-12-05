package com.example.radar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

public class RadarView extends View {

    public interface Listener {
        void onNetworkTapped(WifiNet net);
    }

    // Signal range mapped onto the radar: STRONG sits near the centre, WEAK at the edge.
    private static final int STRONG_DBM = -30;
    private static final int WEAK_DBM = -95;

    private static final float TRAIL = 1.1f;
    private static final int TRAIL_STEPS = 40;
    private static final float[] SPEEDS = {1f, 2f, 0.5f};
    private static final float REST_GLOW = 0.45f;
    private static final int AMBER = Color.rgb(250, 199, 117);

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

    private List<WifiNet> nets = new ArrayList<>();
    private String statusText = "";
    private String selected = null;
    private Listener listener;

    private float angle = 0f;
    private boolean running = true;
    private boolean visible = true;
    private int speedIdx = 0;
    private long last = 0;
    private float pulse = 0f;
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

    public void setListener(Listener l) {
        listener = l;
    }

    public void setNetworks(List<WifiNet> list) {
        nets = new ArrayList<>(list);
        invalidate();
    }

    public void setSelected(String name) {
        selected = name;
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

    // ---- Touch --------------------------------------------------------------

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_UP) {
            WifiNet best = null;
            float bestD = 36 * density;
            for (WifiNet n : nets) {
                float d = (float) Math.hypot(e.getX() - n.sx, e.getY() - n.sy);
                if (d < bestD) {
                    bestD = d;
                    best = n;
                }
            }
            if (best != null && listener != null) listener.onNetworkTapped(best);
            performClick();
        }
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    // ---- Mapping ------------------------------------------------------------

    /** Strong signal -> small radius (near centre); weak signal -> near the edge. */
    private static float distFor(float dbm) {
        float t = (STRONG_DBM - dbm) / (float) (STRONG_DBM - WEAK_DBM);
        return Math.max(0.08f, Math.min(0.95f, t));
    }

    // ---- Drawing ------------------------------------------------------------

    @Override
    protected void onDraw(Canvas c) {
        long now = System.nanoTime();
        float dt = last == 0 ? 0f : (now - last) / 1e9f;
        if (dt > 0.1f) dt = 0.1f;
        last = now;
        pulse = (pulse + dt * 2f) % 1f;

        if (running) {
            angle = (float) ((angle + dt * 1.6f * SPEEDS[speedIdx]) % (Math.PI * 2));
        }

        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h * 0.45f;
        float r = Math.min(w * 0.44f, h * 0.33f);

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
        for (WifiNet n : nets) {
            float target = distFor(n.level);
            if (n.dist < 0) n.dist = target;
            n.dist += (target - n.dist) * Math.min(1f, dt * 3f);

            double diff = (angle - n.angle + Math.PI * 2) % (Math.PI * 2);
            if (running && diff < 0.08) n.glow = 1f;
            if (running) n.glow = Math.max(REST_GLOW, n.glow - dt * 0.4f);

            float bx = cx + (float) Math.cos(n.angle) * n.dist * r;
            float by = cy + (float) Math.sin(n.angle) * n.dist * r;
            n.sx = bx;
            n.sy = by;

            float fade = n.misses > 0 ? 0.4f : 1f;      // fading out: not seen in last scan
            int a = (int) (255 * n.glow * fade);
            int rgb = n.color();

            dot.setColor(withAlpha(rgb, a));
            c.drawCircle(bx, by, (n.connected ? 6 : 5) * density, dot);

            if (n.glow > REST_GLOW + 0.01f) {
                ring.setColor(withAlpha(rgb, (int) (a * 0.5f)));
                c.drawCircle(bx, by, (5 + (1 - n.glow) * 14) * density, ring);
            }

            // newly appeared network: expanding rings for a few seconds
            float age = (now - n.bornAt) / 1e9f;
            boolean isNew = age < 5f;
            if (isNew) {
                ring.setColor(withAlpha(rgb, (int) (200 * (1 - pulse))));
                c.drawCircle(bx, by, (8 + pulse * 18) * density, ring);
            }

            // selected / being found: pulsing amber ring
            if (n.name.equals(selected)) {
                ring.setColor(withAlpha(AMBER, (int) (255 * (1 - pulse))));
                ring.setStrokeWidth(2.5f * density);
                c.drawCircle(bx, by, (10 + pulse * 16) * density, ring);
                ring.setStrokeWidth(1.5f * density);
            }

            // name + signal, placed on the outward side of the dot
            boolean right = bx >= cx;
            label.setTextAlign(right ? Paint.Align.LEFT : Paint.Align.RIGHT);
            small.setTextAlign(right ? Paint.Align.LEFT : Paint.Align.RIGHT);
            float tx = bx + (right ? 9 : -9) * density;
            int nameRgb = n.connected ? AMBER : rgb;
            label.setColor(withAlpha(nameRgb, (int) (Math.max(170, a) * fade)));
            small.setColor(withAlpha(rgb, (int) (Math.max(130, a * 0.8f) * fade)));
            String name = n.name.length() > 18 ? n.name.substring(0, 17) + "…" : n.name;
            if (n.connected) name = "★ " + name;
            c.drawText(name, tx, by + 4 * density, label);
            String sub = Math.round(n.level) + " dBm" + (isNew ? "  NEW" : "");
            c.drawText(sub, tx, by + 16 * density, small);
        }

        // centre dot (you) + outer edge
        dot.setColor(Color.parseColor("#9FE1CB"));
        c.drawCircle(cx, cy, 4 * density, dot);
        grid.setColor(Color.argb(160, 93, 202, 165));
        c.drawCircle(cx, cy, r, grid);

        // status line
        c.drawText(statusText, cx, cy - r - 22 * density, status);

        // colour legend
        drawLegend(c, cx, cy + r + 26 * density);
        small.setTextAlign(Paint.Align.CENTER);
        small.setColor(Color.argb(170, 159, 225, 203));
        c.drawText("Centre = strong · Edge = weak · ★ connected · Tap a dot",
                cx, cy + r + 44 * density, small);

        if (running && visible) postInvalidateOnAnimation();
    }

    private void drawLegend(Canvas c, float cx, float y) {
        String[] names = {"2.4 GHz", "5 GHz", "6 GHz", "Open"};
        int[] colors = {Color.rgb(159, 225, 203), Color.rgb(133, 183, 235),
                Color.rgb(175, 169, 236), Color.rgb(240, 149, 149)};
        small.setTextAlign(Paint.Align.LEFT);
        float gap = 14 * density, dotR = 4 * density;
        float total = 0;
        for (String s : names) total += dotR * 2 + 5 * density + small.measureText(s) + gap;
        total -= gap;
        float x = cx - total / 2f;
        for (int i = 0; i < names.length; i++) {
            dot.setColor(colors[i]);
            c.drawCircle(x + dotR, y - dotR, dotR, dot);
            x += dotR * 2 + 5 * density;
            small.setColor(colors[i]);
            c.drawText(names[i], x, y, small);
            x += small.measureText(names[i]) + gap;
        }
    }

    static int withAlpha(int rgb, int a) {
        return Color.argb(Math.max(0, Math.min(255, a)),
                Color.red(rgb), Color.green(rgb), Color.blue(rgb));
    }
}
