package io.github.scottbatemanaz.cyberr41nhud;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.time.LocalTime;
import java.util.Random;

import org.junit.Test;

/** The neon signs' random failures, and the clock's hand angles. */
public class FlickerTest {
    @Test
    public void threeFifteen() {
        assertEquals(97.5, ClockMath.hourDeg(LocalTime.of(3, 15)), 1e-9);
        assertEquals(93.0, ClockMath.minuteDeg(LocalTime.of(3, 15, 30)), 1e-9);
        assertEquals(180.0, ClockMath.secondDeg(LocalTime.of(3, 15, 30)), 1e-9);
        assertEquals(0.0, ClockMath.hourDeg(LocalTime.of(12, 0)), 1e-9);
        assertEquals(0.0, ClockMath.hourDeg(LocalTime.of(0, 0)), 1e-9);
        assertEquals(345.0, ClockMath.hourDeg(LocalTime.of(23, 30)), 1e-9);
    }

    @Test
    public void litAtStart() {
        Flicker f = new Flicker(4, new Random(7));
        f.advance(0);
        for (int i = 0; i < 4; i++) assertEquals(1f, f.charAlpha(i), 0f);
        assertEquals(1f, f.signAlpha(), 0f);
    }

    @Test
    public void somethingFailsWithinTenSeconds() {
        Flicker f = new Flicker(4, new Random(3));
        boolean dimmed = false;
        for (long t = 0; t <= 10_000 && !dimmed; t += 10) {
            f.advance(t);
            if (f.signAlpha() < 1f) dimmed = true;
            for (int i = 0; i < 4; i++) if (f.charAlpha(i) < 1f) dimmed = true;
        }
        assertTrue(dimmed);
    }

    @Test
    public void distributionRoughlyMatches() {
        Flicker f = new Flicker(4, new Random(42));
        long t = 0;
        while (f.events() < 10_000) {
            t += 10;
            f.advance(t);
        }
        int[] k = f.kindCounts();
        int total = k[0] + k[1] + k[2] + k[3];
        assertEquals(35, 100.0 * k[Flicker.BLIP] / total, 3);
        assertEquals(30, 100.0 * k[Flicker.STUTTER] / total, 3);
        assertEquals(20, 100.0 * k[Flicker.DEAD_CHAR] / total, 3);
        assertEquals(15, 100.0 * k[Flicker.BROWNOUT] / total, 3);
    }

    @Test
    public void gapsInRange() {
        Flicker f = new Flicker(4, new Random(9));
        long t = 0;
        while (f.events() < 500) {
            t += 5;
            f.advance(t);
        }
        for (long g : f.gaps()) assertTrue("gap " + g, g >= 1_200 && g <= 9_000);
    }

    @Test
    public void alwaysRecovers() {
        Random seeds = new Random(1);
        for (int run = 0; run < 200; run++) {
            Flicker f = new Flicker(4, new Random(seeds.nextLong()));
            long t = 0;
            while (f.events() < 1) {
                t += 10;
                f.advance(t);
            }
            f.hold();   // no new events from here on
            for (long u = t; u <= t + 10_000; u += 10) f.advance(u);
            for (int i = 0; i < 4; i++) assertEquals(1f, f.charAlpha(i), 0f);
            assertEquals(1f, f.signAlpha(), 0f);
        }
    }
}
