package io.github.scottbatemanaz.cyberr41nhud.draw;

import java.util.Random;

import android.graphics.Canvas;
import android.graphics.Paint;

import io.github.scottbatemanaz.cyberr41nhud.Weather;

/**
 * Rain that follows the real weather: nothing when it is dry, then drizzle up to a downpour; snow
 * drifts instead of falling. In a "deep" palette fast drops are the near ones: longer, thicker and brighter, so the rain
 * has depth and still reads against a lit street. Fewer streaks by day. Positions advance with real
 * elapsed time, so a slow frame never makes the rain lurch.
 */
public final class Rain {
    private static final int MAX = 400, MIN = 60, SNOW_MIN = 80, SNOW_MAX = 260;
    private final float[] x = new float[MAX], y = new float[MAX], v = new float[MAX];
    private final Random r = new Random(11);
    private final Paint streak = new Paint(Paint.ANTI_ALIAS_FLAG), flake = new Paint(Paint.ANTI_ALIAS_FLAG);

    public Rain() {
        for (int i = 0; i < MAX; i++) {
            x[i] = r.nextFloat() * 2000;
            y[i] = r.nextFloat() * 1080;
            v[i] = 0.6f + r.nextFloat();
        }
        flake.setColor(0xA0E6F0FF);
    }

    /** How many drops for this weather and look. */
    public static int count(Weather.Precip kind, float level, Palette p) {
        if (kind == Weather.Precip.NONE) return 0;
        float base = kind == Weather.Precip.SNOW ? (p.deepRain ? SNOW_MIN + (SNOW_MAX - SNOW_MIN) * level : 160) : MIN + (MAX - MIN) * level;
        return Math.max(20, Math.round(base * p.rainFactor));
    }

    public void draw(Canvas c, Weather.Precip kind, float level, Palette p, float dtMs, boolean animate) {
        int n = count(kind, level, p);
        boolean snow = kind == Weather.Precip.SNOW;
        float frame = animate ? dtMs / (1000f / 60f) : 0;   // speeds below are per 60 fps frame
        streak.setColor(p.rain);
        int alpha = p.rain >>> 24;
        for (int i = 0; i < n; i++) {
            if (snow) {
                c.drawCircle(x[i], y[i], 2 + (i % 3) * 0.6f, flake);
                y[i] += 2.2f * v[i] * frame;
                x[i] += (float) Math.sin((y[i] + i * 37) / 80f) * 0.6f * frame;
            } else {
                float near = v[i] - 0.6f;   // 0 far, 1 near
                float len = p.deepRain ? 26 + near * 46 : 34;
                streak.setStrokeWidth(p.deepRain ? 1.1f + near * 1.3f : 1.2f);
                if (p.deepRain) streak.setAlpha((int) (alpha * (1 + near * 1.7f)));
                c.drawLine(x[i], y[i], x[i] - (p.deepRain ? len * 0.09f : 4), y[i] + len, streak);
                y[i] += 18 * v[i] * frame;
                x[i] -= 18 * v[i] * 0.08f * frame;
            }
            if (y[i] > 1080) {
                y[i] = -72;
                x[i] = r.nextFloat() * 2000;
            }
        }
    }
}
