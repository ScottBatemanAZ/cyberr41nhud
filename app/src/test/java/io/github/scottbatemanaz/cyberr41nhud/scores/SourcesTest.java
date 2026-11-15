package io.github.scottbatemanaz.cyberr41nhud.scores;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import io.github.scottbatemanaz.cyberr41nhud.Config;

/** MLB Stats API and ESPN's public schedules, from real captured answers. */
public class SourcesTest {
    private static final Config.Team CUBS = new Config.Team("MLB", "CUBS", "112", false);
    private static final Config.Team BEARS = new Config.Team("NFL", "BEARS", "chi", true);
    private static final Config.Team REIGN = new Config.Team("NWSL", "REIGN", "Seattle Reign FC", false);

    private static String res(String name) throws Exception {
        return new String(Files.readAllBytes(Paths.get("src/test/resources/scores/" + name)), StandardCharsets.UTF_8);
    }

    @Test
    public void mlbUrls() {
        assertEquals("https://statsapi.mlb.com/api/v1/schedule?sportId=1&teamId=112&startDate=2026-09-16&endDate=2027-01-14&hydrate=team&gameType=R,F,D,L,W",
                MlbSource.scheduleUrl("112", LocalDate.of(2026, 9, 16), LocalDate.of(2027, 1, 14)));
        assertEquals("https://statsapi.mlb.com/api/v1/seasons/2027?sportId=1", MlbSource.seasonUrl(2027));
    }

    @Test
    public void mlbParsesFinalsFromFixture() throws Exception {
        List<Game> g = MlbSource.parseSchedule(res("mlb_112_2025.json"), CUBS);
        assertTrue(g.size() >= 100);
        for (Game x : g) {
            assertEquals("MLB", x.league);
            assertEquals("CUBS", x.team);
            assertTrue(x.opp.length() > 0);
            if (x.status == Game.Status.FINAL) {
                assertNotNull(x.us);
                assertNotNull(x.them);
            }
        }
        Game last = g.get(g.size() - 1);
        assertEquals("BREWERS", last.opp);
        assertEquals(Integer.valueOf(1), last.us);
        assertEquals(Integer.valueOf(3), last.them);
    }

    @Test
    public void mlbSkipsSpringTrainingAndExhibitions() throws Exception {
        // owner's call: spring training (S) and exhibitions (E) are not shown; the 2025 fixture has 16 S and 2 E
        String raw = res("mlb_112_2025.json");
        int kept = MlbSource.parseSchedule(raw, CUBS).size();
        org.json.JSONArray dates = new JSONObject(raw).getJSONArray("dates");
        int springOrExhibition = 0, shown = 0;
        for (int d = 0; d < dates.length(); d++) {
            org.json.JSONArray gs = dates.getJSONObject(d).getJSONArray("games");
            for (int i = 0; i < gs.length(); i++) {
                JSONObject g = gs.getJSONObject(i);
                String type = g.optString("gameType");
                String state = g.getJSONObject("status").optString("detailedState");
                boolean called = state.contains("Postponed") || state.contains("Cancelled") || state.contains("Suspended");
                if (type.equals("S") || type.equals("E")) springOrExhibition++;
                else if (!called) shown++;
            }
        }
        assertTrue(springOrExhibition > 0);
        assertEquals(shown, kept);
    }

    @Test
    public void mlbSeasonStart() throws Exception {
        assertEquals(LocalDate.of(2027, 3, 25), MlbSource.parseSeasonStart(res("mlb_season_2027.json")));
        assertNull(MlbSource.parseSeasonStart("{\"seasons\":[]}"));
    }

    @Test
    public void espnUrls() {
        assertEquals("https://site.api.espn.com/apis/site/v2/sports/football/nfl/teams/chi/schedule", EspnSource.scheduleUrl("NFL", "chi"));
        assertEquals("https://site.api.espn.com/apis/site/v2/sports/soccer/usa.nwsl/teams/15363/schedule", EspnSource.scheduleUrl("NWSL", "15363"));
        assertEquals("https://site.api.espn.com/apis/site/v2/sports/soccer/usa.nwsl/teams", EspnSource.nwslTeamsUrl());
    }

    @Test
    public void parsesNflFixture() throws Exception {
        List<Game> g = EspnSource.parseSchedule(res("nfl_chi.json"), BEARS);
        assertEquals(17, g.size());
        for (Game x : g) assertTrue(x.opp.length() > 0);
        // sorted by start
        for (int i = 1; i < g.size(); i++) assertTrue(!g.get(i).start.isBefore(g.get(i - 1).start));
        boolean sawBucs = false;
        for (Game x : g) {
            if (x.status == Game.Status.FINAL && "BUCCANEERS".equals(x.opp)) {
                sawBucs = true;
                assertEquals(Integer.valueOf(27), x.us);
                assertEquals(Integer.valueOf(24), x.them);
            }
        }
        assertTrue(sawBucs);
    }

