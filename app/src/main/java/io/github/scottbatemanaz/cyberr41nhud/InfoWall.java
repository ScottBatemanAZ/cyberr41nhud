package io.github.scottbatemanaz.cyberr41nhud;

import android.content.Context;
import android.widget.FrameLayout;

import io.github.scottbatemanaz.cyberr41nhud.draw.City;

/** The whole screen: the live city, with the HUD on a transparent layer in front of it. */
public final class InfoWall extends FrameLayout {
    public final HudView hud;
    private final City city;

    public InfoWall(Context c, DataHub hub) {
        super(c);
        setBackgroundColor(0xFF000000);
        city = new City(c);
        hud = new HudView(c, hub, city);
        addView(city);
        addView(hud);
    }

    public void start() {
        city.onResume();
        hud.startAnimating();
    }

    public void stop() {
        hud.stopAnimating();
        city.onPause();
    }
}
