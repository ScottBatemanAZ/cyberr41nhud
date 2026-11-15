package io.github.scottbatemanaz.cyberr41nhud.scores;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

import io.github.scottbatemanaz.cyberr41nhud.Config;

/** Which single row each team gets, and when a league folds into one off-season row. */
public class ScoreRulesTest {
    private static final ZoneId CHI = ZoneId.of("America/Chicago");
    private static final ZonedDateTime NOW = ZonedDateTime.of(2026, 11, 15, 14, 0, 0, 0, CHI);

    private static final Config.Team BEARS = new Config.Team("NFL", "BEARS", "chi", true);
    private static final Config.Team LIONS = new Config.Team("NFL", "LIONS", "det", false);
    private static final Config.Team CUBS = new Config.Team("MLB", "CUBS", "112", false);
    private static final Config.Team ROCKIES = new Config.Team("MLB", "ROCKIES", "115", false);
    private static final Config.Team TIGERS = new Config.Team("MLB", "TIGERS", "116", false);
    private static final Config.Team STARS = new Config.Team("NWSL", "STARS", "Chicago Stars FC", false);
    private static final Config.Team REIGN = new Config.Team("NWSL", "REIGN", "Seattle Reign FC", false);

    private static Game g(Config.Team t, String opp, Integer us, Integer them, ZonedDateTime start, Game.Status s) {
        return new Game(t.league, t.name, opp, us, them, start.toInstant(), s);
    }

    private static List<String[]> rows(List<Config.Team> teams, Map<Config.Team, List<Game>> games, ZonedDateTime now) {
        Map<String, LocalDate> season = new HashMap<>();
        season.put("MLB", LocalDate.of(2027, 3, 25));
        return ScoreRules.rows(teams, games, season, now);
    }

    @Test
    public void liveBeatsFinal() {
        Map<Config.Team, List<Game>> m = new LinkedHashMap<>();
        m.put(BEARS, Arrays.asList(
                g(BEARS, "PACKERS", 24, 17, NOW.minusDays(1), Game.Status.FINAL),
                g(BEARS, "LIONS", 7, 3, NOW.minusHours(1), Game.Status.LIVE)));
        List<String[]> r = rows(Collections.singletonList(BEARS), m, NOW);
        assertEquals(1, r.size());
        assertArrayEquals(new String[]{"NFL", "BEARS 7 – 3 LIONS", "LIVE"}, r.get(0));
    }

    @Test
    public void finalWithin36h() {
        Map<Config.Team, List<Game>> m = new LinkedHashMap<>();
        ZonedDateTime next = ZonedDateTime.of(2026, 11, 22, 12, 0, 0, 0, CHI);
        m.put(BEARS, Arrays.asList(
                g(BEARS, "PACKERS", 24, 17, NOW.minusHours(35), Game.Status.FINAL),
                g(BEARS, "VIKINGS", null, null, next, Game.Status.SCHEDULED)));
        assertArrayEquals(new String[]{"NFL", "BEARS 24 – 17 PACKERS", "FINAL"},
                rows(Collections.singletonList(BEARS), m, NOW).get(0));

        m.put(BEARS, Arrays.asList(
                g(BEARS, "PACKERS", 24, 17, NOW.minusHours(37), Game.Status.FINAL),
                g(BEARS, "VIKINGS", null, null, next, Game.Status.SCHEDULED)));
        assertArrayEquals(new String[]{"NFL", "BEARS", "NEXT · SUN 12:00 PM"},
                rows(Collections.singletonList(BEARS), m, NOW).get(0));
    }

    @Test
    public void soccerFinalSaysFt() {
        Map<Config.Team, List<Game>> m = new LinkedHashMap<>();
        m.put(REIGN, Collections.singletonList(g(REIGN, "THORNS", 2, 1, NOW.minusHours(3), Game.Status.FINAL)));
        assertArrayEquals(new String[]{"NWSL", "REIGN 2 – 1 THORNS", "FT"},
                rows(Collections.singletonList(REIGN), m, NOW).get(0));
    }

    @Test
    public void dstSafe() {
        // Clocks fell back at 02:00 on 2026-11-01: 08:00 on the 31st to 10:00 on the 1st is 27 real hours.
        ZonedDateTime now = ZonedDateTime.of(2026, 11, 1, 10, 0, 0, 0, CHI);
        ZonedDateTime start = ZonedDateTime.of(2026, 10, 31, 8, 0, 0, 0, CHI);
        Map<Config.Team, List<Game>> m = new LinkedHashMap<>();
        m.put(BEARS, Collections.singletonList(g(BEARS, "SAINTS", 30, 10, start, Game.Status.FINAL)));
        assertEquals("FINAL", rows(Collections.singletonList(BEARS), m, now).get(0)[2]);
        assertEquals(27 * 3600L, now.toEpochSecond() - start.toEpochSecond());
    }

