package io.github.scottbatemanaz.cyberr41nhud.scores;

import java.time.Instant;

/** One game from one of our teams' point of view. */
public final class Game {
    public enum Status { SCHEDULED, LIVE, FINAL }

    public final String league;
    /** Our team's short name as configured, e.g. "BEARS". */
    public final String team;
    /** The opponent's short name, upper case. */
    public final String opp;
    /** Null until the game has a score. */
    public final Integer us, them;
    public final Instant start;
    public final Status status;

    public Game(String league, String team, String opp, Integer us, Integer them, Instant start, Status status) {
        this.league = league;
        this.team = team;
        this.opp = opp;
        this.us = us;
        this.them = them;
        this.start = start;
        this.status = status;
    }
}
