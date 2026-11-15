package io.github.scottbatemanaz.cyberr41nhud;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * One Open-Meteo answer (no key needed): what ATMOS prints, how hard the rain falls, whether it is
 * day, and a warning when heavy weather is due in the next six hours.
 */
public final class Weather {
    public enum Precip { DRIZZLE, RAIN, HEAVY, SNOW }

    /** NaN until the first successful fetch. */
    public final double tempC;
    public final int tempF;
    public final String condition;
    public final String wind;
    public final int code;
    public final double precipMm;
    public final ZonedDateTime sunrise, sunset;
    /** e.g. "HEAVY RAIN · 6 PM", or null. */
    public final String warning;

    /** Shown before the first fetch succeeds. */
    public static final Weather NONE = new Weather(Double.NaN, 0, "", "", -1, 0, null, null, null);

    private static final double HEAVY_MM = 4.0;   // mm in an hour that counts as heavy
    private static final double FULL_RAIN_MM = 8.0;
    private static final int WARN_HOURS = 6;

    private Weather(double tempC, int tempF, String condition, String wind, int code, double precipMm,
                    ZonedDateTime sunrise, ZonedDateTime sunset, String warning) {
        this.tempC = tempC;
        this.tempF = tempF;
        this.condition = condition;
        this.wind = wind;
        this.code = code;
        this.precipMm = precipMm;
        this.sunrise = sunrise;
        this.sunset = sunset;
        this.warning = warning;
    }

    public static String url(Config c) {
        return url(c.lat, c.lon, c.zone);
    }

    public static String url(double lat, double lon, String zone) {
        String z;
        try {
            z = URLEncoder.encode(zone, StandardCharsets.UTF_8.name());
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
        return "https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon
                + "&current=temperature_2m,precipitation,weather_code,wind_speed_10m,wind_direction_10m"
                + "&hourly=precipitation,weather_code&daily=sunrise,sunset&forecast_days=2&timezone=" + z;
    }

    public static Weather parse(String json, ZonedDateTime now) throws JSONException {
        JSONObject o = new JSONObject(json);
        ZoneId zone = ZoneId.of(o.optString("timezone", now.getZone().getId()));
        JSONObject cur = o.getJSONObject("current");
        double t = cur.getDouble("temperature_2m");
        double mm = cur.optDouble("precipitation", 0);
        int code = cur.optInt("weather_code", 0);
        String wind = "WIND " + compass(cur.optDouble("wind_direction_10m", 0)) + " "
                + Math.round(cur.optDouble("wind_speed_10m", 0));

        ZonedDateTime rise = null, set = null;
        JSONObject daily = o.optJSONObject("daily");
        if (daily != null) {
            JSONArray days = daily.getJSONArray("time");
            int idx = 0;
            String today = now.withZoneSameInstant(zone).toLocalDate().toString();
            for (int i = 0; i < days.length(); i++) if (today.equals(days.getString(i))) idx = i;
            rise = LocalDateTime.parse(daily.getJSONArray("sunrise").getString(idx)).atZone(zone);
            set = LocalDateTime.parse(daily.getJSONArray("sunset").getString(idx)).atZone(zone);
        }

        return new Weather(t, toF(t), words(code, mm), wind, code, mm, rise, set,
                warning(o.optJSONObject("hourly"), zone, now));
    }

    public static int toF(double c) {
        return (int) Math.round(c * 9 / 5 + 32);
    }

    public boolean isDay(ZonedDateTime now) {
        if (sunrise == null || sunset == null) {
            int h = now.getHour();
            return h >= 7 && h < 18;
        }
        return now.isAfter(sunrise) && now.isBefore(sunset);
    }

    public Precip precip() {
        if (isSnow(code)) return Precip.SNOW;
        if (precipMm >= HEAVY_MM || code == 65 || code == 67 || code == 82) return Precip.HEAVY;
        if (precipMm >= 0.3 || (code >= 51 && code <= 67) || (code >= 80 && code <= 82) || code >= 95) return Precip.RAIN;
        return Precip.DRIZZLE;
    }

    /** 0 = the drizzle floor, 1 = a downpour. */
    public float rainLevel() {
        if (Double.isNaN(precipMm)) return 0f;
        return (float) Math.max(0, Math.min(1, precipMm / FULL_RAIN_MM));
    }

    private static boolean isSnow(int code) {
        return (code >= 71 && code <= 77) || code == 85 || code == 86;
    }

    private static String warning(JSONObject hourly, ZoneId zone, ZonedDateTime now) throws JSONException {
        if (hourly == null) return null;
        JSONArray times = hourly.getJSONArray("time");
        JSONArray mm = hourly.optJSONArray("precipitation");
        JSONArray codes = hourly.optJSONArray("weather_code");
        ZonedDateTime limit = now.plusHours(WARN_HOURS);
        for (int i = 0; i < times.length(); i++) {
            ZonedDateTime at = LocalDateTime.parse(times.getString(i)).atZone(zone);
            if (!at.isAfter(now) || at.isAfter(limit)) continue;
            int c = codes == null ? 0 : codes.optInt(i, 0);
            double m = mm == null ? 0 : mm.optDouble(i, 0);
            String what = null;
            if (c >= 95) what = "STORM";
            else if (c == 75 || c == 86) what = "HEAVY SNOW";
            else if (m >= HEAVY_MM || c == 65 || c == 67 || c == 82) what = "HEAVY RAIN";
            if (what != null) {
                int h = at.getHour() % 12 == 0 ? 12 : at.getHour() % 12;
                return what + " · " + h + (at.getHour() < 12 ? " AM" : " PM");
            }
        }
        return null;
    }

    private static String compass(double deg) {
        String[] p = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        return p[(int) Math.round(((deg % 360) + 360) % 360 / 45.0) % 8];
    }

    private static String words(int code, double mm) {
        if (code <= 1) return "CLEAR";
        if (code == 2) return "PARTLY CLOUDY";
        if (code == 3) return "OVERCAST";
        if (code == 45 || code == 48) return "FOG";
        if (code >= 51 && code <= 57) return "DRIZZLE";
        if (code == 65 || code == 67 || code == 82) return "HEAVY RAIN";
        if (code >= 61 && code <= 66) return mm >= HEAVY_MM ? "HEAVY RAIN" : "RAIN";
        if (code == 75 || code == 86) return "HEAVY SNOW";
        if (isSnow(code)) return "SNOW";
        if (code == 80 || code == 81) return "SHOWERS";
        if (code >= 95) return "STORM";
        return "OVERCAST";
    }
}
