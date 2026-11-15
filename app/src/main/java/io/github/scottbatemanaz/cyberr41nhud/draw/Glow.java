package io.github.scottbatemanaz.cyberr41nhud.draw;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;

/**
 * Neon bloom, drawn once into bitmaps (software canvas) so frames only blit. Blur on every frame is
 * what makes neon stutter on a TV SoC; here it is never per frame.
 */
public final class Glow {
    private Glow() {}

    /** Draws a path's outline twice: a blurred halo, then the crisp line. */
    public static void stroke(Canvas c, Path p, int colour, float width, float radius) {
        Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
        halo.setStyle(Paint.Style.STROKE);
        halo.setStrokeWidth(width * 1.6f);
        halo.setColor(colour);
        halo.setStrokeJoin(Paint.Join.ROUND);
        halo.setStrokeCap(Paint.Cap.ROUND);
        if (radius > 0) {   // one soft pass: the thin line should read, not the bloom
            halo.setMaskFilter(new BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL));
            halo.setAlpha(Color.alpha(colour) * 3 / 4);
            c.drawPath(p, halo);
        }
        Paint line = new Paint(halo);
        line.setMaskFilter(null);
        line.setStrokeWidth(width);
        c.drawPath(p, line);
    }

    /** Text with a blurred halo under it. */
    public static void text(Canvas c, String s, float x, float y, Paint base, float radius) {
        if (radius > 0) {
            Paint halo = new Paint(base);
            halo.setMaskFilter(new BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL));
            halo.setAlpha(base.getAlpha() * 3 / 4);
            c.drawText(s, x, y, halo);
        }
        c.drawText(s, x, y, base);
    }

    /** One glowing character in its own bitmap, centred, so a sign can dim characters one at a time. */
    public static Bitmap glyph(String ch, Typeface tf, float size, int colour, float radius) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(tf);
        p.setTextSize(size);
        p.setColor(colour);
        p.setTextAlign(Paint.Align.CENTER);
        int pad = (int) Math.ceil(radius * 2.5f);
        int w = (int) Math.ceil(Math.max(p.measureText(ch), size)) + pad * 2;
        int h = (int) Math.ceil(size * 1.3f) + pad * 2;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint.FontMetrics fm = p.getFontMetrics();
        float baseline = h / 2f - (fm.ascent + fm.descent) / 2f;
        text(c, ch, w / 2f, baseline, p, radius);
        return b;
    }
}
