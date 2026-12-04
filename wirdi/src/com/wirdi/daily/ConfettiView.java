package com.wirdi.daily;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** قصاصات ورقية متساقطة للاحتفال بإتمام أوراد اليوم. */
public class ConfettiView extends View {

    private static final int[] COLORS = {
            0xFF1A7D4D, 0xFFD9A72E, 0xFFE06B6B, 0xFF3E9BFF,
            0xFFFF8A3D, 0xFF35C77E, 0xFF9B59B6, 0xFFFFD166
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Piece> pieces = new ArrayList<>();
    private final Random random = new Random();
    private long lastFrame;
    private boolean spawned;

    private static class Piece {
        float x, y, vx, vy, size, angle, spin;
        int color;
        boolean round;
    }

    public ConfettiView(Context context) {
        super(context);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    private void spawn(int width) {
        pieces.clear();
        int count = 110;
        for (int i = 0; i < count; i++) {
            Piece p = new Piece();
            p.x = random.nextFloat() * Math.max(1, width);
            p.y = -random.nextFloat() * 600f - 40f;
            p.vx = (random.nextFloat() - 0.5f) * 3.2f;
            p.vy = 2.4f + random.nextFloat() * 4.2f;
            p.size = 7f + random.nextFloat() * 8f;
            p.angle = random.nextFloat() * 360f;
            p.spin = (random.nextFloat() - 0.5f) * 12f;
            p.color = COLORS[random.nextInt(COLORS.length)];
            p.round = random.nextBoolean();
            pieces.add(p);
        }
        spawned = true;
        lastFrame = 0;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long now = SystemClock.uptimeMillis();
        if (!spawned) spawn(getWidth());
        float dt = lastFrame == 0 ? 1f : Math.min(3f, (now - lastFrame) / 16.67f);
        lastFrame = now;

        int h = getHeight();
        for (Piece p : pieces) {
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.vy += 0.045f * dt;
            p.angle += p.spin * dt;
            if (p.x < -20) p.x = getWidth() + 20;
            if (p.x > getWidth() + 20) p.x = -20;

            paint.setColor(p.color);
            if (p.round) {
                canvas.drawCircle(p.x, p.y, p.size * 0.42f, paint);
            } else {
                canvas.save();
                canvas.rotate(p.angle, p.x, p.y);
                RectF r = new RectF(p.x - p.size / 2f, p.y - p.size / 4f,
                        p.x + p.size / 2f, p.y + p.size / 4f);
                canvas.drawRoundRect(r, 2f, 2f, paint);
                canvas.restore();
            }
        }

        // إعادة التدوير: القصاصات التي سقطت تعود من الأعلى لتبقى الحركة مستمرة.
        for (Piece p : pieces) {
            if (p.y > h + 30f) {
                p.y = -30f - random.nextFloat() * 120f;
                p.x = random.nextFloat() * Math.max(1, getWidth());
                p.vy = 2.4f + random.nextFloat() * 4.2f;
            }
        }
        if (pieces.size() > 0) postInvalidateOnAnimation();
    }

    /** إيقاف الرسم عند إغلاق النافذة. */
    public void stop() {
        pieces.clear();
        spawned = false;
    }
}
