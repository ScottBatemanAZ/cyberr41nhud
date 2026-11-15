package io.github.scottbatemanaz.cyberr41nhud.scores;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import io.github.scottbatemanaz.cyberr41nhud.Config;

/**
 * ESPN's public team schedules for the NFL and NWSL. Unofficial, so everything it might change sits
 * here, and a single event it describes oddly is skipped rather than failing the team.
 */
public final class EspnSource {
    private static final String BASE = "https://site.api.espn.com/apis/site/v2/sports/";

    private EspnSource() {}

    public static String scheduleUrl(String league, String key) {
        return BASE + path(league) + "/teams/" + key + "/schedule";
    }

    /**
     * One day's scoreboard. Team schedules can miss playoff games (Gotham's live NWSL semifinal on
     * 2026-11-15 was only here), so live and recent games are read from the scoreboard as well.
     */
    public static String scoreboardUrl(String league, java.time.LocalDate day) {
        return BASE + path(league) + "/scoreboard?dates=" + day.format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
    }

    /**
     * Our team's games on a scoreboard, matched by ESPN team id when known (NWSL) or else by the
     * configured abbreviation (NFL).
     */
    public static List<Game> parseScoreboard(String json, Config.Team t, String teamId) throws JSONException {
        List<Game> out = new ArrayList<>();
        JSONArray events = new JSONObject(json).optJSONArray("events");
        if (events == null) return out;
        for (int i = 0; i < events.length(); i++) {
            try {
                Game g = event(events.getJSONObject(i), team -> teamId != null
                        ? teamId.equals(team.optString("id"))
                        : t.key.equalsIgnoreCase(team.optString("abbreviation")), t);
                if (g != null) out.add(g);
            } catch (JSONException | RuntimeException e) {
                // skip this event only
            }
        }
        return out;
    }

    /** Schedule plus scoreboard: a scoreboard game replaces the schedule's copy of the same game. */
    public static List<Game> merge(List<Game> schedule, List<Game> board) {
        List<Game> out = new ArrayList<>();
        for (Game s : schedule) {
            boolean replaced = false;
            for (Game b : board) if (b.start.equals(s.start) && b.opp.equals(s.opp)) replaced = true;
            if (!replaced) out.add(s);
        }
        out.addAll(board);
        out.sort(Comparator.comparing(g -> g.start));
        return out;
    }

    public static String nwslTeamsUrl() {
        return BASE + path("NWSL") + "/teams";
    }

    private static String path(String league) {
        return "NWSL".equals(league) ? "soccer/usa.nwsl" : "football/nfl";
    }

    /** ESPN's id for an NWSL team, by full or short name (any case), or null. */
    public static String resolveNwslId(String teamsJson, String name) throws JSONException {
        JSONArray teams = new JSONObject(teamsJson).getJSONArray("sports").getJSONObject(0)
                .getJSONArray("leagues").getJSONObject(0).getJSONArray("teams");
        for (int i = 0; i < teams.length(); i++) {
            JSONObject t = teams.getJSONObject(i).getJSONObject("team");
            if (name.equalsIgnoreCase(t.optString("displayName")) || name.equalsIgnoreCase(t.optString("shortDisplayName"))
                    || name.equalsIgnoreCase(t.optString("name"))) {
                return t.getString("id");
            }
        }
        return null;
    }

    /** Games for the schedule's own team, oldest first. */
    public static List<Game> parseSchedule(String json, Config.Team t) throws JSONException {
        JSONObject root = new JSONObject(json);
        JSONObject self = root.optJSONObject("team");
        String selfId = self == null ? "" : self.optString("id");
        List<Game> out = new ArrayList<>();
        JSONArray events = root.optJSONArray("events");
        if (events == null) return out;
        for (int i = 0; i < events.length(); i++) {
            try {
                Game g = event(events.getJSONObject(i), team -> team.optString("id").equals(selfId), t);
                if (g != null) out.add(g);
            } catch (JSONException | RuntimeException e) {
                // skip this event only
            }
        }
        out.sort(Comparator.comparing(g -> g.start));
        return out;
    }

    private static Game event(JSONObject e, java.util.function.Predicate<JSONObject> isUs, Config.Team t) throws JSONException {
        JSONObject c = e.getJSONArray("competitions").getJSONObject(0);
        JSONObject type = c.getJSONObject("status").getJSONObject("type");
        Game.Status s;
        switch (type.optString("state")) {
            case "in": s = Game.Status.LIVE; break;
            case "post":
                if (!type.optBoolean("completed")) return null;   // postponed or cancelled
                s = Game.Status.FINAL;
                break;
            default: s = Game.Status.SCHEDULED;
        }
        JSONArray comps = c.getJSONArray("competitors");
        JSONObject us = null, them = null;
        for (int i = 0; i < comps.length(); i++) {
            JSONObject x = comps.getJSONObject(i);
            if (isUs.test(x.getJSONObject("team"))) us = x; else them = x;
        }
        if (us == null || them == null) return null;
        String opp = them.getJSONObject("team").optString("shortDisplayName", "").toUpperCase(Locale.US);
        return new Game(t.league, t.name, opp, score(us), score(them),
                OffsetDateTime.parse(e.getString("date")).toInstant(), s);
    }

    /** ESPN gives a score as an object with "value", a plain string, or nothing at all. */
    private static Integer score(JSONObject competitor) {
        Object v = competitor.opt("score");
        if (v instanceof JSONObject) {
            JSONObject o = (JSONObject) v;
            return o.has("value") ? (int) Math.round(o.optDouble("value")) : null;
        }
        if (v instanceof Number) return ((Number) v).intValue();
        if (v instanceof String && !((String) v).isEmpty()) {
            try {
                return (int) Math.round(Double.parseDouble((String) v));
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return null;
    }
}
