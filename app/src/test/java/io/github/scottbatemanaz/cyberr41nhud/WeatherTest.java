package io.github.scottbatemanaz.cyberr41nhud;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.junit.Test;

/** Open-Meteo's answer turned into what the ATMOS panel and the rain need. */
public class WeatherTest {
    private static final ZoneId CHI = ZoneId.of("America/Chicago");
    private static final ZonedDateTime NOW = ZonedDateTime.of(2026, 11, 15, 13, 45, 0, 0, CHI);

    private static String fixture() throws Exception {
        return new String(Files.readAllBytes(Paths.get("src/test/resources/openmeteo.json")), StandardCharsets.UTF_8);
    }

    /** A minimal response: current conditions plus 24 hourly slots from midnight on 2026-11-15. */
    private static String synth(double precip, int code, int heavyHour, int heavyCode, double heavyMm) {
        StringBuilder t = new StringBuilder(), p = new StringBuilder(), c = new StringBuilder();
        for (int h = 0; h < 24; h++) {
            if (h > 0) { t.append(','); p.append(','); c.append(','); }
            t.append(String.format("\"2026-11-15T%02d:00\"", h));
            boolean heavy = h == heavyHour;
            p.append(heavy ? heavyMm : 0.0);
            c.append(heavy ? heavyCode : 3);
        }
        return "{\"timezone\":\"America/Chicago\",\"current\":{\"temperature_2m\":4.0,\"precipitation\":" + precip
                + ",\"weather_code\":" + code + ",\"wind_speed_10m\":12.4,\"wind_direction_10m\":315},"
                + "\"hourly\":{\"time\":[" + t + "],\"precipitation\":[" + p + "],\"weather_code\":[" + c + "]},"
                + "\"daily\":{\"time\":[\"2026-11-15\"],\"sunrise\":[\"2026-11-15T06:47\"],\"sunset\":[\"2026-11-15T16:34\"]}}";
    }

    @Test
    public void fahrenheitRounds() {
        assertEquals(39, Weather.toF(4.0));
        assertEquals(-40, Weather.toF(-40));
        assertEquals(71, Weather.toF(21.5));
    }

    @Test
    public void urlAsksForWhatWeUse() {
        String u = Weather.url(41.8781, -87.6298, "America/Chicago");
        assertTrue(u.startsWith("https://api.open-meteo.com/v1/forecast?latitude=41.8781&longitude=-87.6298&"));
        assertTrue(u.contains("current=temperature_2m,precipitation,weather_code,wind_speed_10m,wind_direction_10m"));
        assertTrue(u.contains("hourly=precipitation,weather_code"));
        assertTrue(u.contains("daily=sunrise,sunset"));
        assertTrue(u.contains("timezone=America%2FChicago"));
    }

    @Test
    public void parsesFixture() throws Exception {
        Weather w = Weather.parse(fixture(), NOW);
        assertNotNull(w.sunrise);
        assertNotNull(w.sunset);
        assertTrue(w.sunrise.isBefore(w.sunset));
        assertEquals(15, w.sunrise.getDayOfMonth());
        assertFalse(w.condition.isEmpty());
        assertEquals(9.6, w.tempC, 1e-9);
        assertEquals(49, w.tempF);
    }

    @Test
    public void windIsCompassAndKmh() throws Exception {
        Weather w = Weather.parse(synth(0, 0, -1, 0, 0), NOW);
        assertEquals("WIND NW 12", w.wind);
    }

    /** Current conditions only: mm fell during the last {@code interval} seconds (0 leaves the field out). */
    private static Weather now(double mm, int interval, int code) throws Exception {
        String j = synth(mm, code, -1, 0, 0);
        if (interval > 0) j = j.replace("\"current\":{", "\"current\":{\"interval\":" + interval + ",");
        return Weather.parse(j, NOW);
    }

    @Test
    public void nothingFallsWhenItIsDry() throws Exception {
        for (int code : new int[]{0, 1, 2, 3, 45, 48}) {
            Weather w = now(0, 900, code);
            assertEquals(Weather.Precip.NONE, w.precip());
            assertEquals(0f, w.rainLevel(), 0f);
        }
        assertEquals(Weather.Precip.NONE, Weather.NONE.precip());   // no weather yet
        assertEquals(0f, Weather.NONE.rainLevel(), 0f);
    }

