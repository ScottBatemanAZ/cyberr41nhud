package io.github.scottbatemanaz.cyberr41nhud.scores;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.scottbatemanaz.cyberr41nhud.Config;

/**
 * One row per team, in the configured order: a live game, else a final from the last 36 hours,
 * else the next game. A league where no team has any of those (next game more than 60 days out, or
 * none known) folds into one row saying when the season starts. All times are real instants, printed in the TV's zone.
 */
public final class ScoreRules {
    private static final Duration FINAL_WINDOW = Duration.ofHours(36);
    private static final Duration SEASON_WINDOW = Duration.ofDays(60);
    private static final DateTimeFormatter NEXT = DateTimeFormatter.ofPattern("EEE h:mm a", Locale.US);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US);

    private ScoreRules() {}

    /** Each row is {league, text, right}. */
    public static List<String[]> rows(List<Config.Team> teams, Map<Config.Team, List<Game>> games,
                                      Map<String, LocalDate> seasonStart, ZonedDateTime now) {
        Instant at = now.toInstant();
        Map<String, Boolean> active = new LinkedHashMap<>();
        Map<String, Boolean> fetched = new LinkedHashMap<>();   // no answer yet ≠ no games
        for (Config.Team t : teams) {
            boolean any = false;
            List<Game> gs = games.get(t);
            fetched.merge(t.league, gs != null, Boolean::logicalOr);
            if (gs != null) {
                for (Game g : gs) {
                    // in season = something to show: live, a recent final, or a game coming up soon
                    if (g.status == Game.Status.LIVE) any = true;
                    else if (g.status == Game.Status.FINAL && !g.start.isAfter(at)
                            && Duration.between(g.start, at).compareTo(FINAL_WINDOW) <= 0) any = true;
                    else if (g.status == Game.Status.SCHEDULED && g.start.isAfter(at)
                            && Duration.between(at, g.start).compareTo(SEASON_WINDOW) <= 0) any = true;
                }
            }
            active.merge(t.league, any, Boolean::logicalOr);
        }

        List<String[]> out = new ArrayList<>();
        List<String> folded = new ArrayList<>();
        for (Config.Team t : teams) {
            if (!fetched.get(t.league)) continue;   // nothing known about this league yet: no row, not OFF-SEASON
            if (!active.get(t.league)) {
                if (!folded.contains(t.league)) {
                    folded.add(t.league);
                    out.add(new String[]{t.league, "", offSeason(t.league, teams, games, seasonStart, now)});
                }
                continue;
            }
            String[] r = teamRow(t, games.get(t), now);
            if (r != null) out.add(r);
        }
        return out;
    }

    private static String[] teamRow(Config.Team t, List<Game> gs, ZonedDateTime now) {
        if (gs == null) return null;
        Instant at = now.toInstant();
        Game live = null, fin = null, next = null;
        for (Game g : gs) {
            if (g.status == Game.Status.LIVE) live = g;
            else if (g.status == Game.Status.FINAL && !g.start.isAfter(at)
                    && Duration.between(g.start, at).compareTo(FINAL_WINDOW) <= 0) fin = g;
            else if (g.status == Game.Status.SCHEDULED && g.start.isAfter(at) && next == null) next = g;
        }
        if (live != null) return new String[]{t.league, score(t, live), "LIVE"};
        if (fin != null) return new String[]{t.league, score(t, fin), "NWSL".equals(t.league) ? "FT" : "FINAL"};
        if (next != null) {
            return new String[]{t.league, t.name, "NEXT · " + NEXT.format(next.start.atZone(now.getZone())).toUpperCase(Locale.US)};
        }
        return null;
    }

    private static String score(Config.Team t, Game g) {
        return t.name + " " + (g.us == null ? 0 : g.us) + " – " + (g.them == null ? 0 : g.them) + " " + g.opp;
    }

    private static String offSeason(String league, List<Config.Team> teams, Map<Config.Team, List<Game>> games,
                                    Map<String, LocalDate> seasonStart, ZonedDateTime now) {
        LocalDate start = seasonStart.get(league);
        if ("MLB".equals(league) && start != null && start.isAfter(now.toLocalDate())) {
            return "OPENING DAY · " + DAY.format(start).toUpperCase(Locale.US);
        }
        Instant first = null;
        for (Config.Team t : teams) {
            if (!t.league.equals(league) || games.get(t) == null) continue;
            for (Game g : games.get(t)) {
                if (g.start.isAfter(now.toInstant()) && (first == null || g.start.isBefore(first))) first = g.start;
            }
        }
        if (first != null) return "SEASON · " + MONTH.format(first.atZone(now.getZone())).toUpperCase(Locale.US);
        return "OFF-SEASON";
    }
}
