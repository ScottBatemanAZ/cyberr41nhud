package io.github.scottbatemanaz.cyberr41nhud.draw;

import java.io.IOException;
import java.io.InputStream;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.util.Log;

/**
 * The street behind the HUD: one rendered picture per look. The three sign housings in it are blank
 * on purpose; {@link Signs} lights them, so a change to the sign positions needs a new render.
 */
public final class Backdrop {
    private static final int W = 1920, H = 1080;

    private Backdrop() {}

    /** Always a 1920×1080 bitmap the caller owns; a plain sky if the picture cannot be read. */
    public static Bitmap load(Context c, Palette p) {
        String name = "street/" + (p.day ? "day" : "night") + ".webp";
        try (InputStream in = c.getAssets().open(name)) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inScaled = false;
            Bitmap b = BitmapFactory.decodeStream(in, null, o);
            if (b != null && b.getWidth() == W && b.getHeight() == H) return b;
            if (b != null) b.recycle();
            Log.w("CyberR41nHUD", "unusable picture " + name);
        } catch (IOException e) {
            Log.w("CyberR41nHUD", "missing picture " + name, e);
        }
        return sky(p);
    }

    private static Bitmap sky(Palette p) {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Paint sky = new Paint();
        sky.setShader(new LinearGradient(0, 0, 0, H, new int[]{p.skyTop, p.skyMid, p.skyBottom},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        new Canvas(b).drawRect(0, 0, W, H, sky);
        return b;
    }
}
