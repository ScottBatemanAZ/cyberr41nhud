package io.github.scottbatemanaz.cyberr41nhud;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import org.json.JSONArray;

import io.github.scottbatemanaz.cyberr41nhud.scores.EspnSource;
import io.github.scottbatemanaz.cyberr41nhud.scores.Game;
import io.github.scottbatemanaz.cyberr41nhud.scores.MlbSource;
import io.github.scottbatemanaz.cyberr41nhud.scores.ScoreRules;

/**
 * Fetches weather and scores on one background thread and camera frames on another, while the
 * screensaver shows, and keeps the last good value of each with its time. Weather and scores are
 * also saved, so a new screensaver session with the network down still shows them with their age.
 * The screen reads the getters at any moment; they never return null and never block. A failed
 * fetch keeps the previous value and is retried after a minute.
 */
public final class DataHub {
    private static final long WEATHER_MS = 15 * 60_000, SCORES_MS = 10 * 60_000, RETRY_MS = 60_000;
    /** Scoreboard days read around today: playoff games appear on scoreboards, not team schedules. */
    private static final int BOARD_DAYS_BACK = 1, BOARD_DAYS_AHEAD = 7;

    /** Where weather and scores outlive one screensaver session. */
    public interface Store {
        String get(String key);
        void put(String key, String value);
    }

    /** A Store that lives only in memory (tests, the offline preview). */
    public static final class MemoryStore implements Store {
        private final Map<String, String> m = new HashMap<>();
        @Override public synchronized String get(String key) { return m.get(key); }
        @Override public synchronized void put(String key, String value) { m.put(key, value); }
    }

    /** What the camera tile draws, published as one piece so name, picture and state always agree. */
    public static final class CameraFrame {
        public final String name;
        public final int number;
        /** This camera's latest good frame, or empty if it has never answered. */
        public final byte[] jpeg;
        /** Whether the latest fetch of this camera succeeded. */
        public final boolean ok;

        CameraFrame(String name, int number, byte[] jpeg, boolean ok) {
            this.name = name;
            this.number = number;
            this.jpeg = jpeg;
            this.ok = ok;
        }
    }

    private final Config config;
    private final Net.Http http;
    private final Clock clock;
    private final ZoneId zone;
    private final Store store;
    private final Random random = new Random();
    private ScheduledExecutorService data, cams;

    private volatile Weather weather = Weather.NONE;
    private volatile List<String[]> rows = Collections.emptyList();
    private volatile CameraFrame frame;
    private final Map<String, Long> okAt = new HashMap<>();

    // scores state: only the data thread touches it
    private final Map<Config.Team, List<Game>> games = new HashMap<>();
    private final Map<String, LocalDate> seasonStart = new HashMap<>();
    private final Map<String, String> nwslIds = new HashMap<>();
    // camera state: only the camera thread touches it
    private final byte[][] lastGood;
    private int camIndex;

    public DataHub(Config config, Net.Http http, Clock clock) {
        this(config, http, clock, new MemoryStore());
    }

    public DataHub(Config config, Net.Http http, Clock clock, Store store) {
        this.config = config;
        this.http = http;
        this.clock = clock;
        this.zone = ZoneId.of(config.zone);
        this.store = store;
        this.lastGood = new byte[config.cameras.size()][];
        this.frame = new CameraFrame(config.cameras.isEmpty() ? "" : config.cameras.get(0).name, 1, new byte[0], false);
        restore();
    }

