package io.github.scottbatemanaz.cyberr41nhud.draw;

/** The two looks. Neon colours stay; what changes is the city and how hard things glow. */
public final class Palette {
    public static final int CYAN = 0xFF00F0FF, MAGENTA = 0xFFFF2BD6, AMBER = 0xFFFFB000, TEXT = 0xFFDFF9FF;

    public final boolean day;
    /** Panel glass behind the HUD text. */
    public final int glass;
    /** Multipliers: how far the HUD's lines glow, and how many of the drops fall. */
    public final float glow, rainFactor;

    private Palette(boolean day, int glass, float glow, float rainFactor) {
        this.day = day;
        this.glass = glass;
        this.glow = glow;
        this.rainFactor = rainFactor;
    }

    public static final Palette NIGHT = new Palette(false, 0xA6050509, 1f, 1f);

    /** Smoggy amber light: the HUD glows less and its glass is darker, so the text stays readable. */
    public static final Palette DAY = new Palette(true, 0xCC090A0D, 0.55f, 0.4f);

    /** forcedDay (true/false) wins; otherwise today's sunrise and sunset, or 07:00–18:00 before any weather. */
    public static Palette choose(Boolean forcedDay, io.github.scottbatemanaz.cyberr41nhud.Weather w, java.time.ZonedDateTime now) {
        if (forcedDay != null) return forcedDay ? DAY : NIGHT;
        return w.isDay(now) ? DAY : NIGHT;
    }
}
