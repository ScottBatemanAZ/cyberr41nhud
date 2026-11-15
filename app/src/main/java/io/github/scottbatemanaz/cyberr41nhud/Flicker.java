package io.github.scottbatemanaz.cyberr41nhud;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * One neon sign's random failures, driven only by the time passed to advance(), so the renderer
 * and the tests see the same thing. After each failure the sign stays lit for 1.2–9 s, then one of:
 * a blip (one character off for a moment), a stutter (the whole sign blinks 2–5 times), a dead
 * character (off for 1.5–6 s, then sputters back) or a brownout (the sign sags to ~35%).
 */
public final class Flicker {
    static final int BLIP = 0, STUTTER = 1, DEAD_CHAR = 2, BROWNOUT = 3;
    private static final float DEAD = 0.12f;
    private static final int ALL = -1, SIGN = -2;

    private final int chars;
    private final Random r;
    /** {start, end, target (char index, ALL or SIGN), alpha × 1000}. */
    private final List<long[]> spans = new ArrayList<>();
    private final float[] charAlpha;
    private float signAlpha = 1f;
    private long nextAt = -1;
    private boolean held;
    private final int[] kinds = new int[4];
    private final List<Long> gaps = new ArrayList<>();
    private int events;

    public Flicker(int charCount, Random r) {
        this.chars = Math.max(1, charCount);
        this.r = r;
        this.charAlpha = new float[this.chars];
    }

    public void advance(long nowMs) {
        if (nextAt < 0) nextAt = nowMs + gap();
        while (!held && nowMs >= nextAt) nextAt = fire(nextAt) + gap();

        for (int i = 0; i < chars; i++) charAlpha[i] = 1f;
        signAlpha = 1f;
        for (int i = spans.size() - 1; i >= 0; i--) {
            long[] s = spans.get(i);
            if (s[1] <= nowMs) { spans.remove(i); continue; }
            if (s[0] > nowMs) continue;
            if (s[2] == SIGN) signAlpha = Math.min(signAlpha, s[3] / 1000f);
            else if (s[2] == ALL) for (int c = 0; c < chars; c++) charAlpha[c] = DEAD;
            else charAlpha[(int) s[2]] = DEAD;
        }
    }

    public float charAlpha(int i) {
        return charAlpha[i];
    }

    public float signAlpha() {
        return signAlpha;
    }

    /** Stops new failures; ones already running finish. For tests and the "remove animations" setting. */
    public void hold() {
        held = true;
    }

    int events() {
        return events;
    }

    int[] kindCounts() {
        return kinds.clone();
    }

    List<Long> gaps() {
        return gaps;
    }

    private long gap() {
        long g = between(1_200, 9_000);
        gaps.add(g);
        return g;
    }

    /** Queues one failure starting at t and returns when it is over. */
    private long fire(long t) {
        events++;
        int roll = r.nextInt(100);
        int kind = roll < 35 ? BLIP : roll < 65 ? STUTTER : roll < 85 ? DEAD_CHAR : BROWNOUT;
        kinds[kind]++;
        switch (kind) {
            case BLIP:
                return off(t, between(50, 120), r.nextInt(chars));
            case STUTTER: {
                int n = 2 + r.nextInt(4);
                for (int i = 0; i < n; i++) t = off(t, between(30, 90), ALL) + between(40, 160);
                return t;
            }
            case DEAD_CHAR: {
                int c = r.nextInt(chars);
                t = off(t, between(1_500, 6_000), c);
                int n = 1 + r.nextInt(3);
                for (int i = 0; i < n; i++) t = off(t + between(40, 120), between(60, 250), c);
                return t;
            }
            default: {
                t = dim(t, between(400, 1_400), 350);
                for (int i = 0; i < 3; i++) t = dim(t + 60, between(80, 200), 400);
                return t;
            }
        }
    }

    private long off(long start, long len, int target) {
        spans.add(new long[]{start, start + len, target, 0});
        return start + len;
    }

    private long dim(long start, long len, int alphaMilli) {
        spans.add(new long[]{start, start + len, SIGN, alphaMilli});
        return start + len;
    }

    private long between(int lo, int hi) {
        return lo + r.nextInt(hi - lo + 1);
    }
}