    @Test
    public void nwslEventsAreSortedAndScored() throws Exception {
        List<Game> g = EspnSource.parseSchedule(res("nwsl_15363.json"), REIGN);
        assertTrue(g.size() >= 20);
        for (int i = 1; i < g.size(); i++) assertTrue(!g.get(i).start.isBefore(g.get(i - 1).start));
        for (Game x : g) if (x.status == Game.Status.FINAL) assertNotNull(x.us);
    }

    @Test
    public void badEventIsSkipped() throws Exception {
        JSONObject o = new JSONObject(res("nfl_chi.json"));
        JSONArray ev = o.getJSONArray("events");
        ev.getJSONObject(0).remove("competitions");
        ev.getJSONObject(1).remove("date");
        List<Game> g = EspnSource.parseSchedule(o.toString(), BEARS);
        assertEquals(15, g.size());
    }

    @Test
    public void scoreboardUrl() {
        assertEquals("https://site.api.espn.com/apis/site/v2/sports/soccer/usa.nwsl/scoreboard?dates=20261115",
                EspnSource.scoreboardUrl("NWSL", LocalDate.of(2026, 11, 15)));
        assertEquals("https://site.api.espn.com/apis/site/v2/sports/football/nfl/scoreboard?dates=20261109",
                EspnSource.scoreboardUrl("NFL", LocalDate.of(2026, 11, 9)));
    }

    @Test
    public void scoreboardFindsLivePlayoffGameMissingFromSchedule() throws Exception {
        // Found on 2026-11-15: Gotham's semifinal was live, and ESPN's team schedule did not list it.
        Config.Team gotham = new Config.Team("NWSL", "GOTHAM", "Gotham FC", false);
        List<Game> sched = EspnSource.parseSchedule(res("nwsl_15364.json"), gotham);
        for (Game x : sched) assertTrue(!x.start.toString().startsWith("2026-11-15"));

        List<Game> board = EspnSource.parseScoreboard(res("nwsl_scoreboard_20261115.json"), gotham, "15364");
        assertEquals(1, board.size());
        Game g = board.get(0);
        assertEquals(Game.Status.LIVE, g.status);
        assertEquals("KANSAS CITY", g.opp);
        assertEquals("GOTHAM", g.team);
        assertNotNull(g.us);
        assertNotNull(g.them);
    }

    @Test
    public void scoreboardIgnoresOtherTeams() throws Exception {
        Config.Team stars = new Config.Team("NWSL", "STARS", "Chicago Stars FC", false);
        assertTrue(EspnSource.parseScoreboard(res("nwsl_scoreboard_20261115.json"), stars, "15360").isEmpty());
    }

    @Test
    public void scoreboardMatchesNflByAbbreviation() throws Exception {
        // NFL teams are configured by abbreviation; the scoreboard carries both id and abbreviation.
        String board = "{\"events\":[{\"date\":\"2026-11-15T18:00Z\",\"competitions\":[{\"status\":{\"type\":{\"state\":\"in\",\"completed\":false}},"
                + "\"competitors\":[{\"team\":{\"id\":\"3\",\"abbreviation\":\"CHI\",\"shortDisplayName\":\"Bears\"},\"score\":\"7\"},"
                + "{\"team\":{\"id\":\"9\",\"abbreviation\":\"GB\",\"shortDisplayName\":\"Packers\"},\"score\":\"3\"}]}]}]}";
        List<Game> g = EspnSource.parseScoreboard(board, BEARS, null);
        assertEquals(1, g.size());
        assertEquals("PACKERS", g.get(0).opp);
        assertEquals(Integer.valueOf(7), g.get(0).us);
        assertEquals(Game.Status.LIVE, g.get(0).status);
    }

    @Test
    public void mergePrefersTheFresherScoreboardEntry() {
        java.time.Instant t = java.time.Instant.parse("2026-11-15T20:00:00Z");
        Game old = new Game("NWSL", "GOTHAM", "KANSAS CITY", null, null, t, Game.Status.SCHEDULED);
        Game live = new Game("NWSL", "GOTHAM", "KANSAS CITY", 0, 1, t, Game.Status.LIVE);
        Game other = new Game("NWSL", "GOTHAM", "SEATTLE", 1, 0, java.time.Instant.parse("2026-11-08T17:30:00Z"), Game.Status.FINAL);
        List<Game> m = EspnSource.merge(java.util.Arrays.asList(other, old), java.util.Collections.singletonList(live));
        assertEquals(2, m.size());
        assertEquals(Game.Status.LIVE, m.get(1).status);
        assertEquals("SEATTLE", m.get(0).opp);
    }

    @Test
    public void resolvesNwslIdByName() throws Exception {
        String teams = res("nwsl_teams.json");
        assertEquals("15363", EspnSource.resolveNwslId(teams, "Seattle Reign FC"));
        assertEquals("15360", EspnSource.resolveNwslId(teams, "chicago stars fc"));
        assertEquals("15364", EspnSource.resolveNwslId(teams, "Gotham"));
        assertNull(EspnSource.resolveNwslId(teams, "Nowhere FC"));
    }
}
