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

/** Small line chart of a network's recent signal readings. */
public class SignalGraphView extends View {

    private static final float MIN_DBM = -100f, MAX_DBM = -20f;

    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lineP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float density;
    private List<Float> data = new ArrayList<>();
    private int color = Color.rgb(159, 225, 203);

    public SignalGraphView(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        grid.setColor(Color.argb(70, 93, 202, 165));
        grid.setStrokeWidth(1 * density);
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextSize(9 * density);
        text.setColor(Color.argb(160, 159, 225, 203));
        lineP.setStyle(Paint.Style.STROKE);
        lineP.setStrokeWidth(2 * density);
    }

    public void setData(List<Float> d, int rgb) {
        data = new ArrayList<>(d);
        color = rgb;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float l = 34 * density, r = w - 4 * density, t = 6 * density, b = h - 6 * density;

        int[] marks = {-30, -50, -70, -90};
        for (int m : marks) {
            float y = yFor(m, t, b);
            c.drawLine(l, y, r, y, grid);
            c.drawText(String.valueOf(m), 2 * density, y + 3 * density, text);
        }

        if (data.size() < 2) {
            c.drawText("Collecting readings…", l + 8 * density, (t + b) / 2f, text);
            return;
        }
        path.reset();
        int n = data.size();
        float step = (r - l) / (WifiNet.MAX_HISTORY - 1);
        float x0 = r - step * (n - 1);
        for (int i = 0; i < n; i++) {
            float x = x0 + step * i;
            float y = yFor(data.get(i), t, b);
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        lineP.setColor(color);
        c.drawPath(path, lineP);
    }

    private static float yFor(float dbm, float t, float b) {
        float v = Math.max(MIN_DBM, Math.min(MAX_DBM, dbm));
        return b - (v - MIN_DBM) / (MAX_DBM - MIN_DBM) * (b - t);
    }
}
