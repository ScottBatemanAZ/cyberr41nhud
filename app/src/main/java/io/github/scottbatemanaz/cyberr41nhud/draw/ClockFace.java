package io.github.scottbatemanaz.cyberr41nhud.draw;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalTime;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;

import io.github.scottbatemanaz.cyberr41nhud.ClockMath;

/**
 * The glyph-ring clock, drawn from images rendered 1:1 out of the approved mockup (assets/clock/,
 * see docs/superpowers/specs/2026-11-15-info-wall-mockup.html), so the TV shows exactly the clock the
 * owner chose: the face with its markers and glyphs is static; the glyph ring turns backwards once
 * per 90 s, the dashed ring forwards once per 60 s, and each hand turns about its own pivot.
 */
public final class ClockFace {
    public static final float CX = 1086, CY = 420;

    /** An image and the point in it that sits on the clock's centre. */
    private static final class Part {
        final Bitmap bitmap;
        final float px, py;

        Part(Bitmap bitmap, float px, float py) {
            this.bitmap = bitmap;
            this.px = px;
            this.py = py;
        }
    }

    private final Part face, glyphRing, dashRing, hour, minute, second, hub;
    private final Paint filter = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);

    public ClockFace(Context c) {
        face = load(c, "face", 300, 300);
        glyphRing = load(c, "glyph_ring", 340, 340);
        dashRing = load(c, "dash_ring", 300, 300);
        hour = load(c, "hand_hour", 30, 190);
        minute = load(c, "hand_minute", 30, 250);
        second = load(c, "hand_second", 30, 260);
        hub = load(c, "hub", 30, 30);
    }

    private static Part load(Context c, String name, float px, float py) {
        try (InputStream in = c.getAssets().open("clock/" + name + ".png")) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inScaled = false;
            return new Part(BitmapFactory.decodeStream(in, null, o), px, py);
        } catch (IOException e) {
            throw new IllegalStateException("missing clock asset " + name, e);
        }
    }

    /** The face (dial, markers, ticks, cardinal glyphs) into the static front layer. */
    public void drawFace(Canvas c) {
        c.drawBitmap(face.bitmap, CX - face.px, CY - face.py, filter);
    }

    /** Rings and hands; elapsedMs drives the rings, animate=false holds them still. */
    public void draw(Canvas c, LocalTime t, long elapsedMs, boolean animate) {
        turn(c, glyphRing, animate ? -(elapsedMs % 90_000) / 90_000f * 360 : 0);
        turn(c, dashRing, animate ? (elapsedMs % 60_000) / 60_000f * 360 : 0);
        turn(c, hour, (float) ClockMath.hourDeg(t));
        turn(c, minute, (float) ClockMath.minuteDeg(t));
        turn(c, second, (float) ClockMath.secondDeg(t));
        c.drawBitmap(hub.bitmap, CX - hub.px, CY - hub.py, filter);
    }

    private void turn(Canvas c, Part p, float deg) {
        c.save();
        c.rotate(deg, CX, CY);
        c.drawBitmap(p.bitmap, CX - p.px, CY - p.py, filter);
        c.restore();
    }
}
