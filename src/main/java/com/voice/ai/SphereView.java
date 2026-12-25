package com.voice.ai;

import android.content.Context;
import android.graphics.*;
import android.view.*;

public class SphereView extends View {
    static final int N = 2200;
    final float[][] dots = new float[N][3];
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final GestureDetector touch;
    float yaw, pitch, spinX = 0.004f, spinY;

    public SphereView(Context c, Runnable tap, Runnable hold) {
        super(c);
        for (int i = 0; i < N; i++) {
            double y = 1 - 2.0 * i / (N - 1), r = Math.sqrt(1 - y * y), a = i * 2.39996;
            dots[i] = new float[]{(float) (Math.cos(a) * r), (float) y, (float) (Math.sin(a) * r)};
        }
        touch = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            public boolean onDown(MotionEvent e) { spinX = spinY = 0; return true; }
            public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                spinX = -dx * 0.005f; spinY = dy * 0.005f;
                yaw += spinX; pitch += spinY;
                spinX *= 0.5f; spinY *= 0.5f;
                return true;
            }
            public boolean onSingleTapUp(MotionEvent e) { tap.run(); return true; }
            public void onLongPress(MotionEvent e) { hold.run(); }
        });
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        touch.onTouchEvent(e);
        if (e.getAction() == MotionEvent.ACTION_UP && Math.abs(spinX) < 0.004f) spinX = 0.004f;
        return true;
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), cx = w / 2, cy = getHeight() / 2f, R = w * 0.33f;
        c.drawColor(0xFFFFF0EA);

        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(cx, cy, R * 1.4f,
            new int[]{0xFFF3C4D6, 0x99E6C3E8, 0x00FFF0EA}, new float[]{0.6f, 0.8f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, R * 1.4f, p);
        p.setShader(new RadialGradient(cx, cy, R, 0xFFEDEBF0, 0xFFFBE7E8, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, R, p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w * 0.004f);
        float turn = (System.currentTimeMillis() % 12000) * 0.03f;
        for (int k = 0; k < 2; k++) {
            float s = R * (1.2f + k * 0.1f);
            p.setColor(k == 0 ? 0xAAB57BD9 : 0x66E98BA8);
            c.drawArc(cx - s, cy - s, cx + s, cy + s, turn + k * 70, 110, false, p);
            c.drawArc(cx - s, cy - s, cx + s, cy + s, turn + 180 + k * 70, 80, false, p);
        }

        p.setStyle(Paint.Style.FILL);
        double sy = Math.sin(yaw), ky = Math.cos(yaw), sp = Math.sin(pitch), kp = Math.cos(pitch);
        for (float[] d : dots) {
            double x = d[0] * ky + d[2] * sy, z = d[2] * ky - d[0] * sy;
            double y = d[1] * kp - z * sp, depth = d[1] * sp + z * kp;
            float mix = (float) Math.max(0, Math.min(1, (x + y + 1) / 2));
            int alpha = (int) (depth > 0 ? 130 + 110 * depth : 80);
            p.setColor(Color.argb(alpha, (int) (240 - 80 * mix), 70, (int) (90 + 80 * mix)));
            c.drawCircle(cx + (float) x * R, cy + (float) y * R, w * (0.0025f + 0.0015f * (float) Math.max(0, depth)), p);
        }

        yaw += spinX; pitch += spinY;
        spinY *= 0.95f;
        postInvalidateOnAnimation();
    }
}
