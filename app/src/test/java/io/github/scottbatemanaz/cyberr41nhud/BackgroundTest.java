package io.github.scottbatemanaz.cyberr41nhud;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

/** Choosing what sits behind the HUD. */
public class BackgroundTest {
    @Test
    public void savedIdsFindTheirBackground() {
        for (Background b : Background.values()) assertSame(b, Background.byId(b.id));
    }

    @Test
    public void unknownOrMissingIdFallsBackToTheFirst() {
        assertSame(Background.NEO_SEATTLE, Background.byId(null));
        assertSame(Background.NEO_SEATTLE, Background.byId("gone"));
    }

    @Test
    public void nextVisitsEveryOneAndComesBack() {
        Set<Background> seen = new HashSet<>();
        Background b = Background.STREET;
        for (int i = 0; i < Background.values().length; i++) {
            seen.add(b);
            b = b.next();
        }
        assertEquals(Background.values().length, seen.size());
        assertSame(Background.STREET, b);
    }

    @Test
    public void onlyTheStreetIsEverDry() {
        assertSame(Weather.Precip.NONE, Background.STREET.falling(Weather.Precip.NONE));
        assertSame(Weather.Precip.DRIZZLE, Background.SKYLINE.falling(Weather.Precip.NONE));
        assertSame(Weather.Precip.DRIZZLE, Background.NEO_SEATTLE.falling(Weather.Precip.NONE));
        assertSame(Weather.Precip.SNOW, Background.NEO_SEATTLE.falling(Weather.Precip.SNOW));
    }
}
