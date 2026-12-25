package io.github.scottbatemanaz.cyberr41nhud;

import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.junit.Test;

import io.github.scottbatemanaz.cyberr41nhud.draw.Palette;

/** Day or night: the owner's override first, then today's sunrise and sunset. */
public class PaletteTest {
    private static final ZoneId CHI = ZoneId.of("America/Chicago");

    private static Weather fixture() throws Exception {
        String j = new String(Files.readAllBytes(Paths.get("src/test/resources/openmeteo.json")), StandardCharsets.UTF_8);
        return Weather.parse(j, ZonedDateTime.of(2026, 11, 15, 13, 45, 0, 0, CHI));
    }

    @Test
    public void followsTheSun() throws Exception {
        Weather w = fixture();   // sunrise 06:47, sunset 16:34
        assertSame(Palette.STREET_DAY, Palette.choose(Background.STREET, null, w, ZonedDateTime.of(2026, 11, 15, 12, 0, 0, 0, CHI)));
        assertSame(Palette.STREET_NIGHT, Palette.choose(Background.STREET, null, w, ZonedDateTime.of(2026, 11, 15, 17, 0, 0, 0, CHI)));
        assertSame(Palette.STREET_NIGHT, Palette.choose(Background.STREET, null, w, ZonedDateTime.of(2026, 11, 15, 6, 0, 0, 0, CHI)));
    }

    @Test
    public void overrideWins() throws Exception {
        Weather w = fixture();
        assertSame(Palette.STREET_NIGHT, Palette.choose(Background.STREET, false, w, ZonedDateTime.of(2026, 11, 15, 12, 0, 0, 0, CHI)));
        assertSame(Palette.STREET_DAY, Palette.choose(Background.STREET, true, w, ZonedDateTime.of(2026, 11, 15, 23, 0, 0, 0, CHI)));
    }

    @Test
    public void beforeAnyWeatherUsesClockHours() {
        assertSame(Palette.STREET_DAY, Palette.choose(Background.STREET, null, Weather.NONE, ZonedDateTime.of(2026, 11, 15, 12, 0, 0, 0, CHI)));
        assertSame(Palette.STREET_NIGHT, Palette.choose(Background.STREET, null, Weather.NONE, ZonedDateTime.of(2026, 11, 15, 22, 0, 0, 0, CHI)));
    }

    @Test
    public void dayIsCalmerThanNight() {
        for (Background b : Background.values()) {
            assertTrue(b.id, b.day.day && !b.night.day);
            assertTrue(b.id, b.day.glow < b.night.glow);
            assertTrue(b.id, b.day.rainFactor < b.night.rainFactor);
            // darker, more opaque HUD glass by day so text stays readable on a bright sky
            assertTrue(b.id, (b.day.glass >>> 24) > (b.night.glass >>> 24));
            if (b != Background.NEO_SEATTLE) assertTrue(b.id, b.day.signAlpha < b.night.signAlpha);
        }
    }
}