    @Test
    public void precipBands() throws Exception {
        assertEquals(Weather.Precip.DRIZZLE, now(0.03, 900, 51).precip());
        assertEquals(Weather.Precip.RAIN, now(0.4, 900, 61).precip());
        assertEquals(Weather.Precip.HEAVY, now(2.0, 900, 65).precip());
        assertEquals(Weather.Precip.SNOW, now(0.1, 900, 73).precip());
    }

    /** Open-Meteo's current amount covers its interval (15 minutes), not an hour. */
    @Test
    public void amountIsScaledToAnHour() throws Exception {
        assertEquals(0.5f, now(1.0, 900, 63).rainLevel(), 1e-6f);    // 1 mm in 15 min = 4 mm/h
        assertEquals(Weather.Precip.HEAVY, now(1.0, 900, 63).precip());
        assertEquals(0.5f, now(4.0, 3600, 61).rainLevel(), 1e-6f);
        assertEquals(0.5f, now(4.0, 0, 61).rainLevel(), 1e-6f);      // no interval: already hourly
    }

    @Test
    public void rainCodeCountsBeforeTheGaugeDoes() throws Exception {
        assertEquals(Weather.Precip.RAIN, now(0, 900, 61).precip());
        assertEquals(Weather.Precip.HEAVY, now(0, 900, 65).precip());
        assertEquals(Weather.Precip.HEAVY, now(0, 900, 95).precip());
        assertEquals(Weather.Precip.DRIZZLE, now(0.05, 900, 3).precip());   // measured under a cloud code
    }

    @Test
    public void levelRisesWithTheWeather() throws Exception {
        float[] l = {now(0, 900, 3).rainLevel(), now(0, 900, 51).rainLevel(), now(0, 900, 55).rainLevel(),
                now(0, 900, 61).rainLevel(), now(0, 900, 63).rainLevel(), now(0, 900, 95).rainLevel(),
                now(0, 900, 65).rainLevel(), now(2.0, 900, 65).rainLevel()};
        for (int i = 1; i < l.length; i++) assertTrue("step " + i, l[i] > l[i - 1]);
        assertEquals(1f, now(20, 900, 65).rainLevel(), 0f);
        assertTrue(now(0, 900, 71).rainLevel() < now(0, 900, 73).rainLevel());
        assertTrue(now(0, 900, 73).rainLevel() < now(0, 900, 75).rainLevel());
    }

    @Test
    public void warningOnlyForHeavyWithinSixHours() throws Exception {
        // now 13:45; heavy rain at 16:00 → within 6 h
        assertEquals("HEAVY RAIN · 4 PM", Weather.parse(synth(0, 3, 16, 65, 6.0), NOW).warning);
        assertEquals("HEAVY RAIN · 6 PM", Weather.parse(synth(0, 3, 18, 61, 5.0), NOW).warning);
        assertEquals("STORM · 5 PM", Weather.parse(synth(0, 3, 17, 95, 1.0), NOW).warning);
        assertEquals("HEAVY SNOW · 3 PM", Weather.parse(synth(0, 3, 15, 75, 2.0), NOW).warning);
        // 22:00 is more than 6 h away
        assertNull(Weather.parse(synth(0, 3, 22, 65, 9.0), NOW).warning);
        // light rain is not a warning
        assertNull(Weather.parse(synth(0, 3, 16, 61, 1.0), NOW).warning);
        // an hour already past is not a warning
        assertNull(Weather.parse(synth(0, 3, 12, 65, 9.0), NOW).warning);
        assertNull(Weather.parse(synth(0, 3, -1, 0, 0), NOW).warning);
    }

    @Test
    public void dayNightAroundSunTimes() throws Exception {
        Weather w = Weather.parse(fixture(), NOW);
        assertFalse(w.isDay(w.sunrise.minusMinutes(1)));
        assertTrue(w.isDay(w.sunrise.plusMinutes(1)));
        assertTrue(w.isDay(w.sunset.minusMinutes(1)));
        assertFalse(w.isDay(w.sunset.plusMinutes(1)));
    }

    @Test
    public void conditionWords() throws Exception {
        assertEquals("CLEAR", Weather.parse(synth(0, 0, -1, 0, 0), NOW).condition);
        assertEquals("RAIN", Weather.parse(synth(1, 61, -1, 0, 0), NOW).condition);
        assertEquals("HEAVY RAIN", Weather.parse(synth(8, 65, -1, 0, 0), NOW).condition);
        assertEquals("STORM", Weather.parse(synth(0, 95, -1, 0, 0), NOW).condition);
        assertEquals("SNOW", Weather.parse(synth(0, 73, -1, 0, 0), NOW).condition);
    }
}
