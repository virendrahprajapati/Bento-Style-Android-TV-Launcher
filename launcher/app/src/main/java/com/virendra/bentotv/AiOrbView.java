package com.virendra.bentotv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

/** Lightweight animated frosted 3D AI orb with breathing halo and orbiting rings. */
public final class AiOrbView extends View {
    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint spherePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring1Paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring2Paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final float density;

    private boolean running = true;
    private boolean focused = false;
    private float energy = 0f;
    private long lastMs = 0L;
    private float angle = 0f;
    private float pulse = 0f;
    private float sphereR = 0f;

    public AiOrbView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        ring1Paint.setStyle(Paint.Style.STROKE);
        ring1Paint.setStrokeWidth(1.25f * density);
        ring1Paint.setColor(0x88B3E5FC);

        ring2Paint.setStyle(Paint.Style.STROKE);
        ring2Paint.setStrokeWidth(1.0f * density);
        ring2Paint.setColor(0x66D1C4E9);

        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(0xFFFFFFFF);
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
        float minDim = Math.min(w, h);
        if (minDim <= 0) return;
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        sphereR = minDim * 0.31f;

        haloPaint.setShader(new RadialGradient(cx, cy, minDim * 0.5f,
                new int[]{0x5580D8FF, 0x26B388FF, 0x00000000},
                new float[]{0.35f, 0.72f, 1f}, Shader.TileMode.CLAMP));

        spherePaint.setShader(new RadialGradient(cx - sphereR * 0.32f, cy - sphereR * 0.32f, sphereR * 1.48f,
                new int[]{0xFFFFFFFF, 0xFFD9ECFF, 0xFF8AA2BA, 0xFF3E4C5E},
                new float[]{0f, 0.32f, 0.72f, 1f}, Shader.TileMode.CLAMP));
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
        if (w <= 0 || h <= 0 || sphereR <= 0) return;

        long now = SystemClock.uptimeMillis();
        float dt = lastMs == 0L ? 0.016f : Math.min(0.05f, (now - lastMs) / 1000f);
        lastMs = now;

        float target = focused ? 1f : 0f;
        energy += (target - energy) * Math.min(1f, dt * 6f);
        angle += dt * (28f + energy * 42f); // degrees per second
        pulse += dt * (1.8f + energy * 1.4f);

        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float breath = 1f + 0.05f * (float) Math.sin(pulse) + energy * 0.06f;

        // 1. Soft breathing aura
        haloPaint.setAlpha((int) ((155 + 75 * energy) * (0.85f + 0.15f * Math.sin(pulse))));
        canvas.save();
        canvas.scale(breath, breath, cx, cy);
        canvas.drawCircle(cx, cy, Math.min(w, h) * 0.49f, haloPaint);
        canvas.restore();

        // 2. Back orbit ring
        float rx = sphereR * 1.48f;
        float ry = sphereR * 0.52f;
        ring1Paint.setAlpha((int) (115 + 100 * energy));
        ring2Paint.setAlpha((int) (90 + 95 * energy));

        canvas.save();
        canvas.rotate(-24f + (float) Math.sin(pulse * 0.5f) * 6f, cx, cy);
        oval.set(cx - rx, cy - ry, cx + rx, cy + ry);
        canvas.drawOval(oval, ring2Paint);
        canvas.restore();

        // 3. Central glowing frosted sphere
        canvas.save();
        float sphereScale = 1f + 0.03f * (float) Math.sin(pulse) + energy * 0.05f;
        canvas.scale(sphereScale, sphereScale, cx, cy);
        canvas.drawCircle(cx, cy, sphereR, spherePaint);
        canvas.restore();

        // 4. Primary tilted rotating ring + traveling sparkle node
        float tilt = 18f + (float) Math.cos(pulse * 0.6f) * 7f;
        double rad = Math.toRadians(angle);
        float dx = (float) Math.cos(rad) * rx;
        float dy = (float) Math.sin(rad) * ry;

        canvas.save();
        canvas.rotate(tilt, cx, cy);
        oval.set(cx - rx, cy - ry, cx + rx, cy + ry);
        canvas.drawOval(oval, ring1Paint);
        dotPaint.setAlpha((int) (210 + 45 * energy));
        canvas.drawCircle(cx + dx, cy + dy, (2.2f + energy * 0.8f) * density, dotPaint);
        canvas.restore();

        if (running && getWindowVisibility() == VISIBLE) {
            postInvalidateOnAnimation();
        }
    }
}
