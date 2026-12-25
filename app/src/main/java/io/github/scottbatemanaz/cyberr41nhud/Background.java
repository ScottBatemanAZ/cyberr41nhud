package io.github.scottbatemanaz.cyberr41nhud;

import io.github.scottbatemanaz.cyberr41nhud.draw.Palette;

/**
 * What sits behind the HUD. Each background brings its own night and day palette, because the HUD's
 * glass and the rain were tuned against that picture. To add one: a constant here, and its drawing in
 * HudView (a still picture) or InfoWall (a live layer).
 */
public enum Background {
    /** The live city, drawn by the GPU under the HUD. */
    NEO_SEATTLE("neo-seattle", "Neo-Seattle", Palette.CITY_NIGHT, Palette.CITY_DAY),
    /** The rendered street: one picture per look. */
    STREET("street", "Street", Palette.STREET_NIGHT, Palette.STREET_DAY),
    /** The first version: a skyline drawn in code. */
    SKYLINE("skyline", "Skyline", Palette.SKYLINE_NIGHT, Palette.SKYLINE_DAY);

    /** Saved on the TV and used by the preview's --es background; never rename one. */
    public final String id;
    public final String label;
    public final Palette night, day;

    Background(String id, String label, Palette night, Palette day) {
        this.id = id;
        this.label = label;
        this.night = night;
        this.day = day;
    }

    /** The first one for an unknown or missing id. */
    public static Background byId(String id) {
        for (Background b : values()) if (b.id.equals(id)) return b;
        return values()[0];
    }

    public Background next() {
        return values()[(ordinal() + 1) % values().length];
    }

    /** The street stays dry in dry weather; the other two always have at least a drizzle. */
    public Weather.Precip falling(Weather.Precip real) {
        return this != STREET && real == Weather.Precip.NONE ? Weather.Precip.DRIZZLE : real;
    }
}