    public synchronized void start() {
        if (data != null) return;
        data = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "hud-data"));
        cams = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "hud-camera"));
        loop(data, this::runWeather, WEATHER_MS);
        loop(data, this::runScores, SCORES_MS);
        if (!config.cameras.isEmpty()) {
            long every = Math.max(5, config.cameraSeconds) * 1000L;
            cams.scheduleWithFixedDelay(() -> guarded(() -> { runCamera(); return true; }), 0, every, TimeUnit.MILLISECONDS);
        }
    }

    public synchronized void stop() {
        if (data != null) data.shutdownNow();
        if (cams != null) cams.shutdownNow();
        data = null;
        cams = null;
    }

    private static Thread daemon(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        return t;
    }

    /** Runs a feed now, then again after its interval, or after a minute if it failed. */
    private void loop(ScheduledExecutorService ex, BooleanSupplier feed, long intervalMs) {
        Runnable[] step = new Runnable[1];
        step[0] = () -> {
            boolean ok = guarded(feed);
            try {
                ex.schedule(step[0], nextDelayMs(ok, intervalMs), TimeUnit.MILLISECONDS);
            } catch (java.util.concurrent.RejectedExecutionException stopped) {
                // the screensaver closed
            }
        };
        ex.execute(step[0]);
    }

    static long nextDelayMs(boolean ok, long intervalMs) {
        return ok ? intervalMs : Math.min(RETRY_MS, intervalMs);
    }

    /** A feed must survive anything it throws; an exception in a scheduled task would end it for good. */
    static boolean guarded(BooleanSupplier feed) {
        try {
            return feed.getAsBoolean();
        } catch (RuntimeException e) {
            return false;
        }
    }

    public Config config() { return config; }
    public Weather weather() { return weather; }
    public List<String[]> scoreRows() { return rows; }
    public CameraFrame camera() { return frame; }
    public byte[] cameraJpeg() { return frame.jpeg; }
    public String cameraName() { return frame.name; }
    public boolean cameraOk() { return frame.ok; }
    /** 1-based position of the camera on screen in the cycle. */
    public int cameraNumber() { return frame.number; }
    public int cameraCount() { return config.cameras.size(); }

    public int leagueCount() {
        Set<String> l = new LinkedHashSet<>();
        for (Config.Team t : config.teams) l.add(t.league);
        return l.size();
    }

    /** Milliseconds since the feed ("weather", "scores", "camera") last succeeded, or Long.MAX_VALUE. */
    public long ageMs(String feed) {
        Long at;
        synchronized (okAt) {
            at = okAt.get(feed);
        }
        return at == null ? Long.MAX_VALUE : clock.millis() - at;
    }

    private void ok(String feed, long at) {
        synchronized (okAt) {
            okAt.put(feed, at);
        }
    }

    private String text(String url) throws java.io.IOException {
        return new String(http.get(url), StandardCharsets.UTF_8);
    }

    private ZonedDateTime now() {
        return ZonedDateTime.now(clock).withZoneSameInstant(zone);
    }

    /** Last session's weather and scores, shown with their real age until fresh ones arrive. */
    private void restore() {
        try {
            String body = store.get("weather.body"), at = store.get("weather.at");
            if (body != null && at != null) {
                weather = Weather.parse(body, now());
                ok("weather", Long.parseLong(at));
            }
        } catch (Exception e) {
            // a broken cache is just an empty one
        }
        try {
            String saved = store.get("scores.rows"), at = store.get("scores.at");
            if (saved != null && at != null) {
                JSONArray a = new JSONArray(saved);
                List<String[]> r = new ArrayList<>();
                for (int i = 0; i < a.length(); i++) {
                    JSONArray row = a.getJSONArray(i);
                    r.add(new String[]{row.getString(0), row.getString(1), row.getString(2)});
                }
                rows = Collections.unmodifiableList(r);
                ok("scores", Long.parseLong(at));
            }
        } catch (Exception e) {
            // as above
        }
    }

    boolean runWeather() {
        try {
            String body = text(Weather.url(config));
            weather = Weather.parse(body, now());
            long at = clock.millis();
            ok("weather", at);
            store.put("weather.body", body);
            store.put("weather.at", Long.toString(at));
            return true;
        } catch (Exception e) {
            return false;   // keep the last good weather
        }
    }

    boolean runScores() {
        ZonedDateTime now = now();
        LocalDate today = now.toLocalDate();
        boolean any = false;
        boolean mlb = false;
        for (Config.Team t : config.teams) {
            try {
                List<Game> g;
                if ("MLB".equals(t.league)) {
                    mlb = true;
                    g = MlbSource.parseSchedule(text(MlbSource.scheduleUrl(t.key, today.minusDays(60), today.plusDays(60))), t);
                } else if ("NWSL".equals(t.league)) {
                    String id = nwslId(t);
                    if (id == null) continue;
                    g = EspnSource.parseSchedule(text(EspnSource.scheduleUrl("NWSL", id)), t);
                } else {
                    g = EspnSource.parseSchedule(text(EspnSource.scheduleUrl(t.league, t.key)), t);
                }
                games.put(t, g);
                any = true;
            } catch (Exception e) {
                // this team keeps its previous games
            }
        }
        if (mergeScoreboards(today)) any = true;
        if (mlb) {
            try {
                LocalDate s = MlbSource.parseSeasonStart(text(MlbSource.seasonUrl(today.getYear())));
                if (s == null || !s.isAfter(today)) {
                    LocalDate n = MlbSource.parseSeasonStart(text(MlbSource.seasonUrl(today.getYear() + 1)));
                    if (n != null) s = n;
                }
                if (s != null) seasonStart.put("MLB", s);
            } catch (Exception e) {
                // keep the previous opening day
            }
        }
        if (!any) return false;
        rows = Collections.unmodifiableList(ScoreRules.rows(config.teams, games, seasonStart, now));
        long at = clock.millis();
        ok("scores", at);
        JSONArray a = new JSONArray();
        for (String[] r : rows) a.put(new JSONArray().put(r[0]).put(r[1]).put(r[2]));
        store.put("scores.rows", a.toString());
        store.put("scores.at", Long.toString(at));
        return true;
    }

    /** ESPN's NWSL team id, resolved once per session (the list is fetched once for all teams). */
    private String nwslId(Config.Team t) throws Exception {
        if (!nwslIds.containsKey(t.key)) {
            String teamsJson = text(EspnSource.nwslTeamsUrl());
            for (Config.Team x : config.teams) {
                if ("NWSL".equals(x.league) && !nwslIds.containsKey(x.key)) {
                    nwslIds.put(x.key, EspnSource.resolveNwslId(teamsJson, x.key));
                }
            }
        }
        return nwslIds.get(t.key);
    }

    /**
     * ESPN team schedules carry the regular season only, so league scoreboards from yesterday to a
     * week ahead are read too, and their games (live, finals, upcoming playoff games) merged into each
     * NFL/NWSL team's list. Returns whether any scoreboard was read.
     */
    private boolean mergeScoreboards(LocalDate today) {
        boolean read = false;
        for (String league : new String[]{"NFL", "NWSL"}) {
            boolean used = false;
            for (Config.Team t : config.teams) used |= league.equals(t.league);
            if (!used) continue;
            for (int d = -BOARD_DAYS_BACK; d <= BOARD_DAYS_AHEAD; d++) {
                String board;
                try {
                    board = text(EspnSource.scoreboardUrl(league, today.plusDays(d)));
                    read = true;
                } catch (Exception e) {
                    continue;   // this day only
                }
                for (Config.Team t : config.teams) {
                    if (!league.equals(t.league)) continue;
                    String id = "NWSL".equals(league) ? nwslIds.get(t.key) : null;
                    if ("NWSL".equals(league) && id == null) continue;
                    try {
                        List<Game> found = EspnSource.parseScoreboard(board, t, id);
                        if (found.isEmpty()) continue;
                        List<Game> have = games.get(t);
                        games.put(t, EspnSource.merge(have == null ? Collections.emptyList() : have, found));
                    } catch (Exception e) {
                        // keep what the schedule gave
                    }
                }
            }
        }
        return read;
    }

    void runCamera() {
        if (config.cameras.isEmpty()) return;
        int i = camIndex;
        Config.Camera c = config.cameras.get(i);
        camIndex = Snapshot.nextIndex(camIndex, config.cameras.size());
        boolean good = false;
        try {
            byte[] b = http.get(Snapshot.withNonce(c.url, random));
            if (Snapshot.looksLikeJpeg(b)) {
                lastGood[i] = b;
                good = true;
                ok("camera", clock.millis());
            }
        } catch (Exception e) {
            // signal lost for this camera
        }
        // published only after the fetch, as one piece: the name never runs ahead of its picture
        frame = new CameraFrame(c.name, i + 1, lastGood[i] == null ? new byte[0] : lastGood[i], good);
    }
}
