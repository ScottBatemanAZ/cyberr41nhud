package io.github.scottbatemanaz.cyberr41nhud.draw;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import android.os.SystemClock;
import android.util.Log;

import io.github.scottbatemanaz.cyberr41nhud.Flicker;
import io.github.scottbatemanaz.cyberr41nhud.Weather;

/**
 * Neo-Seattle, behind the HUD. The city itself was path-traced once (see art/) into a night plate, a
 * day plate and one plate per light, so a sign that fails takes its glow and its reflection with it.
 * The GPU adds them up each frame and puts the moving things on top: rain, air traffic, steam,
 * searchlights and lightning. A TV GPU that cannot keep up gets a smaller surface, not a slower city.
 */
public final class City extends GLSurfaceView implements GLSurfaceView.Renderer {
    private static final String TAG = "CyberR41nHUD";
    private static final long DAY_FADE_MS = 4_000, OPEN_MS = 1_800;
    /** Surface heights to fall back through, and the GPU time that triggers it (the budget is 33 ms). */
    private static final int[] HEIGHTS = {1080, 810, 648};
    private static final float TOO_SLOW_MS = 24;
    private static volatile int step;   // kept for the life of the process, so a slow TV is measured once

    /** Air lanes: distance m, y at the left and right edge, speed px/s (negative = leftwards), half car length px, cars. */
    private static final float[][] LANES = {
            {900, 442, 430, 24, 5.2f, 9}, {900, 470, 462, -29, 5.2f, 9},
            {300, 206, 240, 62, 13, 4}, {300, 292, 254, -70, 13, 4},
            {158, 588, 548, -112, 22, 3}, {100, 92, 34, 230, 38, 1}};
    private static final float[][] LANE_COLOURS = {{.45f, .16f, 1f}, {.2f, .7f, 1f}, {1f, .2f, .7f}, {1f, .55f, .15f}};
    /** Roof vents that steam, and warning lamps on the cranes and masts: x, y in design pixels. */
    private static final float[][] VENTS = {{157, 742}, {459, 756}, {1786, 738}}, LAMPS = {{862, 254, 420}, {574, 291, 420}, {499, 252, 240}, {1051, 228, 420}};

    private final Context app;
    private final Flicker[] signs;
    private final float[][] chars = {new float[4], new float[8], new float[4]};
    /** Wheel light: violet, pink, ice. Each is about as bright as the next. */
    private static final float[][] WHEELS = {{1.05f, .52f, 2.9f}, {1.9f, .38f, 1.5f}, {.60f, .92f, 2.2f}};
    private final int[] tex = new int[6];
    private final int[] vao = new int[1];
    private Program city, rain, sprite;
    private boolean ready, hasDay;
    private long lastMs, openedMs = -1, seconds0 = -1;
    private float day = -1;
    private long flashAt = -1;
    private final Random storm = new Random();
    private int timed;
    private float spentMs;

    private volatile Palette look = Palette.CITY_NIGHT;
    private volatile Weather.Precip precip = Weather.Precip.DRIZZLE;
    private volatile float level;
    private volatile boolean animate = true;

    public City(Context c) {
        super(c);
        app = c.getApplicationContext();
        Random seed = new Random();
        signs = new Flicker[]{new Flicker(4, new Random(seed.nextLong())), new Flicker(8, new Random(seed.nextLong())), new Flicker(4, new Random(seed.nextLong()))};
        setEGLContextClientVersion(3);
        setEGLConfigChooser(8, 8, 8, 0, 0, 0);
        size();
        setRenderer(this);
        setRenderMode(RENDERMODE_WHEN_DIRTY);
    }

    private void size() {
        int h = HEIGHTS[step];
        getHolder().setFixedSize(h * 16 / 9, h);
    }

    /** What the sky is doing. Called from the HUD's draw; the next frame picks it up. */
    public void set(Palette p, Weather.Precip kind, float rainLevel) {
        look = p;
        precip = kind;
        level = kind == Weather.Precip.HEAVY ? Math.max(.75f, rainLevel) : kind == Weather.Precip.RAIN ? Math.max(.35f, rainLevel) : rainLevel;
    }

    /** false: the "remove animations" setting. Signs stay lit and nothing moves. */
    public void setAnimate(boolean on) {
        animate = on;
        if (!on) for (Flicker f : signs) f.hold();
    }