    @Test
    public void nextGameTimeIsLocalAcrossDst() {
        // A kickoff stored in UTC is printed in Chicago time after the change (CST, UTC-6).
        Map<Config.Team, List<Game>> m = new LinkedHashMap<>();
        Game x = new Game("NFL", "BEARS", "VIKINGS", null, null, Instant.parse("2026-11-03T01:15:00Z"), Game.Status.SCHEDULED);
        m.put(BEARS, Collections.singletonList(x));
        ZonedDateTime now = ZonedDateTime.of(2026, 11, 1, 10, 0, 0, 0, CHI);
        assertEquals("NEXT · MON 7:15 PM", rows(Collections.singletonList(BEARS), m, now).get(0)[2]);
    }

    @Test
    public void offSeasonCollapsesMlb() {
        Map<Config.Team, List<Game>> m = new LinkedHashMap<>();
        m.put(CUBS, Collections.emptyList());
        m.put(ROCKIES, Collections.emptyList());
        m.put(TIGERS, Collections.singletonList(g(TIGERS, "TWINS", 1, 4, NOW.minusDays(70), Game.Status.FINAL)));
        List<String[]> r = rows(Arrays.asList(CUBS, ROCKIES, TIGERS), m, NOW);
        assertEquals(1, r.size());
        assertArrayEquals(new String[]{"MLB", "", "OPENING DAY · MAR 25"}, r.get(0));
    }

    @Test
    public void seasonJustEndedFoldsToo() {
        // Found on the TV: the Cubs' last game was weeks ago (inside ±60 days) and nothing is scheduled.
        Map<Config.Team, List<Game>> m = new LinkedHashMap<>();
        m.put(CUBS, Collections.singletonList(g(CUBS, "BREWERS", 1, 3, NOW.minusDays(34), Game.Status.FINAL)));
        m.put(ROCKIES, Collections.singletonList(g(ROCKIES, "GIANTS", 2, 5, NOW.minusDays(48), Game.Status.FINAL)));
        m.put(TIGERS, Collections.emptyList());
        List<String[]> r = rows(Arrays.asList(CUBS, ROCKIES, TIGERS), m, NOW);
        assertEquals(1, r.size());
        assertArrayEquals(new String[]{"MLB", "", "OPENING DAY · MAR 25"}, r.get(0));
    }

    @Test
    public void offSeasonWithKnownFutureGameShowsSeasonMonth() {
        Map<Config.Team, List<Game>> m = new LinkedHashMap<>();
        m.put(STARS, Collections.singletonList(g(STARS, "BAY", null, null, NOW.plusDays(120), Game.Status.SCHEDULED)));
        m.put(REIGN, Collections.emptyList());
        List<String[]> r = rows(Arrays.asList(STARS, REIGN), m, NOW);
        assertEquals(1, r.size());
        assertArrayEquals(new String[]{"NWSL", "", "SEASON · MAR 2027"}, r.get(0));
    }

    @Test
    public void noKnownGamesNwsl() {
        Map<Config.Team, List<Game>> m = new LinkedHashMap<>();
        m.put(STARS, Collections.emptyList());
        // a team whose fetch never succeeded has no entry at all
        List<String[]> r = rows(Arrays.asList(STARS, REIGN), m, NOW);
        assertEquals(1, r.size());
        assertArrayEquals(new String[]{"NWSL", "", "OFF-SEASON"}, r.get(0));
    }

    @Test
    public void leagueNeverFetchedGetsNoRowNotOffSeason() {
        // review #2: ESPN down at dream start while MLB answered used to print "NFL OFF-SEASON" in November
        Map<Config.Team, List<Game>> m = new LinkedHashMap<>();
        m.put(CUBS, Collections.emptyList());
        List<String[]> r = rows(Arrays.asList(BEARS, LIONS, CUBS), m, NOW);
        assertEquals(1, r.size());
        assertEquals("MLB", r.get(0)[0]);
    }

    @Test
    public void orderFollowsConfig() {
        Map<Config.Team, List<Game>> m = new LinkedHashMap<>();
        m.put(LIONS, Collections.singletonList(g(LIONS, "PACKERS", 20, 10, NOW.minusHours(2), Game.Status.FINAL)));
        m.put(BEARS, Collections.singletonList(g(BEARS, "VIKINGS", 3, 0, NOW.minusHours(30), Game.Status.FINAL)));
        List<String[]> r = rows(Arrays.asList(BEARS, LIONS), m, NOW);
        assertEquals("BEARS 3 – 0 VIKINGS", r.get(0)[1]);
        assertEquals("LIONS 20 – 10 PACKERS", r.get(1)[1]);
    }

    @Test
    public void inSeasonTeamWithoutUpcomingGameIsSkipped() {
        Map<Config.Team, List<Game>> m = new LinkedHashMap<>();
        m.put(BEARS, Collections.singletonList(g(BEARS, "VIKINGS", null, null, NOW.plusDays(2), Game.Status.SCHEDULED)));
        m.put(LIONS, Collections.singletonList(g(LIONS, "BEARS", 1, 2, NOW.minusDays(10), Game.Status.FINAL)));
        List<String[]> r = rows(Arrays.asList(BEARS, LIONS), m, NOW);
        assertEquals(1, r.size());
        assertEquals("BEARS", r.get(0)[1]);
    }
}
