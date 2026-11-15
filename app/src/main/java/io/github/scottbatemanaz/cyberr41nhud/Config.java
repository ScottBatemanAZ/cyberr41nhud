package io.github.scottbatemanaz.cyberr41nhud;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Everything the owner chooses: the city for the weather, the teams in display order and the
 * cameras. Read from JSON (assets/default_config.json, or a file pushed with configure.ps1).
 * A "reolink" section is shorthand that expands into snapshot URLs; toJson writes the expanded
 * list, so a saved config never carries the section twice.
 */
public final class Config {
    public final String cityLabel;
    public final double lat, lon;
    public final String zone;
    public final List<Team> teams;
    public final List<Camera> cameras;
    public final int cameraSeconds;

    public static final class Team {
        /** "NFL", "MLB" or "NWSL". */
        public final String league;
        /** What the panel prints, e.g. "BEARS". */
        public final String name;
        /** NFL: ESPN abbreviation; MLB: Stats API team id; NWSL: ESPN display name. */
        public final String key;
        public final boolean pinned;

        public Team(String league, String name, String key, boolean pinned) {
            this.league = league;
            this.name = name;
            this.key = key;
            this.pinned = pinned;
        }
    }

    public static final class Camera {
        public final String name;
        /** Snapshot URL; "__RS__" is replaced with a fresh random token on every request. */
        public final String url;

        public Camera(String name, String url) {
            this.name = name;
            this.url = url;
        }
    }

    private Config(String cityLabel, double lat, double lon, String zone, List<Team> teams,
                   List<Camera> cameras, int cameraSeconds) {
        this.cityLabel = cityLabel;
        this.lat = lat;
        this.lon = lon;
        this.zone = zone;
        this.teams = Collections.unmodifiableList(teams);
        this.cameras = Collections.unmodifiableList(cameras);
        this.cameraSeconds = cameraSeconds;
    }

    /** Everything a screensaver start depends on is checked here, so a bad file is rejected at import. */
    public static Config parse(String json) throws JSONException {
        JSONObject o = new JSONObject(json);
        JSONObject city = o.optJSONObject("city");
        if (city == null) {
            city = new JSONObject();
        } else if (!city.has("lat") || !city.has("lon")) {
            throw new JSONException("city needs lat and lon");
        }
        String zone = city.optString("zone", "America/Chicago");
        try {
            java.time.ZoneId.of(zone);
        } catch (java.time.DateTimeException e) {
            throw new JSONException("unknown time zone \"" + zone + "\" (use a name like America/Chicago)");
        }

        List<Team> teams = new ArrayList<>();
        JSONArray ta = o.optJSONArray("teams");
        if (ta != null) {
            for (int i = 0; i < ta.length(); i++) {
                JSONObject t = ta.getJSONObject(i);
                String league = t.getString("league");
                if (!league.equals("NFL") && !league.equals("MLB") && !league.equals("NWSL")) {
                    throw new JSONException("unknown league \"" + league + "\" (NFL, MLB or NWSL)");
                }
                teams.add(new Team(league, t.getString("name"), t.getString("key"), t.optBoolean("pinned", false)));
            }
        }

        List<Camera> cameras = new ArrayList<>();
        JSONArray ca = o.optJSONArray("cameras");
        if (ca != null) {
            for (int i = 0; i < ca.length(); i++) {
                JSONObject c = ca.getJSONObject(i);
                cameras.add(new Camera(c.getString("name"), c.getString("url")));
            }
        }
        JSONObject r = o.optJSONObject("reolink");
        if (r != null) {
            JSONArray ch = r.getJSONArray("channels");
            for (int i = 0; i < ch.length(); i++) {
                JSONArray pair = ch.getJSONArray(i);
                cameras.add(new Camera(pair.getString(1), reolinkSnapUrl(r.getString("host"),
                        r.getString("user"), r.getString("password"), pair.getInt(0))));
            }
        }

        return new Config(city.optString("label", ""), city.optDouble("lat", 0), city.optDouble("lon", 0),
                zone, teams, cameras, o.optInt("cameraSeconds", 30));
    }

    /**
     * A parse error safe to show on the TV. Android's JSON parser appends the whole input after
     * " of ", and the input can hold a camera password.
     */
    public static String publicMessage(Exception e) {
        String m = String.valueOf(e.getMessage());
        int at = m.indexOf(" at character ");
        if (at >= 0) {
            int of = m.indexOf(" of ", at);
            if (of >= 0) m = m.substring(0, of);
        }
        return m.length() > 120 ? m.substring(0, 117) + "..." : m;
    }

    public String toJson() {
        try {
            JSONObject city = new JSONObject().put("label", cityLabel).put("lat", lat).put("lon", lon).put("zone", zone);
            JSONArray ta = new JSONArray();
            for (Team t : teams) {
                JSONObject j = new JSONObject().put("league", t.league).put("name", t.name).put("key", t.key);
                if (t.pinned) j.put("pinned", true);
                ta.put(j);
            }
            JSONArray ca = new JSONArray();
            for (Camera c : cameras) ca.put(new JSONObject().put("name", c.name).put("url", c.url));
            return new JSONObject().put("city", city).put("teams", ta).put("cameras", ca)
                    .put("cameraSeconds", cameraSeconds).toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    public static String reolinkSnapUrl(String host, String user, String pass, int channel) {
        return "http://" + host + "/cgi-bin/api.cgi?cmd=Snap&channel=" + channel + "&rs=__RS__&user="
                + enc(user) + "&password=" + enc(pass);
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, StandardCharsets.UTF_8.name());
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
