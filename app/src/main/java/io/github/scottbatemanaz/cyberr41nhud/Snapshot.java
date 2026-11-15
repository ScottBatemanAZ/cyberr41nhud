package io.github.scottbatemanaz.cyberr41nhud;

import java.util.Random;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

/** Camera snapshot helpers. Only decode() touches Android; the rest runs in unit tests. */
public final class Snapshot {
    private Snapshot() {}

    /** A JPEG starts FF D8 FF; anything else (Reolink's JSON error, an HTML login page) is not a frame. */
    public static boolean looksLikeJpeg(byte[] b) {
        return b != null && b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    /** Largest power of two that still leaves the decoded picture at least the tile's size. */
    public static int sampleSize(int srcW, int srcH, int dstW, int dstH) {
        int s = 1;
        while (srcW / (s * 2) >= dstW && srcH / (s * 2) >= dstH) s *= 2;
        return s;
    }

    /** Replaces "__RS__" with a random token so no cache between us and the camera returns an old frame. */
    public static String withNonce(String url, Random r) {
        if (!url.contains("__RS__")) return url;
        return url.replace("__RS__", Long.toHexString(r.nextLong() & Long.MAX_VALUE));
    }

    public static int nextIndex(int current, int count) {
        return count <= 0 ? 0 : (current + 1) % count;
    }

    /** Decodes small (RGB_565, subsampled to the tile) so a 4K camera never costs 4K of memory. */
    public static Bitmap decode(byte[] jpeg, int dstW, int dstH) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, o);
        if (o.outWidth <= 0 || o.outHeight <= 0) return null;
        BitmapFactory.Options d = new BitmapFactory.Options();
        d.inSampleSize = sampleSize(o.outWidth, o.outHeight, dstW, dstH);
        d.inPreferredConfig = Bitmap.Config.RGB_565;
        return BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, d);
    }
}
