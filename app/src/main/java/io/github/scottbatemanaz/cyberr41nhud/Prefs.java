package io.github.scottbatemanaz.cyberr41nhud;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import android.content.Context;
import android.util.Log;

/** The owner's configuration, kept in the app's private preferences; the bundled default until one is imported. */
public final class Prefs {
    private static final String FILE = "hud", KEY = "config", BACKGROUND = "background";

    private Prefs() {}

    public static Config config(Context c) {
        String stored = c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null);
        if (stored != null) {
            try {
                return Config.parse(stored);
            } catch (Exception e) {
                Log.w("CyberR41nHUD", "stored config unreadable, using the default", e);
            }
        }
        try {
            return Config.parse(asset(c, "default_config.json"));
        } catch (Exception e) {
            throw new IllegalStateException("bundled default_config.json is broken", e);
        }
    }

    /** The last good weather and scores, kept between screensaver sessions in private storage. */
    public static DataHub.Store store(Context c) {
        android.content.SharedPreferences sp = c.getSharedPreferences("cache", Context.MODE_PRIVATE);
        return new DataHub.Store() {
            @Override public String get(String key) { return sp.getString(key, null); }
            @Override public void put(String key, String value) { sp.edit().putString(key, value).apply(); }
        };
    }

    public static void save(Context c, Config config) {
        c.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, config.toJson()).apply();
    }

    /** Kept apart from the configuration, so sending a new one from a computer does not change it. */
    public static Background background(Context c) {
        return Background.byId(c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(BACKGROUND, null));
    }

    public static void save(Context c, Background b) {
        c.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(BACKGROUND, b.id).apply();
    }

    static String asset(Context c, String name) throws IOException {
        try (InputStream in = c.getAssets().open(name)) {
            byte[] b = new byte[in.available()];
            int n = 0;
            while (n < b.length) n += in.read(b, n, b.length - n);
            return new String(b, StandardCharsets.UTF_8);
        }
    }
}
