package com.example.radar;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

public class MainActivity extends Activity {

    private RadarView radar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#021410"));

        radar = new RadarView(this);
        root.addView(radar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        int pad = dp(24);
        bar.setPadding(pad, pad, pad, pad);

        final Button pause = makeButton("Pause");
        pause.setOnClickListener(v -> {
            boolean running = radar.toggleRunning();
            pause.setText(running ? "Pause" : "Play");
        });

        final Button speed = makeButton("Speed: 1x");
        speed.setOnClickListener(v -> speed.setText("Speed: " + radar.cycleSpeed()));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(52), 1f);
        lp.setMargins(dp(8), 0, dp(8), 0);
        bar.addView(pause, lp);
        bar.addView(speed, new LinearLayout.LayoutParams(lp));

        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        root.addView(bar, barLp);

        setContentView(root);
    }

    private Button makeButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTypeface(Typeface.MONOSPACE);
        b.setTextColor(Color.parseColor("#9FE1CB"));
        b.setBackgroundColor(Color.parseColor("#0A3A2E"));
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onPause() {
        super.onPause();
        radar.setVisibleState(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        radar.setVisibleState(true);
    }
}
