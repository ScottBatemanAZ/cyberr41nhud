package io.github.scottbatemanaz.cyberr41nhud.draw;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.Log;

import io.github.scottbatemanaz.cyberr41nhud.Flicker;

/**
 * The three vertical neon signs. Each character is its own pre-glowed bitmap so a single character
 * can die; each sign runs its own Flicker. Kanji stack upright; the Latin sign runs sideways, as
 * vertical text does in a browser.
 */
public final class Signs {
    private static final class Sign {
        final Bitmap[] chars;
        final float x, y, step;
        final boolean sideways;
        final Flicker flicker;

        Sign(Bitmap[] chars, float x, float y, float step, boolean sideways, Flicker f) {
            this.chars = chars;
            this.x = x;
            this.y = y;
            this.step = step;
            this.sideways = sideways;
            this.flicker = f;
        }
    }

    private final List<Sign> signs = new ArrayList<>();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);

    public Signs(Fonts f, Random seed) {
        Typeface cjk = Typeface.DEFAULT_BOLD;
        add("夜市電脳", cjk, 58, Palette.MAGENTA, 1480, 330, 58 * 1.2f, false, seed);
        add("OPEN 24H", f.display, 26, Palette.AMBER, 1580, 360, 0, true, seed);
        add("義体診療", cjk, 44, Palette.CYAN, 1720, 508, 44 * 1.15f, false, seed);
    }

    private void add(String text, Typeface tf, float size, int colour, float x, float y, float step, boolean sideways, Random seed) {
        Paint probe = new Paint();
        probe.setTypeface(tf);
        int[] cps = text.codePoints().toArray();
        Bitmap[] bm = new Bitmap[cps.length];
        for (int i = 0; i < cps.length; i++) {
            String ch = new String(Character.toChars(cps[i]));
            if (!ch.equals(" ") && !probe.hasGlyph(ch)) Log.i("CyberR41nHUD", "no glyph for sign character " + ch);
            bm[i] = Glow.glyph(ch, tf, size, colour, size * 0.14f);
        }
        float s = step;
        if (sideways) {
            Paint m = new Paint();
            m.setTypeface(tf);
            m.setTextSize(size);
            s = m.measureText("M") + size * 0.3f;   // letter-spacing .3em
        }
        signs.add(new Sign(bm, x, y, s, sideways, new Flicker(cps.length, new Random(seed.nextLong()))));
    }

    public void hold() {
        for (Sign s : signs) s.flicker.hold();
    }

    public void draw(Canvas c, long elapsedMs, Palette p) {
        for (Sign s : signs) {
            s.flicker.advance(elapsedMs);
            for (int i = 0; i < s.chars.length; i++) {
                Bitmap b = s.chars[i];
                float a = s.flicker.charAlpha(i) * s.flicker.signAlpha() * p.signAlpha;
                paint.setAlpha((int) (a * 255));
                float cx = s.x, cy = s.y + i * s.step + s.step / 2;
                if (s.sideways) {
                    c.save();
                    c.rotate(90, cx, cy);
                    c.drawBitmap(b, cx - b.getWidth() / 2f, cy - b.getHeight() / 2f, paint);
                    c.restore();
                } else {
                    c.drawBitmap(b, cx - b.getWidth() / 2f, cy - b.getHeight() / 2f, paint);
                }
            }
        }
    }
}
