package io.github.scottbatemanaz.cyberr41nhud.scores;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import io.github.scottbatemanaz.cyberr41nhud.Config;

/** MLB's own free Stats API. */
public final class MlbSource {
    private MlbSource() {}

    public static String scheduleUrl(String teamId, LocalDate from, LocalDate to) {
        return "https://statsapi.mlb.com/api/v1/schedule?sportId=1&teamId=" + teamId + "&startDate=" + from
                + "&endDate=" + to + "&hydrate=team&gameType=R,F,D,L,W";   // regular season + postseason only
    }

    public static String seasonUrl(int year) {
        return "https://statsapi.mlb.com/api/v1/seasons/" + year + "?sportId=1";
    }

    /** Games for one team, oldest first. A game the feed describes badly is skipped. */
    public static List<Game> parseSchedule(String json, Config.Team t) throws JSONException {
        List<Game> out = new ArrayList<>();
        JSONArray dates = new JSONObject(json).optJSONArray("dates");
        if (dates == null) return out;
        for (int d = 0; d < dates.length(); d++) {
            JSONArray games = dates.getJSONObject(d).optJSONArray("games");
            if (games == null) continue;
            for (int i = 0; i < games.length(); i++) {
                try {
                    Game g = game(games.getJSONObject(i), t);
                    if (g != null) out.add(g);
                } catch (JSONException | RuntimeException e) {
                    // one malformed game must not cost the whole schedule
                }
            }
        }
        out.sort(Comparator.comparing(g -> g.start));
        return out;
    }

    private static Game game(JSONObject g, Config.Team t) throws JSONException {
        String type = g.optString("gameType");
        if (type.equals("S") || type.equals("E")) return null;   // spring training and exhibitions: not shown
        JSONObject status = g.getJSONObject("status");
        String detail = status.optString("detailedState", "");
        if (detail.contains("Postponed") || detail.contains("Cancelled") || detail.contains("Suspended")) return null;
        Game.Status s;
        switch (status.optString("abstractGameState", "")) {
            case "Final": s = Game.Status.FINAL; break;
            case "Live": s = Game.Status.LIVE; break;
            default: s = Game.Status.SCHEDULED;
        }
        JSONObject teams = g.getJSONObject("teams");
        JSONObject home = teams.getJSONObject("home"), away = teams.getJSONObject("away");
        boolean weHome = t.key.equals(String.valueOf(home.getJSONObject("team").getInt("id")));
        boolean weAway = t.key.equals(String.valueOf(away.getJSONObject("team").getInt("id")));
        if (!weHome && !weAway) return null;
        JSONObject us = weHome ? home : away, them = weHome ? away : home;
        JSONObject ot = them.getJSONObject("team");
        String opp = ot.optString("teamName", ot.optString("name", "")).toUpperCase(Locale.US);
        return new Game(t.league, t.name, opp, score(us), score(them), Instant.parse(g.getString("gameDate")), s);
    }

    private static Integer score(JSONObject side) {
        return side.has("score") ? side.optInt("score") : null;
    }

    /** The regular season's opening day, or null when the feed has none. */
    public static LocalDate parseSeasonStart(String json) throws JSONException {
        JSONArray s = new JSONObject(json).optJSONArray("seasons");
        if (s == null || s.length() == 0) return null;
        String d = s.getJSONObject(0).optString("regularSeasonStartDate", "");
        return d.isEmpty() ? null : LocalDate.parse(d);
    }
}
