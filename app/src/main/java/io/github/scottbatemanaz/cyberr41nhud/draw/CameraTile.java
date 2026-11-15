package io.github.scottbatemanaz.cyberr41nhud.draw;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;

import io.github.scottbatemanaz.cyberr41nhud.Snapshot;

/**
 * The camera snapshot inside its brackets. A frame is decoded only when a new one arrives, small
 * (RGB_565, subsampled to the tile), and the previous one is recycled. A failed camera keeps its last
 * frame, dimmed, under SIGNAL LOST.
 */
public final class CameraTile {
    private final RectF box = Panels.CAMERA;
    private byte[] decodedFrom;
    private Bitmap frame;
    private final Paint img = new Paint(Paint.FILTER_BITMAP_FLAG), tag, live, lost, black;

    public CameraTile(Fonts f) {
        tag = new Paint(Paint.ANTI_ALIAS_FLAG);
        tag.setTypeface(f.mono);
        tag.setTextSize(18);
        tag.setLetterSpacing(0.1f);
        tag.setColor(Palette.CYAN);
        tag.setShadowLayer(4, 0, 0, 0xE6000000);
        live = new Paint(tag);
        live.setColor(0xFFFF3B3B);
        live.setTextAlign(Paint.Align.RIGHT);
        lost = new Paint(Paint.ANTI_ALIAS_FLAG);
        lost.setTypeface(f.display);
        lost.setTextSize(30);
        lost.setLetterSpacing(0.3f);
        lost.setColor(Palette.MAGENTA);
        lost.setTextAlign(Paint.Align.CENTER);
        lost.setShadowLayer(6, 0, 0, Palette.MAGENTA);
        black = new Paint();
        black.setColor(0xFF020406);
    }

    public void draw(Canvas c, byte[] jpeg, boolean ok, int number, String name, long elapsedMs) {
        if (jpeg != decodedFrom) {
            decodedFrom = jpeg;
            Bitmap old = frame;
            frame = jpeg.length == 0 ? null : Snapshot.decode(jpeg, (int) box.width(), (int) box.height());
            if (old != null && old != frame) old.recycle();
        }
        c.drawRect(box, black);
        if (frame != null) {
            img.setAlpha(ok ? 255 : 90);
            c.drawBitmap(frame, centreCrop(frame), box, img);
        }
        if (name.isEmpty()) {
            c.drawText("NO CAMERAS", box.centerX(), box.centerY() + 10, lost);
            return;
        }
        c.drawText(String.format(java.util.Locale.US, "OPTIC %02d · %s", number, name), box.left + 14, box.top + 30, tag);
        if (frame == null) {
            c.drawText("NO SIGNAL", box.centerX(), box.centerY() + 10, lost);
        } else if (!ok) {
            c.drawText("SIGNAL LOST", box.centerX(), box.centerY() + 10, lost);
        } else {
            c.drawText((elapsedMs / 600) % 2 == 0 ? "● LIVE" : "  LIVE", box.right - 14, box.top + 30, live);
        }
    }

    private Rect centreCrop(Bitmap b) {
        float want = box.width() / box.height(), have = (float) b.getWidth() / b.getHeight();
        if (have > want) {
            int w = Math.round(b.getHeight() * want), x = (b.getWidth() - w) / 2;
            return new Rect(x, 0, x + w, b.getHeight());
        }
        int h = Math.round(b.getWidth() / want), y = (b.getHeight() - h) / 2;
        return new Rect(0, y, b.getWidth(), y + h);
    }
}
