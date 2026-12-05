package com.example.radar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.util.Random;

public class RadarView extends View {

    private static final int BLIPS = 8;
    private static final float TRAIL = 1.1f;         // radians of fading trail
    private static final int TRAIL_STEPS = 40;
    private static final float[] SPEEDS = {1f, 2f, 0.5f};

    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sweep = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final Random rnd = new Random();

    private final float[] bAng = new float[BLIPS];
    private final float[] bDist = new float[BLIPS];   // 0..1 of radius
    private final float[] bLife = new float[BLIPS];

    private float angle = 0f;
    private boolean running = true;
    private boolean visible = true;
    private int speedIdx = 0;
    private long last = 0;

    public RadarView(Context c) {
        super(c);
        float d = c.getResources().getDisplayMetrics().density;

        disc.setColor(Color.parseColor("#04201A"));
        grid.setStyle(Paint.Style.STROKE);
        grid.setStrokeWidth(1f * d);
        grid.setColor(Color.argb(90, 93, 202, 165));
        sweep.setStyle(Paint.Style.FILL);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2.5f * d);
        line.setColor(Color.parseColor("#9FE1CB"));
        dot.setStyle(Paint.Style.FILL);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(1.5f * d);

        for (int i = 0; i < BLIPS; i++) placeBlip(i);
    }

    private void placeBlip(int i) {
        bAng[i] = (float) (rnd.nextFloat() * Math.PI * 2);
        bDist[i] = 0.15f + rnd.nextFloat() * 0.8f;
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
        float cx = w / 2f, cy = h * 0.45f;
        float r = Math.min(w, h) * 0.44f;
        float density = getResources().getDisplayMetrics().density;

        c.drawCircle(cx, cy, r, disc);

        // rings + crosshair
        for (int i = 1; i <= 4; i++) c.drawCircle(cx, cy, r * i / 4f, grid);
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

        // blips
        for (int i = 0; i < BLIPS; i++) {
            double diff = (angle - bAng[i] + Math.PI * 2) % (Math.PI * 2);
            if (running && diff < 0.06) bLife[i] = 1f;
            if (running) bLife[i] = Math.max(0f, bLife[i] - dt * 0.45f);
            if (bLife[i] > 0f) {
                float bx = cx + (float) Math.cos(bAng[i]) * bDist[i] * r;
                float by = cy + (float) Math.sin(bAng[i]) * bDist[i] * r;
                int a = (int) (255 * bLife[i]);
                dot.setColor(Color.argb(a, 159, 225, 203));
                c.drawCircle(bx, by, 5 * density, dot);
                ring.setColor(Color.argb(a / 2, 159, 225, 203));
                c.drawCircle(bx, by, (5 + (1 - bLife[i]) * 12) * density, ring);
            }
            if (running && rnd.nextFloat() < 0.0015f) placeBlip(i);
        }

        // centre dot + outer edge
        dot.setColor(Color.parseColor("#9FE1CB"));
        c.drawCircle(cx, cy, 4 * density, dot);
        grid.setColor(Color.argb(160, 93, 202, 165));
        c.drawCircle(cx, cy, r, grid);
        grid.setColor(Color.argb(90, 93, 202, 165));

        if (running && visible) postInvalidateOnAnimation();
    }
}
