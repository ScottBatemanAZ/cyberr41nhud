package io.github.scottbatemanaz.cyberr41nhud;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

/** The cache between the network and the screen: never null, never blank, keeps the last good value. */
public class DataHubTest {
    private static final ZoneId CHI = ZoneId.of("America/Chicago");
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3};
    private static final byte[] SNAP_ERR = "[{\"cmd\":\"Snap\",\"code\":1}]".getBytes(StandardCharsets.US_ASCII);

    /** A clock the test moves by hand. */
    static final class ManualClock extends Clock {
        long ms = Instant.parse("2026-11-15T19:45:00Z").toEpochMilli();
        @Override public ZoneId getZone() { return CHI; }
        @Override public Clock withZone(ZoneId z) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(ms); }
    }

    /** Answers by the longest matching URL prefix; anything unmatched throws, like a dead network. */
    static final class FakeHttp implements Net.Http {
        final Map<String, Object> answers = new HashMap<>();
        @Override public byte[] get(String url) throws IOException {
            String best = null;
            for (String k : answers.keySet()) {
                if (url.startsWith(k) && (best == null || k.length() > best.length())) best = k;
            }
            if (best == null) throw new IOException("offline: " + url);
            Object v = answers.get(best);
            if (v instanceof IOException) throw (IOException) v;
            return (byte[]) v;
        }
    }

    private static byte[] res(String p) throws Exception {
        return Files.readAllBytes(Paths.get("src/test/resources/" + p));
    }

    private static Config config() throws Exception {
        return Config.parse("{\"city\":{\"label\":\"CHICAGO\",\"lat\":41.8781,\"lon\":-87.6298},"
                + "\"teams\":[{\"league\":\"NFL\",\"name\":\"BEARS\",\"key\":\"chi\",\"pinned\":true}],"
                + "\"cameras\":[{\"name\":\"DRIVEWAY\",\"url\":\"http://192.168.1.20/a\"},"
                + "{\"name\":\"BACKYARD\",\"url\":\"http://192.168.1.20/b\"},"
                + "{\"name\":\"GARAGE\",\"url\":\"http://192.168.1.20/c\"}]}");
    }

    @Test
    public void refusesPublicHttp() throws Exception {
        try {
            Net.requireSafeScheme(new URL("http://8.8.8.8/x"));
            fail("public http allowed");
        } catch (IOException expected) {
            // cleartext only to the LAN
        }
        Net.requireSafeScheme(new URL("http://192.168.1.20/x"));
        Net.requireSafeScheme(new URL("http://10.1.2.3/x"));
        Net.requireSafeScheme(new URL("https://8.8.8.8/x"));
    }

    @Test
    public void emptyNetworkGivesPlaceholders() throws Exception {
        DataHub h = new DataHub(config(), new FakeHttp(), new ManualClock());
        h.runWeather();
        h.runScores();
        h.runCamera();
        assertTrue(Double.isNaN(h.weather().tempC));
        assertTrue(h.scoreRows().isEmpty());
        assertFalse(h.cameraOk());
        assertEquals(0, h.cameraJpeg().length);
        assertEquals(Long.MAX_VALUE, h.ageMs("weather"));
        assertEquals(Long.MAX_VALUE, h.ageMs("scores"));
        assertEquals(Long.MAX_VALUE, h.ageMs("camera"));
    }

    @Test
    public void gettersWorkBeforeAnyFetch() throws Exception {
        DataHub h = new DataHub(config(), new FakeHttp(), new ManualClock());
        assertTrue(Double.isNaN(h.weather().tempC));
        assertTrue(h.scoreRows().isEmpty());
        assertEquals("DRIVEWAY", h.cameraName());
        assertEquals(3, h.cameraCount());
        assertEquals(1, h.leagueCount());
    }

    @Test
    public void keepsLastGoodValue() throws Exception {
        ManualClock clock = new ManualClock();
        FakeHttp http = new FakeHttp();
        http.answers.put("https://api.open-meteo.com/", res("openmeteo.json"));
        DataHub h = new DataHub(config(), http, clock);
        h.runWeather();
        assertEquals(9.6, h.weather().tempC, 1e-9);
        assertEquals(0, h.ageMs("weather"));

        http.answers.clear();
        clock.ms += 15 * 60_000;
        h.runWeather();
        assertEquals(9.6, h.weather().tempC, 1e-9);
        assertEquals(15 * 60_000, h.ageMs("weather"));
    }

    @Test
    public void scoresFromFixture() throws Exception {
        FakeHttp http = new FakeHttp();
        http.answers.put("https://site.api.espn.com/apis/site/v2/sports/football/nfl/teams/chi/schedule", res("scores/nfl_chi.json"));
        DataHub h = new DataHub(config(), http, new ManualClock());
        h.runScores();
        assertEquals(1, h.scoreRows().size());
        assertEquals("NFL", h.scoreRows().get(0)[0]);
        assertEquals(0, h.ageMs("scores"));
    }

    @Test
    public void livePlayoffGameFromScoreboardReachesTheRows() throws Exception {
        // ManualClock is 2026-11-15 13:45 in Chicago; Gotham's semifinal is live on that day's scoreboard only.
        String espn = "https://site.api.espn.com/apis/site/v2/sports/soccer/usa.nwsl/";
        FakeHttp http = new FakeHttp();
        http.answers.put(espn + "teams/15364/schedule", res("scores/nwsl_15364.json"));
        http.answers.put(espn + "teams", res("scores/nwsl_teams.json"));
        http.answers.put(espn + "scoreboard?dates=20261115", res("scores/nwsl_scoreboard_20261115.json"));
        // yesterday's scoreboard is unanswered (offline): it must not cost today's
        Config c = Config.parse("{\"teams\":[{\"league\":\"NWSL\",\"name\":\"GOTHAM\",\"key\":\"Gotham FC\"}]}");
        DataHub h = new DataHub(c, http, new ManualClock());
        h.runScores();
        assertEquals(1, h.scoreRows().size());
        assertEquals("NWSL", h.scoreRows().get(0)[0]);
        assertTrue(h.scoreRows().get(0)[1].startsWith("GOTHAM "));
        assertTrue(h.scoreRows().get(0)[1].endsWith(" KANSAS CITY"));
        assertEquals("LIVE", h.scoreRows().get(0)[2]);
    }

    @Test
    public void jsonErrorBodyIsNotACamera() throws Exception {
        // review #3: a camera that has never answered must not borrow another camera's picture
        FakeHttp http = new FakeHttp();
        http.answers.put("http://192.168.1.20/a", JPEG);
        http.answers.put("http://192.168.1.20/b", SNAP_ERR);
        DataHub h = new DataHub(config(), http, new ManualClock());
        h.runCamera();
        assertTrue(h.cameraOk());
        assertArrayEquals(JPEG, h.cameraJpeg());
        h.runCamera();
        assertEquals("BACKYARD", h.cameraName());
        assertFalse(h.cameraOk());
        assertEquals(0, h.cameraJpeg().length);   // NO SIGNAL, not DRIVEWAY's frame
    }

    @Test
    public void aFailingCameraKeepsItsOwnLastFrame() throws Exception {
        byte[] other = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 9, 9};
        FakeHttp http = new FakeHttp();
        http.answers.put("http://192.168.1.20/a", JPEG);
        http.answers.put("http://192.168.1.20/b", other);
        http.answers.put("http://192.168.1.20/c", other);
        DataHub h = new DataHub(config(), http, new ManualClock());
        h.runCamera();
        h.runCamera();
        h.runCamera();
        http.answers.put("http://192.168.1.20/a", SNAP_ERR);
        h.runCamera();   // DRIVEWAY again, now failing
        assertEquals("DRIVEWAY", h.cameraName());
        assertFalse(h.cameraOk());
        assertArrayEquals(JPEG, h.cameraJpeg());   // its own last frame, shown dimmed under SIGNAL LOST
    }

    @Test
    public void nameFrameAndStateChangeTogether() throws Exception {
        // the screen reads one snapshot, so a half-updated camera can never be drawn
        FakeHttp http = new FakeHttp();
        http.answers.put("http://192.168.1.20/a", JPEG);
        DataHub h = new DataHub(config(), http, new ManualClock());
        h.runCamera();
        DataHub.CameraFrame f = h.camera();
        assertEquals("DRIVEWAY", f.name);
        assertEquals(1, f.number);
        assertTrue(f.ok);
        assertArrayEquals(JPEG, f.jpeg);
    }

    @Test
    public void upcomingPlayoffGameFromAFutureScoreboardShowsAsNext() throws Exception {
        // review #1: team schedules hold the regular season only; the next playoff game is on a later day's scoreboard
        String espn = "https://site.api.espn.com/apis/site/v2/sports/soccer/usa.nwsl/";
        String board = "{\"events\":[{\"date\":\"2026-11-22T01:00Z\",\"competitions\":[{\"status\":{\"type\":{\"state\":\"pre\",\"completed\":false}},"
                + "\"competitors\":[{\"team\":{\"id\":\"15364\",\"shortDisplayName\":\"Gotham\"}},"
                + "{\"team\":{\"id\":\"15365\",\"shortDisplayName\":\"Washington\"}}]}]}]}";
        FakeHttp http = new FakeHttp();
        http.answers.put(espn + "teams/15364/schedule", "{\"team\":{\"id\":\"15364\"},\"events\":[]}".getBytes(StandardCharsets.UTF_8));
        http.answers.put(espn + "teams", res("scores/nwsl_teams.json"));
        http.answers.put(espn + "scoreboard?dates=20261121", board.getBytes(StandardCharsets.UTF_8));
        Config c = Config.parse("{\"teams\":[{\"league\":\"NWSL\",\"name\":\"GOTHAM\",\"key\":\"Gotham FC\"}]}");
        DataHub h = new DataHub(c, http, new ManualClock());
        h.runScores();
        assertEquals(1, h.scoreRows().size());
        assertEquals("GOTHAM", h.scoreRows().get(0)[1]);
        assertEquals("NEXT · SAT 7:00 PM", h.scoreRows().get(0)[2]);
    }

    @Test
    public void lastGoodDataSurvivesARestartWhileOffline() throws Exception {
        // review #5: the spec's anti-goal; a new screensaver session with the network down shows stale data with its age
        ManualClock clock = new ManualClock();
        DataHub.Store store = new DataHub.MemoryStore();
        FakeHttp http = new FakeHttp();
        http.answers.put("https://api.open-meteo.com/", res("openmeteo.json"));
        http.answers.put("https://site.api.espn.com/apis/site/v2/sports/football/nfl/teams/chi/schedule", res("scores/nfl_chi.json"));
        DataHub first = new DataHub(config(), http, clock, store);
        first.runWeather();
        first.runScores();

        clock.ms += 20 * 60_000;
        DataHub second = new DataHub(config(), new FakeHttp(), clock, store);
        assertEquals(9.6, second.weather().tempC, 1e-9);
        assertEquals(1, second.scoreRows().size());
        assertEquals(20 * 60_000, second.ageMs("weather"));
        assertEquals(20 * 60_000, second.ageMs("scores"));
    }

    @Test
    public void failedFeedsRetryInAMinute() {
        assertEquals(60_000, DataHub.nextDelayMs(false, 15 * 60_000));
        assertEquals(15 * 60_000, DataHub.nextDelayMs(true, 15 * 60_000));
    }

    @Test
    public void anUnexpectedErrorDoesNotStopAFeed() {
        // review: a RuntimeException in a scheduled task used to cancel that feed for the whole session
        assertFalse(DataHub.guarded(() -> { throw new IllegalStateException("boom"); }));
        assertTrue(DataHub.guarded(() -> true));
    }

    @Test
    public void cyclesCamerasInOrder() throws Exception {
        FakeHttp http = new FakeHttp();
        http.answers.put("http://192.168.1.20/", JPEG);
        DataHub h = new DataHub(config(), http, new ManualClock());
        h.runCamera();
        assertEquals("DRIVEWAY", h.cameraName());
        h.runCamera();
        assertEquals("BACKYARD", h.cameraName());
        h.runCamera();
        assertEquals("GARAGE", h.cameraName());
        assertEquals(3, h.cameraNumber());
        h.runCamera();
        assertEquals("DRIVEWAY", h.cameraName());
        assertEquals(1, h.cameraNumber());
    }

    @Test
    public void noCamerasIsFine() throws Exception {
        DataHub h = new DataHub(Config.parse("{}"), new FakeHttp(), new ManualClock());
        h.runCamera();
        assertFalse(h.cameraOk());
        assertEquals("", h.cameraName());
        assertEquals(0, h.cameraCount());
    }
}
