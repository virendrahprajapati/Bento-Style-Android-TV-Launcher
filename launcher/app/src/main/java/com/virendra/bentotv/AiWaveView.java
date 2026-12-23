package com.virendra.bentotv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

/** Lightweight animated floating sine waves for the Bento AI Talk card. */
public final class AiWaveView extends View {
    private final Paint p1 = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint p2 = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint p3 = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path1 = new Path();
    private final Path path2 = new Path();
    private final Path path3 = new Path();
    private final float density;

    private boolean running = true;
    private boolean focused = false;
    private float energy = 0f; // smoothly eases between idle (0) and focused (1)
    private long lastMs = 0L;
    private float phase = 0f;

    public AiWaveView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        initPaint(p1, 1.8f * density);
        initPaint(p2, 1.35f * density);
        initPaint(p3, 1.0f * density);
    }

    private static void initPaint(Paint p, float strokePx) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(strokePx);
    }

    void setActive(boolean active) {
        if (running == active) return;
        running = active;
        lastMs = SystemClock.uptimeMillis();
        if (running && isAttachedToWindow() && getWindowVisibility() == VISIBLE) {
            postInvalidateOnAnimation();
        }
    }

    void setFocusedState(boolean isFocused) {
        this.focused = isFocused;
        if (isAttachedToWindow()) postInvalidateOnAnimation();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0) return;
        p1.setShader(new LinearGradient(0, 0, w, 0,
                new int[]{0x00FFFFFF, 0xE6FFFFFF, 0xE680D8FF, 0x0080D8FF},
                new float[]{0f, 0.25f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        p2.setShader(new LinearGradient(0, 0, w, 0,
                new int[]{0x004DD0E1, 0xAA4DD0E1, 0xAAB388FF, 0x00B388FF},
                new float[]{0f, 0.28f, 0.75f, 1f}, Shader.TileMode.CLAMP));
        p3.setShader(new LinearGradient(0, 0, w, 0,
                new int[]{0x00B3E5FC, 0x66FFFFFF, 0x66E1BEE7, 0x00E1BEE7},
                new float[]{0f, 0.35f, 0.68f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        lastMs = SystemClock.uptimeMillis();
        if (running) postInvalidateOnAnimation();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE && running) {
            lastMs = SystemClock.uptimeMillis();
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        long now = SystemClock.uptimeMillis();
        float dt = lastMs == 0L ? 0.016f : Math.min(0.05f, (now - lastMs) / 1000f);
        lastMs = now;

        float target = focused ? 1f : 0f;
        energy += (target - energy) * Math.min(1f, dt * 6f);
        float speed = 1.9f + energy * 1.8f;
        phase += dt * speed;

        float midY = h * 0.5f;
        float maxAmp = Math.max(2f * density, (h * 0.34f) * (0.72f + energy * 0.38f));

        buildWave(path1, w, midY, maxAmp, 1.85f, phase, 0f);
        buildWave(path2, w, midY, maxAmp * 0.85f, 2.35f, -phase * 0.85f + 1.1f, 0.15f);
        buildWave(path3, w, midY, maxAmp * 0.62f, 3.1f, phase * 1.2f + 2.4f, 0.25f);

        canvas.drawPath(path3, p3);
        canvas.drawPath(path2, p2);
        canvas.drawPath(path1, p1);

        if (running && getWindowVisibility() == VISIBLE) {
            postInvalidateOnAnimation();
        }
    }

    private static void buildWave(Path path, int w, float midY, float amp, float cycles,
                                  float phase, float breatheOffset) {
        path.reset();
        int steps = 28;
        float breathe = 0.86f + 0.14f * (float) Math.sin(phase * 0.65f + breatheOffset);
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            float x = t * w;
            // Smooth fade-to-zero envelope at left & right edges.
            float env = (float) Math.sin(t * Math.PI);
            float y = midY + (float) Math.sin(t * Math.PI * 2f * cycles + phase) * amp * env * breathe;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
    }
}
