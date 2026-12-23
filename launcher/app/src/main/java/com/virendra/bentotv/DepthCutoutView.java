package com.virendra.bentotv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;

/**
 * Procedural depth-effect foreground silhouette (celestial moon, mountain crests, and atmospheric rim glow).
 * Renders layered subject geometry that overlaps large iOS-style lock screen clock digits,
 * creating an authentic depth effect at 60fps with zero bitmap overhead.
 */
public class DepthCutoutView extends View {

    private final Paint moonPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint moonGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint backRidgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mainRidgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mistPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path backRidgePath = new Path();
    private final Path mainRidgePath = new Path();
    private final Path rimPath = new Path();

    private int width = 0;
    private int height = 0;

    public DepthCutoutView(Context context) {
        super(context);
        init();
    }

    public DepthCutoutView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public DepthCutoutView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        rimGlowPaint.setStyle(Paint.Style.STROKE);
        rimGlowPaint.setStrokeWidth(3.0f);
        rimGlowPaint.setColor(0x8CFFFFFF);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        width = w;
        height = h;
        if (w <= 0 || h <= 0) return;

        // Luminous celestial moon disc in the night sky
        moonGlowPaint.setShader(new RadialGradient(
                w * 0.72f, h * 0.28f, w * 0.11f,
                new int[]{0x66FFF8E7, 0x22FFD54F, 0x00000000},
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP));
        moonPaint.setColor(0xFAFFFDE8);

        // Background ridge: soft indigo/slate
        backRidgePaint.setShader(new LinearGradient(
                0, h * 0.45f, 0, h,
                new int[]{0xCC111827, 0xEE0A0F1D, 0xFF05070D},
                new float[]{0f, 0.4f, 1f},
                Shader.TileMode.CLAMP));

        // Foreground mountain ridge: deep midnight slate
        mainRidgePaint.setShader(new LinearGradient(
                0, h * 0.40f, 0, h,
                new int[]{0xFF0E1320, 0xFF080B12, 0xFF030508},
                new float[]{0f, 0.35f, 1f},
                Shader.TileMode.CLAMP));

        // Atmospheric bottom mist
        mistPaint.setShader(new LinearGradient(
                0, h * 0.70f, 0, h,
                new int[]{0x00000000, 0x660B0F1A, 0xCC05070B},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));

        rebuildPaths(w, h);
    }

    private void rebuildPaths(int w, int h) {
        // Back ridge path: undulating distant crests
        backRidgePath.reset();
        backRidgePath.moveTo(0, h * 0.62f);
        backRidgePath.cubicTo(w * 0.15f, h * 0.52f, w * 0.28f, h * 0.50f, w * 0.42f, h * 0.58f);
        backRidgePath.cubicTo(w * 0.55f, h * 0.64f, w * 0.68f, h * 0.48f, w * 0.82f, h * 0.54f);
        backRidgePath.lineTo(w, h * 0.60f);
        backRidgePath.lineTo(w, h);
        backRidgePath.lineTo(0, h);
        backRidgePath.close();

        // Main foreground ridge: bold mountain peak positioned at center (w*0.50, h*0.44)
        // This peak realistically overlaps the lower third of the 160sp clock numerals!
        mainRidgePath.reset();
        mainRidgePath.moveTo(0, h * 0.72f);
        mainRidgePath.lineTo(w * 0.18f, h * 0.62f);
        mainRidgePath.lineTo(w * 0.32f, h * 0.54f);
        mainRidgePath.lineTo(w * 0.50f, h * 0.42f); // Primary dramatic summit overlapping clock
        mainRidgePath.lineTo(w * 0.66f, h * 0.53f);
        mainRidgePath.lineTo(w * 0.78f, h * 0.49f); // Secondary shoulder
        mainRidgePath.lineTo(w * 0.90f, h * 0.59f);
        mainRidgePath.lineTo(w, h * 0.66f);
        mainRidgePath.lineTo(w, h);
        mainRidgePath.lineTo(0, h);
        mainRidgePath.close();

        // Rim light along the main crest to accentuate depth separation
        rimPath.reset();
        rimPath.moveTo(0, h * 0.72f);
        rimPath.lineTo(w * 0.18f, h * 0.62f);
        rimPath.lineTo(w * 0.32f, h * 0.54f);
        rimPath.lineTo(w * 0.50f, h * 0.42f);
        rimPath.lineTo(w * 0.66f, h * 0.53f);
        rimPath.lineTo(w * 0.78f, h * 0.49f);
        rimPath.lineTo(w * 0.90f, h * 0.59f);
        rimPath.lineTo(w, h * 0.66f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (width <= 0 || height <= 0) return;

        // 1. Draw celestial moon disc & halo in the sky
        canvas.drawCircle(width * 0.72f, height * 0.28f, width * 0.11f, moonGlowPaint);
        canvas.drawCircle(width * 0.72f, height * 0.28f, width * 0.038f, moonPaint);

        // 2. Draw distant mountain layer
        canvas.drawPath(backRidgePath, backRidgePaint);

        // 3. Draw foreground overlapping summit
        canvas.drawPath(mainRidgePath, mainRidgePaint);

        // 4. Draw luminous crest rim light (creates authentic depth edge)
        canvas.drawPath(rimPath, rimGlowPaint);

        // 5. Subtle atmospheric mist at base
        canvas.drawRect(0, height * 0.70f, width, height, mistPaint);
    }
}
