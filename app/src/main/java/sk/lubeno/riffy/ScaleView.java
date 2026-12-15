package sk.lubeno.riffy;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/** Low E on the left in portrait, high E at the top in landscape. */
public class ScaleView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int fg;
    private int[] strings = Tunings.strings(0);
    private boolean[] scale = new boolean[12], chord = new boolean[12];
    private int root, from = -1, heard = -1, targetString = -1, targetFret = -1;
    private ScaleSession route;
    private boolean vertical;
    private float gap, step, left, top;
    private int first;

    public ScaleView(Context c, AttributeSet attrs) {
        super(c, attrs);
        fg = Look.color(c, android.R.attr.textColorPrimary);
        paint.setTextAlign(Paint.Align.CENTER);
    }

    void set(int[] tuning, int root, boolean[] scale, int from) {
        strings = tuning;
        this.root = root;
        this.scale = scale;
        this.from = from;
        invalidate();
    }

    void route(ScaleSession path) {
        route = path;
        invalidate();
    }

    void setChord(boolean[] tones) {
        chord = tones;
        invalidate();
    }

    void heard(int midi) {
        if (heard == midi) return;
        heard = midi;
        invalidate();
    }

    void target(int string, int fret) {
        targetString = string;
        targetFret = fret;
        invalidate();
    }

    private float x(int s, int f) {
        return left + (vertical ? s * gap : (f - first) * step);
    }

    private float y(int s, int f) {
        return top + (vertical ? (f - first) * step : (5 - s) * gap);
    }

    private boolean onRoute(int s, int f) {
        if (route == null) return true;
        for (ScaleSession.Note n : route.notes) if (n.string == s && n.fret == f) return true;
        return false;
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density;
        first = route == null ? Math.max(0, from) : route.notes.get(0).fret;
        int last = route == null ? (from < 0 ? Scales.FRETS : from + 4)
                : route.notes.get(route.notes.size() - 1).fret;
        vertical = h >= w || (last - first <= 8 && w < 1.5f * h);
        left = top = 36 * d;
        float width = w - left - 18 * d, height = h - top - 18 * d;
        if (width <= 0 || height <= 0) return;
        gap = (vertical ? width : height) / 5;
        step = (vertical ? height : width) / (last - first);
        paint.setTextSize(11 * d);
        paint.setStyle(Paint.Style.FILL);
        for (int s = 0; s < 6; s++) {
            paint.setColor(fg);
            c.drawText(Scales.name(strings[s]), vertical ? x(s, first) : 11 * d,
                    vertical ? 13 * d : y(s, first) + 4 * d, paint);
            paint.setColor(Look.alpha(fg, 140));
            paint.setStrokeWidth(d * (2.1f - 0.26f * s));
            c.drawLine(x(s, first), y(s, first), x(s, last), y(s, last), paint);
        }
        for (int f = first; f <= last; f++) {
            paint.setStrokeWidth(d);
            paint.setColor(Look.alpha(fg, 80));
            float dx = vertical ? 0 : -step / 2, dy = vertical ? -step / 2 : 0;
            c.drawLine(x(0, f) + dx, y(0, f) + dy, x(5, f) + dx, y(5, f) + dy, paint);
            paint.setColor(Look.alpha(fg, 200));
            c.drawText(String.valueOf(f), vertical ? 11 * d : x(0, f),
                    vertical ? y(0, f) + 4 * d : 13 * d, paint);
        }
        if (route != null) {
            paint.setStrokeWidth(3 * d);
            paint.setColor(Look.alpha(Look.accent(getContext()), 170));
            for (int i = 1; i < route.notes.size(); i++) {
                ScaleSession.Note a = route.notes.get(i - 1), b = route.notes.get(i);
                c.drawLine(x(a.string, a.fret), y(a.string, a.fret),
                        x(b.string, b.fret), y(b.string, b.fret), paint);
            }
        }
        float radius = Math.min(15 * d, Math.min(step, gap) * 0.42f);
        paint.setTextSize(radius * 0.97f);
        for (int s = 0; s < 6; s++) {
            for (int f = first; f <= last; f++) {
                int midi = strings[s] + f, pc = midi % 12;
                boolean played = midi == heard, goal = s == targetString && f == targetFret;
                if (!onRoute(s, f) || (!scale[pc] && !played)) continue;
                float x = x(s, f), y = y(s, f);
                if (goal || played) {
                    paint.setColor(goal ? 0xFFFFB928 : 0xFF29ECB0);
                    c.drawCircle(x, y, radius + 2 * d, paint);
                }
                paint.setColor(played ? 0xFF39EBA9 : pc == root ? 0xFF61BDFF : chord[pc] ? 0xFFFFCB60 : 0xFFD4D9E2);
                c.drawCircle(x, y, radius, paint);
                paint.setColor(0xFF12131A);
                c.drawText(Scales.name(pc), x, y + radius * 0.35f, paint);
            }
        }
    }
}
