package io.github.scottbatemanaz.cyberr41nhud;

import java.time.Clock;

import android.service.dreams.DreamService;

/** The screensaver. Fetches only while it shows; any key wakes the TV back to where it was. */
public final class HudDream extends DreamService {
    private DataHub hub;
    private HudView view;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(true);   // it is an info wall: readable from the couch
        hub = new DataHub(Prefs.config(this), Net.DEFAULT, Clock.systemDefaultZone(), Prefs.store(this));
        view = new HudView(this, hub);
        setContentView(view);
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        if (hub != null) hub.start();
        if (view != null) view.startAnimating();
    }

    @Override
    public void onDreamingStopped() {
        stopAll();
        super.onDreamingStopped();
    }

    @Override
    public void onDetachedFromWindow() {
        stopAll();
        super.onDetachedFromWindow();
    }

    private void stopAll() {
        if (view != null) view.stopAnimating();
        if (hub != null) hub.stop();
    }
}
