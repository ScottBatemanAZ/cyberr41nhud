package io.github.scottbatemanaz.cyberr41nhud.draw;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;

import io.github.scottbatemanaz.cyberr41nhud.R;

/** The three bundled OFL faces: Orbitron (display), Rajdhani (UI), Share Tech Mono (data). */
public final class Fonts {
    public final Typeface display, ui, mono;

    public Fonts(Context c) {
        display = c.getResources().getFont(R.font.orbitron);
        ui = c.getResources().getFont(R.font.rajdhani_medium);
        mono = c.getResources().getFont(R.font.share_tech_mono);
    }

    /** Orbitron is a variable font; this picks a weight on the paint. */
    public static Paint weight(Paint p, int wght) {
        p.setFontVariationSettings("'wght' " + wght);
        return p;
    }
}
