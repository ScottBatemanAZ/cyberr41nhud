package io.github.scottbatemanaz.cyberr41nhud;

import android.content.Context;
import android.widget.FrameLayout;

import io.github.scottbatemanaz.cyberr41nhud.draw.City;

/** The whole screen: the HUD, over the live city when that is the background. */
public final class InfoWall extends FrameLayout {
    public final HudView hud;
    /** Null for a still background: the HUD draws those itself. */
    private final City city;

    public InfoWall(Context c, DataHub hub, Background background) {
        super(c);
        setBackgroundColor(0xFF000000);
        city = background == Background.NEO_SEATTLE ? new City(c) : null;
        hud = new HudView(c, hub, background, city);
        if (city != null) addView(city);
        addView(hud);
    }

    public void start() {
        if (city != null) city.onResume();
        hud.startAnimating();
    }

    public void stop() {
        hud.stopAnimating();
        if (city != null) city.onPause();
    }
}
