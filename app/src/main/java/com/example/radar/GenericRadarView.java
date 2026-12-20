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

/** A reusable radar that plots items by strength (0 = far/edge, 1 = strong/centre). */
public class GenericRadarView extends View {

    public interface Listener {
        void onItemTapped(Item item);
    }

    public static class Item {
        public final String id;
        public String label;
        public String sub;
        public float strength;     // 0..1, 1 = near centre
        public int color;
        public boolean highlight;

        public final float angle;
        public float dist = -1f;
        public float glow = 0.45f;
        public float sx = -1000f, sy = -1000f;
        public final long bornAt = System.nanoTime();

        public Item(String id) {
            this.id = id;
            int h = id.hashCode() * 0x9E3779B1;
            this.angle = (float) (((h >>> 8) / (double) (1 << 24)) * Math.PI * 2);
        }
    }

    private static final float TRAIL = 1.1f;
    private static final int TRAIL_STEPS = 40;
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

    private List<Item> items = new ArrayList<>();
    private String statusText = "";
    private String centreLabel = "You";
    private Listener listener;

    private float angle = 0f;
    private float pulse = 0f;
    private long last = 0;
    private boolean visible = true;
    private final float density;

    public GenericRadarView(Context c) {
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

    public void setListener(Listener l) {
        listener = l;
    }

    public void setItems(List<Item> list) {
        items = new ArrayList<>(list);
        invalidate();
    }

    public void setStatus(String s) {
        statusText = s == null ? "" : s;
        invalidate();
    }

    public void setCentreLabel(String s) {
        centreLabel = s;
    }

    public void setVisibleState(boolean v) {
        visible = v;
        last = 0;
        if (v) invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_UP) {
            Item best = null;
            float bestD = 40 * density;
            for (Item it : items) {
                float d = (float) Math.hypot(e.getX() - it.sx, e.getY() - it.sy);
                if (d < bestD) {
                    bestD = d;
                    best = it;
                }
            }
            if (best != null && listener != null) listener.onItemTapped(best);
            performClick();
        }
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    @Override
    protected void onDraw(Canvas c) {
        long now = System.nanoTime();
        float dt = last == 0 ? 0f : (now - last) / 1e9f;
        if (dt > 0.1f) dt = 0.1f;
        last = now;
        pulse = (pulse + dt * 2f) % 1f;
        angle = (float) ((angle + dt * 1.6f) % (Math.PI * 2));

        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h * 0.45f;
        float r = Math.min(w * 0.44f, h * 0.36f);

        c.drawCircle(cx, cy, r, disc);

        grid.setColor(Color.argb(90, 93, 202, 165));
        for (int i = 1; i <= 4; i++) c.drawCircle(cx, cy, r * i / 4f, grid);
        c.drawLine(cx - r, cy, cx + r, cy, grid);
        c.drawLine(cx, cy - r, cx, cy + r, grid);

        oval.set(cx - r, cy - r, cx + r, cy + r);
        float stepDeg = (float) Math.toDegrees(TRAIL / TRAIL_STEPS);
        float angDeg = (float) Math.toDegrees(angle);
        for (int i = 0; i < TRAIL_STEPS; i++) {
            int alpha = (int) (75 * (1f - i / (float) TRAIL_STEPS));
            sweep.setColor(Color.argb(alpha, 93, 202, 165));
            c.drawArc(oval, angDeg - stepDeg * (i + 1), stepDeg + 0.5f, true, sweep);
        }

        c.drawLine(cx, cy, cx + (float) Math.cos(angle) * r, cy + (float) Math.sin(angle) * r, line);

        for (Item it : items) {
            float target = 1f - Math.max(0.08f, Math.min(0.95f, it.strength));
            if (it.dist < 0) it.dist = target;
            it.dist += (target - it.dist) * Math.min(1f, dt * 3f);

            double diff = (angle - it.angle + Math.PI * 2) % (Math.PI * 2);
            if (diff < 0.08) it.glow = 1f;
            it.glow = Math.max(REST_GLOW, it.glow - dt * 0.4f);

            float bx = cx + (float) Math.cos(it.angle) * it.dist * r;
            float by = cy + (float) Math.sin(it.angle) * it.dist * r;
            it.sx = bx;
            it.sy = by;

            int a = (int) (255 * it.glow);
            dot.setColor(withAlpha(it.color, a));
            c.drawCircle(bx, by, (it.highlight ? 6 : 5) * density, dot);

            if (it.glow > REST_GLOW + 0.01f) {
                ring.setColor(withAlpha(it.color, (int) (a * 0.5f)));
                c.drawCircle(bx, by, (5 + (1 - it.glow) * 14) * density, ring);
            }

            float age = (now - it.bornAt) / 1e9f;
            if (age < 4f) {
                ring.setColor(withAlpha(it.color, (int) (200 * (1 - pulse))));
                c.drawCircle(bx, by, (8 + pulse * 18) * density, ring);
            }

            boolean right = bx >= cx;
            label.setTextAlign(right ? Paint.Align.LEFT : Paint.Align.RIGHT);
            small.setTextAlign(right ? Paint.Align.LEFT : Paint.Align.RIGHT);
            float tx = bx + (right ? 9 : -9) * density;
            label.setColor(withAlpha(it.color, Math.max(170, a)));
            small.setColor(withAlpha(it.color, Math.max(130, (int) (a * 0.8f))));
            String name = it.label == null ? "" : it.label;
            if (name.length() > 18) name = name.substring(0, 17) + "…";
            c.drawText(name, tx, by + 4 * density, label);
            if (it.sub != null) c.drawText(it.sub, tx, by + 16 * density, small);
        }

        dot.setColor(Color.parseColor("#9FE1CB"));
        c.drawCircle(cx, cy, 4 * density, dot);
        grid.setColor(Color.argb(160, 93, 202, 165));
        c.drawCircle(cx, cy, r, grid);

        small.setTextAlign(Paint.Align.CENTER);
        small.setColor(Color.argb(200, 159, 225, 203));
        c.drawText(centreLabel, cx, cy + 18 * density, small);

        c.drawText(statusText, cx, cy - r - 22 * density, status);
        small.setColor(Color.argb(170, 159, 225, 203));
        c.drawText("Centre = strong / near · Edge = weak / far · Tap a dot",
                cx, cy + r + 30 * density, small);

        if (visible) postInvalidateOnAnimation();
    }

    static int withAlpha(int rgb, int a) {
        return Color.argb(Math.max(0, Math.min(255, a)),
                Color.red(rgb), Color.green(rgb), Color.blue(rgb));
    }
}
