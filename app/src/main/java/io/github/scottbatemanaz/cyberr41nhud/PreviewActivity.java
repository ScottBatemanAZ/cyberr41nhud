package io.github.scottbatemanaz.cyberr41nhud;

import java.time.Clock;

import android.app.Activity;
import android.os.Bundle;
import android.view.WindowManager;

/** The screensaver in a normal window, from Settings or over ADB. Back leaves it. */
public final class PreviewActivity extends Activity {
    private DataHub hub;
    private InfoWall view;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        // --ez offline true: every fetch fails and the cache starts empty, as on a very first start
        boolean offline = getIntent().getBooleanExtra("offline", false);
        Net.Http http = offline ? url -> { throw new java.io.IOException("offline preview"); } : Net.DEFAULT;
        DataHub.Store store = offline ? new DataHub.MemoryStore() : Prefs.store(this);
        hub = new DataHub(Prefs.config(this), http, Clock.systemDefaultZone(), store);
        // Checks from a computer: --es background neo-seattle|street|skyline (for this preview only),
        // --es force day|night|dusk, --es precip none|drizzle|rain|heavy|snow
        String id = getIntent().getStringExtra("background");
        view = new InfoWall(this, hub, id != null ? Background.byId(id) : Prefs.background(this));
        String force = getIntent().getStringExtra("force");
        if ("day".equals(force)) view.hud.setForcedDay(true);
        if ("night".equals(force)) view.hud.setForcedDay(false);
        if ("dusk".equals(force)) {   // day, then the change to night after six seconds
            view.hud.setForcedDay(true);
            view.postDelayed(() -> view.hud.setForcedDay(false), 6_000);
        }
        String precip = getIntent().getStringExtra("precip");
        if (precip != null) {
            try {
                view.hud.setForcedPrecip(Weather.Precip.valueOf(precip.toUpperCase(java.util.Locale.US)));
            } catch (IllegalArgumentException ignored) {
                // unknown value: real weather
            }
        }
        setContentView(view);
    }

    @Override
    protected void onResume() {
        super.onResume();
        hub.start();
        view.start();
    }

    @Override
    protected void onPause() {
        view.stop();
        hub.stop();
        super.onPause();
    }
}
