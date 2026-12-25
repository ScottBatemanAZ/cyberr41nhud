package io.github.scottbatemanaz.cyberr41nhud;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.scottbatemanaz.cyberr41nhud.draw.Palette;
import io.github.scottbatemanaz.cyberr41nhud.draw.Rain;

/** How much falls for each kind of weather. */
public class RainTest {
    @Test
    public void dryMeansNoDrops() {
        assertEquals(0, Rain.count(Weather.Precip.NONE, 0f, Palette.STREET_NIGHT));
        assertEquals(0, Rain.count(Weather.Precip.NONE, 0f, Palette.STREET_DAY));
    }

    @Test
    public void rainRunsFromDrizzleToDownpour() {
        assertEquals(60, Rain.count(Weather.Precip.DRIZZLE, 0f, Palette.STREET_NIGHT));
        assertEquals(400, Rain.count(Weather.Precip.HEAVY, 1f, Palette.STREET_NIGHT));
        assertTrue(Rain.count(Weather.Precip.RAIN, 0.2f, Palette.STREET_NIGHT) < Rain.count(Weather.Precip.HEAVY, 0.5f, Palette.STREET_NIGHT));
    }

    @Test
    public void snowRunsFromFlurriesToHeavy() {
        assertEquals(134, Rain.count(Weather.Precip.SNOW, 0.3f, Palette.STREET_NIGHT));
        assertEquals(260, Rain.count(Weather.Precip.SNOW, 1f, Palette.STREET_NIGHT));
    }

    @Test
    public void lighterByDay() {
        for (float l : new float[]{0f, 0.5f, 1f}) {
            assertTrue(Rain.count(Weather.Precip.RAIN, l, Palette.STREET_DAY) < Rain.count(Weather.Precip.RAIN, l, Palette.STREET_NIGHT));
        }
    }
}
