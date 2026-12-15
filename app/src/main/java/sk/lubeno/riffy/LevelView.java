package sk.lubeno.riffy;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * Ukazovateľ úrovne: zelená do -12 dB, žltá do -3 dB, nad tým červená; pri prebudení
 * červený okraj. Krátko drží najvyššiu hodnotu, aby sa dala prečítať.
 */
public class LevelView extends View {
    static final float GREEN = 48 / 60f, YELLOW = 57 / 60f;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private static class Meter {
        float level, hold;
        long holdAt, clippedAt;

        void update(int peak, long now) {
            double db = peak <= 0 ? -60 : 20 * Math.log10(peak / 32768.0);
            level = (float) Math.max(0, Math.min(1, (db + 60) / 60));
            if (level >= hold || now - holdAt > 1500) {
                hold = level;
                holdAt = now;
            }
            if (peak >= 32700) clippedAt = now;
        }
    }

    private final Meter left = new Meter(), right = new Meter();
    private boolean stereo;

    public LevelView(Context c, AttributeSet a) {
        super(c, a);
    }

    void set(int[] peaks, int max) {
        stereo = peaks.length == 2;
        long now = android.os.SystemClock.elapsedRealtime();
        left.update(stereo ? peaks[0] : max, now);
        if (stereo) right.update(peaks[1], now);
        invalidate();
    }

    void clear() {
        left.level = left.hold = right.level = right.hold = 0;
        left.clippedAt = right.clippedAt = 0;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        float half = getHeight() / 2f;
        if (stereo) {
            drawMeter(c, left, "L", 0, half - d, d);
            drawMeter(c, right, "R", half + d, half - d, d);
        } else {
            drawMeter(c, left, "", 0, getHeight(), d);
        }
    }

    private void drawMeter(Canvas c, Meter meter, String label, float y, float h, float d) {
        float x = stereo ? 16 * d : 0;
        float step = (getWidth() - x) / 40;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF949AA3);
        paint.setTextSize(10 * d);
        c.drawText(label, 0, y + h / 2 + 3.5f * d, paint);
        for (int i = 0; i < 40; i++) {
            float at = i / 40f;
            int color = at >= YELLOW ? 0xFFFF413A : at >= GREEN ? 0xFFFFD54A : 0xFF39DDA0;
            boolean held = meter.hold > 0.02f && i == Math.min(39, (int) (meter.hold * 40));
            paint.setColor(at < meter.level || held ? color : 0x44808080);
            r.set(x + step * i, y, x + step * (i + 1) - d, y + h);
            c.drawRoundRect(r, d, d, paint);
        }
        if (meter.clippedAt > 0 && android.os.SystemClock.elapsedRealtime() - meter.clippedAt < 1500) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2 * d);
            paint.setColor(0xFFFF413A);
            c.drawRect(x, y + d, getWidth() - d, y + h - d, paint);
        }
    }
}