    // ------------------------------------------------------------------ GL thread

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        ready = false;
        hasDay = false;
        day = -1;
        openedMs = -1;
        try {
            city = new Program("city.vert", "city.frag");
            rain = new Program("rain.vert", "rain.frag");
            sprite = new Program("sprite.vert", "sprite.frag");
            GLES30.glGenVertexArrays(1, vao, 0);
            GLES30.glBindVertexArray(vao[0]);
            GLES30.glGenTextures(tex.length, tex, 0);
            plate(0, "city_night");
            plate(2, "lights_a");
            plate(3, "lights_b");
            noise(4);
            plate(5, "lights_c");
            ready = true;
        } catch (IOException | RuntimeException e) {
            Log.e(TAG, "the city cannot be drawn on this GPU; the HUD carries on over black", e);
        }
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int w, int h) {
        GLES30.glViewport(0, 0, w, h);
        timed = 0;
        spentMs = 0;
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        GLES30.glClearColor(0, 0, 0, 1);
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT);
        if (!ready) return;
        long now = SystemClock.uptimeMillis();
        if (seconds0 < 0) seconds0 = now;
        if (openedMs < 0) openedMs = lastMs = now;
        long began = System.nanoTime();
        long ms = animate ? now - seconds0 : 0;
        float t = (ms % 3_600_000) / 1000f;
        float fade = Math.min(1, (now - openedMs) / (float) OPEN_MS);
        fade = fade * fade * (3 - 2 * fade);

        Palette p = look;
        float to = p.day ? 1 : 0;
        if (day < 0) day = to;
        else if (day != to) day += Math.signum(to - day) * Math.min(Math.abs(to - day), (now - lastMs) / (float) DAY_FADE_MS);
        lastMs = now;
        try {
            dayPlate(p.day || day > 0);
        } catch (IOException e) {
            Log.e(TAG, "no day plate", e);
            day = 0;
        }

        for (int i = 0; i < tex.length; i++) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + i);
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[i]);
        }
        boolean snow = precip == Weather.Precip.SNOW;
        city(t, ms, fade, snow, p);
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA);
        moving(t, ms / 1000.0, fade);
        weather(t, fade, snow, p);
        GLES30.glDisable(GLES30.GL_BLEND);
        measure(began);
    }

    private void city(float t, long ms, float fade, boolean snow, Palette p) {
        for (int s = 0; s < signs.length; s++) {
            signs[s].advance(ms);
            for (int i = 0; i < chars[s].length; i++) chars[s][i] = signs[s].charAlpha(i) * signs[s].signAlpha();
        }
        city.use(t, fade);
        city.set("rain", snow ? 0f : level);
        city.set("snow", snow ? 1f : 0f);
        city.set("flash", animate ? lightning(ms) * (1 - day * .6f) : 0f);
        float neon = 1 - .55f * day;
        float breath = animate ? (float) (.78 + .22 * Math.sin(t * .9)) : 1;
        city.set("lamps", neon * (animate && (int) (t * 13) % 97 == 0 ? .6f : 1), neon * breath, neon, neon);
        // the wheels run violet, pink, ice and back, one lap every 24 seconds
        float lap = animate ? t / 24 % 1 * 3 : 0;
        float[] a = WHEELS[(int) lap % 3], b = WHEELS[((int) lap + 1) % 3];
        float k = smooth(lap % 1, .25f, .75f);
        GLES30.glUniform3f(city.at("wheels"), neon * (a[0] + (b[0] - a[0]) * k), neon * (a[1] + (b[1] - a[1]) * k), neon * (a[2] + (b[2] - a[2]) * k));
        GLES30.glUniform1fv(city.at("s1"), 4, chars[0], 0);
        GLES30.glUniform1fv(city.at("s2"), 8, chars[1], 0);
        GLES30.glUniform1fv(city.at("s3"), 4, chars[2], 0);
        GLES30.glUniform2f(city.at("sway"), (float) (Math.sin(t * .11) * .0034), (float) (Math.sin(t * .073 + 1) * .0016));
        city.set("rough", step < HEIGHTS.length - 1 ? 1f : 0f);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);
    }

    /** Lightning belongs to real downpours only: a soft double pulse every 12 to 40 seconds. */
    private float lightning(long ms) {
        if (precip != Weather.Precip.HEAVY) {
            flashAt = -1;
            return 0;
        }
        if (flashAt < 0 || ms > flashAt + 1_400) flashAt = ms + 12_000 + storm.nextInt(28_000);
        float x = (ms - flashAt) / 1000f;
        if (x < 0) return 0;
        return (float) (.35 * Math.exp(-Math.pow((x - .10) / .06, 2)) + .55 * Math.exp(-Math.max(0, x - .42) * 4.5) * smooth(x, .36f, .42f));
    }

    private static float smooth(float x, float a, float b) {
        float k = Math.max(0, Math.min(1, (x - a) / (b - a)));
        return k * k * (3 - 2 * k);
    }

    private void moving(float t, double seconds, float fade) {
        sprite.use(t, fade);
        for (int i = 0; i < 2; i++) {   // searchlights: the lamp is at the narrow end of the quad
            double a = (i == 0 ? -.30 : .26) + Math.sin(seconds * (.10 + i * .037) + i * 2) * .34;
            float x = i == 0 ? 590 : 1125, y = 700, half = 420;
            quad(1, (float) (x + Math.sin(a) * half), (float) (y - Math.cos(a) * half), 95, half, (float) a, 0, 760, i, 1, .62f, .50f, 1f);
        }
        for (int l = 0; l < LANES.length; l++) {
            float[] lane = LANES[l];
            int n = (int) lane[5];
            float span = 1920 + lane[4] * 12, gap = n == 1 ? span * 4 : span / n;   // the big close one is an event
            for (int i = 0; i < n; i++) {
                double run = seconds * Math.abs(lane[3]) + gap * (i + .37 * Math.sin(i * 7 + l));
                double loop = Math.max(span, gap * n), at = ((run % loop) + loop) % loop;
                if (at > span) continue;
                float k = (float) (at / span), x = -lane[4] * 6 + (float) at;
                if (lane[3] < 0) { x = 1920 - x; k = 1 - k; }
                float y = lane[1] + (lane[2] - lane[1]) * k + (float) Math.sin(seconds * .7 + i * 5) * lane[4] * .12f;
                float slope = (float) Math.atan2(lane[2] - lane[1], span);
                float[] c = LANE_COLOURS[(i * 3 + l) % LANE_COLOURS.length];
                float w = lane[4] * 5 * Math.signum(lane[3]);
                quad(0, x, y, w, lane[4] * 2.5f, slope, 0, lane[0], i * .37f + l * .11f, 1, c[0], c[1], c[2]);
                if (y > 285 && y < 535) quad(0, x, y, w, lane[4] * 2.5f, slope, 1, lane[0], i * .37f + l * .11f, 1, c[0], c[1], c[2]);
            }
        }
        for (int i = 0; i < LAMPS.length; i++) {
            float on = animate ? smooth((float) Math.sin(seconds * 2.1 + i * 1.3), .2f, .8f) : 1;
            quad(3, LAMPS[i][0], LAMPS[i][1], 16, 16, 0, 0, LAMPS[i][2] - 25, 0, on, 1, .06f, .05f);
        }
        for (int v = 0; v < VENTS.length; v++) {
            for (int i = 0; i < 4; i++) {
                float life = (float) ((seconds * .085 + i / 4.0 + v * .13) % 1), size = 34 + 120 * life;
                quad(2, VENTS[v][0] + life * life * 90, VENTS[v][1] - life * 210, size, size, 0, 0, 24,
                        v * .31f + i * .17f, (float) (Math.sin(Math.PI * Math.sqrt(life)) * .42), 1, 1, 1);
            }
        }
    }

    private void quad(int kind, float x, float y, float hw, float hh, float turn, int flip, float metres, float seed, float gain, float r, float g, float b) {
        sprite.seti("kind", kind);
        sprite.set("box", x, y, hw, hh);
        sprite.set("turn", turn);
        sprite.set("flip", (float) flip);
        sprite.set("dist", (float) (Math.log(metres) / Math.log(2) / 12));
        sprite.set("seed", seed);
        sprite.set("gain", gain);
        GLES30.glUniform3f(sprite.at("colour"), r, g, b);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4);
    }

    /** How many drops are falling for this weather and look. */
    public static int drops(Weather.Precip kind, float level, Palette p) {
        float base = kind == Weather.Precip.SNOW ? 420 : 320 + 1_080 * level;
        return Math.max(60, Math.round(base * p.rainFactor));
    }

    private void weather(float t, float fade, boolean snow, Palette p) {
        rain.use(t, fade);
        rain.set("snow", snow ? 1f : 0f);
        rain.set("wind", .05f + .10f * level + (float) Math.sin(t * .21) * .02f);
        rain.seti("kind", 0);
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, drops(precip, level, p));
        if (snow) return;
        rain.seti("kind", 1);
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, (int) (50 + 260 * level));
    }

    /** Waits for the GPU on a few frames to learn what a frame really costs, then stops waiting. */
    private void measure(long began) {
        if (timed > 60) return;
        GLES30.glFinish();
        if (timed++ < 20) return;                       // shaders and uploads are still settling
        spentMs += (System.nanoTime() - began) / 1e6f;
        if (timed <= 60) return;
        float ms = spentMs / 41;
        Log.i(TAG, String.format(java.util.Locale.US, "city: %.1f ms a frame at %dp", ms, HEIGHTS[step]));
        if (ms > TOO_SLOW_MS && step < HEIGHTS.length - 1) {
            step++;
            post(this::size);
        }
    }

    // ------------------------------------------------------------------ textures and programs

    private void dayPlate(boolean wanted) throws IOException {
        if (wanted == hasDay) return;
        if (wanted) {
            plate(1, "city_day");
        } else {                                        // give the memory back for the night
            GLES30.glDeleteTextures(1, tex, 1);
            GLES30.glGenTextures(1, tex, 1);
        }
        hasDay = wanted;
    }

    private void plate(int slot, String name) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        o.inPremultiplied = false;                      // alpha carries distance or a light, not opacity
        Bitmap b;
        try (InputStream in = app.getAssets().open("city/" + name + ".png")) {
            b = BitmapFactory.decodeStream(in, null, o);
        }
        if (b == null) throw new IOException("cannot decode " + name);
        ByteBuffer px = ByteBuffer.allocateDirect(b.getByteCount());
        b.copyPixelsToBuffer(px);
        px.rewind();
        upload(slot, b.getWidth(), b.getHeight(), px, GLES30.GL_CLAMP_TO_EDGE);
        b.recycle();
    }

    /** Four channels of smooth tiling noise: summed octaves of a wrapped random lattice. */
    private void noise(int slot) {
        int n = 256;
        float[][] sum = new float[4][n * n];
        Random r = new Random(9);
        for (float[] ch : sum) {
            float amp = .5f;
            for (int cells = 8; cells <= 128; cells *= 2, amp *= .5f) {
                float[] g = new float[cells * cells];
                for (int i = 0; i < g.length; i++) g[i] = r.nextFloat();
                for (int y = 0; y < n; y++) {
                    for (int x = 0; x < n; x++) {
                        float u = x * cells / (float) n, v = y * cells / (float) n;
                        int i = (int) u, j = (int) v, i1 = (i + 1) % cells, j1 = (j + 1) % cells;
                        float fu = smooth(u - i, 0, 1), fv = smooth(v - j, 0, 1);
                        float a = g[j * cells + i] + (g[j * cells + i1] - g[j * cells + i]) * fu;
                        float b = g[j1 * cells + i] + (g[j1 * cells + i1] - g[j1 * cells + i]) * fu;
                        ch[y * n + x] += amp * (a + (b - a) * fv);
                    }
                }
            }
        }
        ByteBuffer px = ByteBuffer.allocateDirect(n * n * 4);
        for (int i = 0; i < n * n; i++) for (float[] ch : sum) px.put((byte) Math.max(0, Math.min(255, (int) (ch[i] / .97f * 255))));
        px.rewind();
        upload(slot, n, n, px, GLES30.GL_REPEAT);
    }

    private void upload(int slot, int w, int h, ByteBuffer px, int wrap) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + slot);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[slot]);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, px);
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_NEAREST);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap);
    }

    private final class Program {
        final int id;
        private final Map<String, Integer> places = new HashMap<>();

        Program(String vert, String frag) throws IOException {
            id = GLES30.glCreateProgram();
            GLES30.glAttachShader(id, compile(GLES30.GL_VERTEX_SHADER, vert));
            GLES30.glAttachShader(id, compile(GLES30.GL_FRAGMENT_SHADER, frag));
            GLES30.glLinkProgram(id);
            int[] ok = new int[1];
            GLES30.glGetProgramiv(id, GLES30.GL_LINK_STATUS, ok, 0);
            if (ok[0] == 0) throw new IllegalStateException(frag + ": " + GLES30.glGetProgramInfoLog(id));
        }

        private int compile(int type, String name) throws IOException {
            ByteArrayOutputStream text = new ByteArrayOutputStream();
            try (InputStream in = app.getAssets().open("city/" + name)) {
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) text.write(buf, 0, n);
            }
            int s = GLES30.glCreateShader(type);
            GLES30.glShaderSource(s, new String(text.toByteArray(), StandardCharsets.UTF_8));
            GLES30.glCompileShader(s);
            int[] ok = new int[1];
            GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0);
            if (ok[0] == 0) throw new IllegalStateException(name + ": " + GLES30.glGetShaderInfoLog(s));
            return s;
        }

        int at(String name) {
            Integer p = places.get(name);
            if (p == null) places.put(name, p = GLES30.glGetUniformLocation(id, name));
            return p;
        }

        void use(float t, float fade) {
            GLES30.glUseProgram(id);
            String[] samplers = {"night", "dayTex", "lightsA", "lightsB", "noise", "lightsC"};
            for (int i = 0; i < samplers.length; i++) seti(samplers[i], i);
            set("t", t);
            set("fade", fade);
            set("day", day);
        }

        void set(String name, float v) { GLES30.glUniform1f(at(name), v); }
        /** For ints and samplers only: GL silently ignores an int sent to a float. */
        void seti(String name, int v) { GLES30.glUniform1i(at(name), v); }
        void set(String name, float x, float y, float z, float w) { GLES30.glUniform4f(at(name), x, y, z, w); }
    }
}
