package io.github.scottbatemanaz.cyberr41nhud.draw;

import java.util.Random;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/** Sky and city, drawn once per look. The same seed every time, so the city never rearranges itself. */
public final class Skyline {
    private static final long SEED = 7;
    private static final int[] WINDOW = {0x00F0FF, 0xFF2BD6, 0xFFB000};

    private Skyline() {}

    public static void draw(Canvas c, Palette p) {
        Paint sky = new Paint();
        sky.setShader(new LinearGradient(0, 0, 0, 1080, new int[]{p.skyTop, p.skyMid, p.skyBottom},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 1920, 1080, sky);

        if (p.day) {
            Paint sun = new Paint(Paint.ANTI_ALIAS_FLAG);
            sun.setShader(new RadialGradient(550, 250, 130, new int[]{0xE6FFE6BE, 0x59FFC88C, 0x00FFC88C},
                    new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(550, 250, 130, sun);
        }

        Random r = new Random(SEED);
        Paint b = new Paint();
        if (p.day) {
            b.setColor(p.farBuilding);
            for (float x = 0; x < 1920; ) {
                float w = between(r, 90, 220), h = between(r, 380, 720);
                c.drawRect(x, 1080 - h, x + w, 1080, b);
                x += w + between(r, 10, 40);
            }
        }

        Paint win = new Paint();
        Paint edge = new Paint();
        edge.setColor(p.buildingEdge);
        for (float x = 0; x < 1920; ) {
            float w = between(r, 70, 180), h = between(r, 220, 520), y = 1080 - h;
            b.setColor(p.building);
            c.drawRect(x, y, x + w, 1080, b);
            if (p.buildingEdge != 0) c.drawRect(x, y, x + 6, 1080, edge);
            for (float wy = y + 18; wy < 1060; wy += 22) {
                for (float wx = x + 10; wx < x + w - 10; wx += 16) {
                    if (r.nextFloat() < p.windowChance) {
                        float k = r.nextFloat();
                        int rgb = k < 0.5f ? WINDOW[0] : k < 0.75f ? WINDOW[1] : WINDOW[2];
                        float a = (k < 0.5f ? 0.55f : k < 0.75f ? 0.5f : 0.45f) * p.windowAlpha;
                        win.setColor(((int) (a * 255) << 24) | rgb);
                        c.drawRect(wx, wy, wx + 6, wy + 9, win);
                    }
                }
            }
            x += w + between(r, 4, 20);
        }

        if (p.day) {   // smog: warm light from the sun's side, grey haze pooling at street level
            Paint haze = new Paint(Paint.ANTI_ALIAS_FLAG);
            haze.setShader(new RadialGradient(576, 216, 1100, 0x59FFBE78, 0x00FFBE78, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, 1920, 1080, haze);
            Paint street = new Paint();
            street.setShader(new LinearGradient(0, 430, 0, 1080, 0x00786E64, 0x73786E64, Shader.TileMode.CLAMP));
            c.drawRect(0, 430, 1920, 1080, street);
        }
    }

    private static float between(Random r, float lo, float hi) {
        return lo + r.nextFloat() * (hi - lo);
    }
}
