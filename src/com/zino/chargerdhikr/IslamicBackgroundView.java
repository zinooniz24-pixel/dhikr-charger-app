package com.zino.chargerdhikr;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

/**
 * Deep-green background with a gold geometric Islamic pattern:
 * a repeating grid of eight-point stars (two overlapping squares)
 * and small diamonds, drawn at low alpha so text stays readable.
 */
public class IslamicBackgroundView extends View {

    private final Paint bgPaint = new Paint();
    private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint diamondPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint archPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public IslamicBackgroundView(Context context) {
        super(context);
        starPaint.setStyle(Paint.Style.STROKE);
        starPaint.setStrokeWidth(2.2f);
        starPaint.setColor(Color.argb(46, 212, 175, 55)); // gold, subtle

        diamondPaint.setStyle(Paint.Style.FILL);
        diamondPaint.setColor(Color.argb(38, 212, 175, 55));

        archPaint.setStyle(Paint.Style.STROKE);
        archPaint.setStrokeWidth(3f);
        archPaint.setColor(Color.argb(70, 212, 175, 55));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;

        LinearGradient gradient = new LinearGradient(
                0, 0, 0, h,
                new int[]{0xFF0B3D2A, 0xFF07231A, 0xFF04170F},
                null, Shader.TileMode.CLAMP);
        bgPaint.setShader(gradient);
        canvas.drawRect(0, 0, w, h, bgPaint);

        float step = 150f;
        float r = 52f;
        for (float cy = step / 2; cy < h + step; cy += step) {
            for (float cx = step / 2; cx < w + step; cx += step) {
                drawEightPointStar(canvas, cx, cy, r);
                // small diamond between stars
                drawDiamond(canvas, cx + step / 2, cy + step / 2, 9f);
            }
        }

        // Decorative mihrab-style arch outline near the top.
        float margin = w * 0.08f;
        float top = h * 0.015f;
        float archBottom = h * 0.30f;
        Path arch = new Path();
        arch.moveTo(margin, archBottom);
        arch.lineTo(margin, top + (archBottom - top) * 0.45f);
        arch.quadTo(margin, top, w / 2f, top);
        arch.quadTo(w - margin, top, w - margin, top + (archBottom - top) * 0.45f);
        arch.lineTo(w - margin, archBottom);
        canvas.drawPath(arch, archPaint);
    }

    private void drawEightPointStar(Canvas canvas, float cx, float cy, float r) {
        // Square 1
        canvas.drawRect(cx - r * 0.72f, cy - r * 0.72f, cx + r * 0.72f, cy + r * 0.72f, starPaint);
        // Square 2 rotated 45 degrees (diamond outline)
        Path diamond = new Path();
        diamond.moveTo(cx, cy - r);
        diamond.lineTo(cx + r, cy);
        diamond.lineTo(cx, cy + r);
        diamond.lineTo(cx - r, cy);
        diamond.close();
        canvas.drawPath(diamond, starPaint);
        // Center dot
        canvas.drawCircle(cx, cy, 4f, diamondPaint);
    }

    private void drawDiamond(Canvas canvas, float cx, float cy, float r) {
        Path p = new Path();
        p.moveTo(cx, cy - r);
        p.lineTo(cx + r, cy);
        p.lineTo(cx, cy + r);
        p.lineTo(cx - r, cy);
        p.close();
        canvas.drawPath(p, diamondPaint);
    }
}
